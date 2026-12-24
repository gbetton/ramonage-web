package com.gbetton.ramonage.feature.opening

import com.gbetton.ramonage.feature.auth.PublicSite
import org.springframework.stereotype.Component

/** Read at each request, so that a change applies at once. */
@Component
class StoredPublicSite(
    private val store: SiteOpeningStore,
) : PublicSite {
    override fun isOpen(): Boolean = store.find().publicSite
}
