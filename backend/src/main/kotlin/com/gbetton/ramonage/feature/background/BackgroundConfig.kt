package com.gbetton.ramonage.feature.background

import com.gbetton.ramonage.feature.auth.GoogleIdTokenConfig
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/** The work goes through Cloud Tasks where a queue is set, on Cloud Run; else it runs in the back end itself. */
@Configuration
class BackgroundConfig {
    @Bean
    @ConditionalOnProperty("ramonage.background.cloud-tasks.queue")
    fun cloudTasksDispatcher(properties: CloudTasksProperties): BackgroundDispatcher =
        CloudTasksDispatcher(properties, ApplicationDefaultAccessToken())

    @Bean
    @ConditionalOnProperty("ramonage.background.cloud-tasks.queue")
    fun taskTokenCheck(properties: CloudTasksProperties): TaskTokenCheck =
        GoogleTaskTokenCheck(
            GoogleIdTokenVerifier
                .Builder(NetHttpTransport(), GsonFactory.getDefaultInstance())
                .setAudience(listOf(checkNotNull(properties.serviceUrl).toString().trimEnd('/')))
                .setIssuers(GoogleIdTokenConfig.GOOGLE_ISSUERS)
                .build(),
            checkNotNull(properties.serviceAccount),
            properties.nightlyServiceAccount,
        )

    @Bean
    @ConditionalOnMissingBean(BackgroundDispatcher::class)
    fun localDispatcher(runs: BackgroundRuns): BackgroundDispatcher = LocalDispatcher(runs)
}
