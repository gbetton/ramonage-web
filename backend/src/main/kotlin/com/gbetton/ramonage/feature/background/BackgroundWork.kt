package com.gbetton.ramonage.feature.background

/**
 * The kinds of work done in the background, out of the requests: saving a customer never waits for Google or for
 * the geocoding service. What there is to do waits in the database, so that nothing is lost when the back end stops;
 * each run does all of it.
 */
enum class BackgroundWork(
    /** The name of the work in the address called to have it done on Cloud Run: `/tasks/<path>`. */
    val path: String,
) {
    CONTACT_SYNC("contact-sync"),
    CALENDAR_SYNC("calendar-sync"),
    ADDRESS_LOCATION("address-location"),
    SAMPLE_DATA("sample-data"),
    EMAILS("emails"),
    CUSTOMER_LINKS("customer-links"),
    PHONE_MESSAGES("phone-messages"),
    ATTEMPT_ALERTS("attempt-alerts"),

    /**
     * What is done once a day, even when nobody uses the app, such as deleting what is too old: each feature has a
     * worker of its own for it. On Cloud Run, the nightly job (backup/backup.sh) asks for it; locally, each start does.
     */
    DAILY("daily"),
    ;

    /** The only one allowed to ask for this work on Cloud Run. */
    val caller: TaskCaller
        get() = if (this == DAILY) TaskCaller.NIGHTLY_JOB else TaskCaller.QUEUE

    /**
     * Whether what waits for it is asked for again at each start and every night (see [BackgroundCatchUp]). Not the
     * daily work, which has a time of its own, nor the sample data, which only an administrator asks for.
     */
    val caughtUp: Boolean
        get() = this != DAILY && this != SAMPLE_DATA

    companion object {
        fun ofPath(path: String): BackgroundWork? = entries.firstOrNull { it.path == path }
    }
}

/** Does one kind of work: everything that waits for it in the database. Never two runs of a kind at once. */
interface BackgroundWorker {
    val work: BackgroundWork

    /** Adds to what waits what was left aside, before a catch-up asks for this work (see [BackgroundCatchUp]). */
    fun beforeCatchUp() = Unit

    /** Does all that waits; throws when it could not, such as when the database is down, to be run again later. */
    fun run()
}

/** Has a kind of work run soon, out of the current request. */
fun interface BackgroundDispatcher {
    fun dispatch(work: BackgroundWork)

    /**
     * Has all these [works] run, for a catch-up: a little later rather than at once, where it matters. Throws when it
     * could not take them all.
     */
    fun dispatchAll(works: List<BackgroundWork>) = works.forEach { dispatch(it) }
}
