package com.gbetton.ramonage.feature.opening

/** What is open to the visitors of this instance. */
data class SiteOpening(
    val publicSite: Boolean,
    /** The setting alone: the customer account is only open while the public site is too. */
    val customerAccount: Boolean,
)

/** Where the opening is kept: there is always one, with everything closed at the creation of the database. */
interface SiteOpeningStore {
    fun find(): SiteOpening

    /** Replaces the opening, on behalf of the administrator [by]. */
    fun save(
        opening: SiteOpening,
        by: String,
    )
}
