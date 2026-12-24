package com.gbetton.ramonage.feature.opening

import com.gbetton.ramonage.feature.auth.PublicSite
import org.springframework.stereotype.Component

/** Asked at each request, hence kept for a few seconds: see [SiteOpeningMemory]. */
@Component
class StoredPublicSite(
    private val memory: SiteOpeningMemory,
) : PublicSite {
    override fun isOpen(): Boolean = memory.find().publicSite
}
