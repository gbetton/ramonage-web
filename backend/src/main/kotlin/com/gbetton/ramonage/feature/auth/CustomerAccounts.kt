package com.gbetton.ramonage.feature.auth

/**
 * Whether the customers can sign in and use their space, which needs the public site to be open too. Closed, their
 * routes are refused to everyone (see [RouteAccess]) and their sessions end (see [ClosedCustomerAccountsFilter]).
 */
fun interface CustomerAccounts {
    fun areOpen(): Boolean
}
