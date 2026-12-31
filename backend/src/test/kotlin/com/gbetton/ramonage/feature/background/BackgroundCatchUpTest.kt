package com.gbetton.ramonage.feature.background

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.boot.test.context.runner.WebApplicationContextRunner
import org.springframework.boot.tomcat.autoconfigure.servlet.TomcatServletWebServerAutoConfiguration
import org.springframework.boot.web.server.servlet.context.AnnotationConfigServletWebServerApplicationContext
import org.springframework.boot.web.server.servlet.context.ServletWebServerInitializedEvent
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.context.event.EventListener

class BackgroundCatchUpTest {
    /** What happens during the start, in order. */
    private class Journal {
        val entries = mutableListOf<String>()
    }

    private class JournalWorker(
        override val work: BackgroundWork,
        private val journal: Journal,
    ) : BackgroundWorker {
        override fun beforeCatchUp() {
            journal.entries += "before ${work.path}"
        }

        override fun run() = error("Only the dispatcher runs the work")
    }

    @Configuration
    @Import(BackgroundCatchUp::class, CatchUpAtStart::class)
    private class App {
        @Bean
        fun journal() = Journal()

        @Bean
        fun dispatcher(journal: Journal) = BackgroundDispatcher { journal.entries += "asked for ${it.path}" }

        @Bean
        fun emails(journal: Journal): BackgroundWorker = JournalWorker(BackgroundWork.EMAILS, journal)

        @Bean
        fun contacts(journal: Journal): BackgroundWorker = JournalWorker(BackgroundWork.CONTACT_SYNC, journal)

        @Bean
        fun daily(journal: Journal): BackgroundWorker = JournalWorker(BackgroundWork.DAILY, journal)

        @Bean
        fun samples(journal: Journal): BackgroundWorker = JournalWorker(BackgroundWork.SAMPLE_DATA, journal)

        @Bean
        fun portWatch(journal: Journal) = PortWatch(journal)
    }

    @Configuration
    private class FailingWorker {
        @Bean
        fun phones() =
            object : BackgroundWorker {
                override val work = BackgroundWork.PHONE_MESSAGES

                override fun beforeCatchUp() = error("database down")

                override fun run() = error("Only the dispatcher runs the work")
            }
    }

    private class PortWatch(
        private val journal: Journal,
    ) {
        @EventListener(ServletWebServerInitializedEvent::class)
        fun onOpen() {
            journal.entries += "port open"
        }
    }

    /** The back end with a Cloud Tasks queue, as on Cloud Run. */
    private fun withQueue() =
        ApplicationContextRunner()
            .withPropertyValues("ramonage.background.cloud-tasks.queue=projects/p/locations/l/queues/q")
            .withUserConfiguration(App::class.java, NightlyCatchUp::class.java)

    @Test
    fun `asks again for all that waits every night, and not for the daily work itself`() {
        withQueue().run { context ->
            val entries = context.getBean(Journal::class.java).entries
            // What the start asked for.
            entries.clear()
            val nightly = context.getBean(NightlyCatchUp::class.java)

            nightly.run()

            assertEquals(BackgroundWork.DAILY, nightly.work)
            assertEquals(
                listOf("before emails", "before contact-sync", "asked for emails", "asked for contact-sync"),
                entries,
            )
        }
    }

    @Test
    fun `tells the nightly job of a worker that fails to prepare, once all the work is asked for`() {
        withQueue().withUserConfiguration(FailingWorker::class.java).run { context ->
            val entries = context.getBean(Journal::class.java).entries
            entries.clear()

            // So that the job tries again.
            assertThrows<IllegalStateException> { context.getBean(NightlyCatchUp::class.java).run() }

            assertEquals(ASKED_WITH_THE_FAILING_ONE, entries.filter { it.startsWith("asked") }.toSet())
        }
    }

    @Test
    fun `tells the nightly job when the work could not be queued, so that it tries again`() {
        val outOfReach =
            object : BackgroundDispatcher {
                override fun dispatch(work: BackgroundWork) = Unit

                override fun dispatchAll(works: List<BackgroundWork>) = throw WorkNotQueuedException(works)
            }
        withQueue()
            .withBean("outOfReach", BackgroundDispatcher::class.java, { outOfReach }, { it.isPrimary = true })
            .run { context ->
                // The start itself only logs it.
                assertNull(context.startupFailure)
                assertThrows<WorkNotQueuedException> { context.getBean(NightlyCatchUp::class.java).run() }
            }
    }

    @Test
    fun `asks once at each start without a queue, where the start also does the daily work`() {
        ApplicationContextRunner()
            .withUserConfiguration(App::class.java, NightlyCatchUp::class.java)
            .run { context ->
                assertEquals(0, context.getBeansOfType(NightlyCatchUp::class.java).size)
                assertEquals(
                    listOf("before emails", "before contact-sync", "asked for emails", "asked for contact-sync"),
                    context.getBean(Journal::class.java).entries,
                )
            }
    }

    @Test
    fun `asks for all that waits before the port opens, while Cloud Run still gives the CPU`() {
        // A real web server, on a free port.
        WebApplicationContextRunner(::AnnotationConfigServletWebServerApplicationContext)
            .withConfiguration(AutoConfigurations.of(TomcatServletWebServerAutoConfiguration::class.java))
            .withPropertyValues("server.port=0")
            .withUserConfiguration(App::class.java)
            .run { context ->
                assertEquals(
                    listOf(
                        "before emails",
                        "before contact-sync",
                        "asked for emails",
                        "asked for contact-sync",
                        "port open",
                    ),
                    context.getBean(Journal::class.java).entries,
                )
            }
    }

    @Test
    fun `starts, and asks for all the work, when a worker fails to prepare`() {
        WebApplicationContextRunner(::AnnotationConfigServletWebServerApplicationContext)
            .withConfiguration(AutoConfigurations.of(TomcatServletWebServerAutoConfiguration::class.java))
            .withPropertyValues("server.port=0")
            .withUserConfiguration(FailingWorker::class.java, App::class.java)
            .run { context ->
                val entries = context.getBean(Journal::class.java).entries
                assertEquals(ASKED_WITH_THE_FAILING_ONE, entries.filter { it.startsWith("asked") }.toSet())
                assertEquals("port open", entries.last())
            }
    }

    private companion object {
        val ASKED_WITH_THE_FAILING_ONE =
            setOf("asked for phone-messages", "asked for emails", "asked for contact-sync")
    }
}
