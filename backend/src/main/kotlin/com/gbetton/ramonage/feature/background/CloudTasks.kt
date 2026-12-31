package com.gbetton.ramonage.feature.background

import com.gbetton.ramonage.common.timedRestClient
import com.google.auth.oauth2.GoogleCredentials
import org.slf4j.LoggerFactory
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.web.client.RestClient
import java.io.IOException
import java.net.URI
import java.time.Duration
import java.time.Instant

/**
 * The Cloud Tasks queue that has the work done on Cloud Run, where the back end barely runs once a response is sent:
 * set only there, with the environment variables RAMONAGE_BACKGROUND_CLOUD_TASKS_*. Without a queue, the work runs
 * in the back end itself.
 */
@ConfigurationProperties("ramonage.background.cloud-tasks")
data class CloudTasksProperties(
    /** projects/<project>/locations/<region>/queues/<queue>. */
    val queue: String? = null,
    /** The address of the back end on Cloud Run, which the tasks call, and the audience of their ID token. */
    val serviceUrl: URI? = null,
    /** The service account whose ID token the tasks carry: allowed to ask for any work but the daily one. */
    val serviceAccount: String? = null,
    /** The service account of the nightly job: the only one allowed to ask for the daily work, and nothing else. */
    val nightlyServiceAccount: String? = null,
    /** The Cloud Tasks API. */
    val apiUrl: URI = URI.create("https://cloudtasks.googleapis.com"),
    /** How long to wait for Cloud Tasks, during the request that asks for the work. */
    val timeout: Duration = DEFAULT_TIMEOUT,
) {
    init {
        if (queue != null) {
            requireNotNull(serviceUrl) { "ramonage.background.cloud-tasks.service-url is required with a queue" }
            requireNotNull(
                serviceAccount,
            ) { "ramonage.background.cloud-tasks.service-account is required with a queue" }
        }
    }

    private companion object {
        val DEFAULT_TIMEOUT: Duration = Duration.ofSeconds(10)
    }
}

/** An access token of the back end's service account, for the Google Cloud APIs. */
fun interface GoogleCloudAccessToken {
    fun current(): String
}

/** The service account Cloud Run runs the back end as, as Google's library finds it. */
class ApplicationDefaultAccessToken : GoogleCloudAccessToken {
    private val credentials by lazy {
        GoogleCredentials.getApplicationDefault().createScoped("https://www.googleapis.com/auth/cloud-platform")
    }

    override fun current(): String {
        credentials.refreshIfExpired()
        return credentials.accessToken?.tokenValue ?: throw IOException("No access token from Google")
    }
}

/** Cloud Tasks did not take these [works]: they wait in the database for the next catch-up or change. */
class WorkNotQueuedException(
    works: List<BackgroundWork>,
) : IllegalStateException("Background work not queued: ${works.joinToString { it.path }}")

/**
 * Has the work done through a Cloud Tasks queue: a task calls `POST /tasks/<work>` on the back end, with an ID token
 * of the service account, and Cloud Tasks tries again when the call fails. The queue lets one task through at a
 * time, so that a kind of work never runs twice at once.
 */
class CloudTasksDispatcher internal constructor(
    private val properties: CloudTasksProperties,
    private val accessToken: GoogleCloudAccessToken,
    private val cloudTasks: RestClient,
) : BackgroundDispatcher {
    constructor(properties: CloudTasksProperties, accessToken: GoogleCloudAccessToken) : this(
        properties,
        accessToken,
        timedRestClient(properties.apiUrl, properties.timeout),
    )

    override fun dispatch(work: BackgroundWork) {
        queue(work, emptyMap())
    }

    /**
     * Has the tasks call the back end after [CATCH_UP_DELAY], once it answers: a catch-up comes before its port opens.
     * Stops at the first failure: the others would fail too, each after its timeout, and hold back the start.
     */
    override fun dispatchAll(works: List<BackgroundWork>) {
        val schedule = mapOf("scheduleTime" to Instant.now().plus(CATCH_UP_DELAY).toString())
        val left = works.dropWhile { queue(it, schedule) }
        if (left.isNotEmpty()) throw WorkNotQueuedException(left)
    }

    /** Creates the task, with this [schedule] if any, and returns whether Cloud Tasks took it. */
    private fun queue(
        work: BackgroundWork,
        schedule: Map<String, String>,
    ): Boolean {
        val serviceUrl = checkNotNull(properties.serviceUrl).toString().trimEnd('/')
        val task =
            mapOf(
                "task" to
                    mapOf(
                        // The longest Cloud Tasks allows, for a catch-up of many customers, one every 3 seconds;
                        // the Cloud Run service lets a request last as long (--timeout=1800).
                        "dispatchDeadline" to "1800s",
                        "httpRequest" to
                            mapOf(
                                "url" to "$serviceUrl/tasks/${work.path}",
                                "httpMethod" to "POST",
                                "oidcToken" to
                                    mapOf(
                                        "serviceAccountEmail" to properties.serviceAccount,
                                        "audience" to serviceUrl,
                                    ),
                            ),
                    ) + schedule,
            )
        return try {
            cloudTasks
                .post()
                // The queue as it is, with its slashes, from the configuration: a URI variable would encode them.
                .uri("/v2/${properties.queue}/tasks")
                .header("Authorization", "Bearer ${accessToken.current()}")
                .body(task)
                .retrieve()
                .toBodilessEntity()
            true
        } catch (
            // Anything, Cloud Tasks out of reach, or the service account's token not had: the request that asked
            // for the work, whose changes are already saved, must not fail. Only the kind of failure is logged.
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            log.warn("Background work {} not queued: {}", work.path, error.javaClass.simpleName)
            // The work waits in the database: the next task, at the next change, start or night, does it.
            false
        }
    }

    private companion object {
        /** More than a deployment takes to send the requests to the new back end. */
        val CATCH_UP_DELAY: Duration = Duration.ofSeconds(30)
        val log = LoggerFactory.getLogger(CloudTasksDispatcher::class.java)
    }
}
