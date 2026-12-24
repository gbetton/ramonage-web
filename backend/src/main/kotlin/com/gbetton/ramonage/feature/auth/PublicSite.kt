package com.gbetton.ramonage.feature.auth

/** Whether the visitors can see the public site: closed, its routes are refused to everyone (see [RouteAccess]). */
fun interface PublicSite {
    fun isOpen(): Boolean
}
