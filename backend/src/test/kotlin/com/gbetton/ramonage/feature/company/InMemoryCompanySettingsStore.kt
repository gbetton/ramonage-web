package com.gbetton.ramonage.feature.company

/** A [CompanySettingsStore] in memory, for tests without a database: empty at first, like the one of the migration. */
class InMemoryCompanySettingsStore : CompanySettingsStore {
    var settings = CompanySettings(phone = null, email = null)
    var updatedBy: String? = null

    override fun find(): CompanySettings = settings

    override fun save(
        settings: CompanySettings,
        by: String,
    ) {
        this.settings = settings
        updatedBy = by
    }
}
