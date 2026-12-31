package com.gbetton.ramonage.feature.background

import com.gbetton.ramonage.feature.contacts.FakeGoogle
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.time.Duration
import java.time.Instant

class CloudTasksDispatcherTest {
    private val google = FakeGoogle()
    private val properties =
        CloudTasksProperties(
            queue = "projects/ramonage-betton-test/locations/europe-west9/queues/background",
            serviceUrl = URI.create("https://ramonage-abc123-ew.a.run.app/"),
            serviceAccount = "tasks@ramonage-betton-test.iam.gserviceaccount.com",
            apiUrl = URI.create(google.url),
            timeout = Duration.ofSeconds(2),
        )
    private val dispatcher = CloudTasksDispatcher(properties) { "ya29.access" }

    @AfterEach
    fun stopGoogle() {
        google.close()
    }

    @Test
    fun `creates a task that calls the back end with an ID token of the service account`() {
        google.answer(TASKS, """{"name": "$TASKS/1"}""")

        dispatcher.dispatch(BackgroundWork.CONTACT_SYNC)

        val request = google.requests.single()
        assertEquals("POST", request.method)
        assertEquals(TASKS, request.uri)
        val created = JsonMapper().readTree(request.body)["task"]
        // The longest Cloud Tasks allows, for a long catch-up.
        assertEquals("1800s", created["dispatchDeadline"].asString())
        val task = created["httpRequest"]
        assertEquals("https://ramonage-abc123-ew.a.run.app/tasks/contact-sync", task["url"].asString())
        assertEquals("POST", task["httpMethod"].asString())
        assertEquals(
            "tasks@ramonage-betton-test.iam.gserviceaccount.com",
            task["oidcToken"]["serviceAccountEmail"].asString(),
        )
        assertEquals("https://ramonage-abc123-ew.a.run.app", task["oidcToken"]["audience"].asString())
        assertEquals("Bearer ya29.access", google.headers.single()["Authorization"])
    }

    @Test
    fun `has a catch-up call the back end later, once it answers`() {
        google.answer(TASKS, "{}")
        val before = Instant.now()

        dispatcher.dispatchAll(listOf(BackgroundWork.EMAILS, BackgroundWork.CONTACT_SYNC))

        val tasks = google.requests.map { JsonMapper().readTree(it.body)["task"] }
        assertEquals(
            listOf("emails", "contact-sync"),
            tasks.map { it["httpRequest"]["url"].asString().substringAfterLast('/') },
        )
        tasks.forEach {
            assertFalse(Instant.parse(it["scheduleTime"].asString()).isBefore(before.plusSeconds(30)))
        }
    }

    @Test
    fun `stops a catch-up at the first failure, so as not to hold back the start, and tells what is left`() {
        google.answer(TASKS, "{}", status = 503)

        val failure =
            assertThrows<WorkNotQueuedException> {
                dispatcher.dispatchAll(listOf(BackgroundWork.EMAILS, BackgroundWork.CONTACT_SYNC))
            }

        assertEquals(1, google.requests.size)
        assertEquals("Background work not queued: emails, contact-sync", failure.message)
    }

    @Test
    fun `leaves the work waiting when Cloud Tasks refuses`() {
        google.answer(
            TASKS,
            """{"error": {"code": 503}}""",
            status = 503,
        )

        assertDoesNotThrow { dispatcher.dispatch(BackgroundWork.ADDRESS_LOCATION) }
    }

    @Test
    fun `leaves the work waiting when the token of the service account cannot be had`() {
        val withoutToken = CloudTasksDispatcher(properties) { throw IllegalStateException("no credentials") }

        assertDoesNotThrow { withoutToken.dispatch(BackgroundWork.CONTACT_SYNC) }
        assertEquals(0, google.requests.size)
    }

    @Test
    fun `needs the back end and its service account with a queue`() {
        assertThrows<IllegalArgumentException> { CloudTasksProperties(queue = "projects/p/locations/l/queues/q") }
    }

    private companion object {
        const val TASKS = "/v2/projects/ramonage-betton-test/locations/europe-west9/queues/background/tasks"
    }
}
