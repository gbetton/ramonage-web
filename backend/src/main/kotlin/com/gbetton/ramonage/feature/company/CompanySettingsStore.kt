package com.gbetton.ramonage.feature.company

/** What the public pages say of the company. */
data class CompanySettings(
    /** A French number in its usual form; null when none is shown. */
    val phone: String?,
)

/** Where the settings of the company are kept: there are always some, empty at the creation of the database. */
interface CompanySettingsStore {
    fun find(): CompanySettings

    /** Replaces the settings, on behalf of the administrator [by]. */
    fun save(
        settings: CompanySettings,
        by: String,
    )
}
