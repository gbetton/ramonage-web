package com.gbetton.ramonage.feature.background

/**
 * The kinds of work done in the background, out of the requests: saving a customer never waits for Google or for
 * the geocoding service. What there is to do waits in the database, so that nothing is lost when the back end stops;
 * each run does all of it.
 */
enum class BackgroundWork(
    /** The name of the work in the address that Cloud Tasks calls: `/tasks/<path>`. */
    val path: String,
) {
    CONTACT_SYNC("contact-sync"),
    CALENDAR_SYNC("calendar-sync"),
    ADDRESS_LOCATION("address-location"),
    SAMPLE_DATA("sample-data"),
    ;

    companion object {
        fun ofPath(path: String): BackgroundWork? = entries.firstOrNull { it.path == path }
    }
}

/** Does one kind of work: everything that waits for it in the database. Never two runs of a kind at once. */
interface BackgroundWorker {
    val work: BackgroundWork

    /** Does all that waits; throws when it could not, such as when the database is down, to be run again later. */
    fun run()
}

/** Has a kind of work run soon, out of the current request. */
fun interface BackgroundDispatcher {
    fun dispatch(work: BackgroundWork)
}
