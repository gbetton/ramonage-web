package com.gbetton.ramonage.feature.contacts

import org.springframework.stereotype.Component
import org.springframework.web.client.RestClientException
import java.time.Clock
import java.time.Duration

/**
 * The access tokens to the contacts, the calendar and the emails of the connected account. Google gives one for about
 * an hour from the refresh token kept at the connection; it is kept until shortly before it expires.
 */
@Component
class GoogleAccessTokens(
    private val accounts: GoogleAccountStore,
    private val properties: GoogleContactsProperties,
    private val google: GoogleOAuth,
) {
    internal var clock: Clock = Clock.systemUTC()

    // The access token, with the refresh token it came from: a new connection gives a new one.
    @Volatile
    private var cached: Pair<String, GoogleAccessToken>? = null

    /** A valid access token, or a [SyncFailure] when there is no account or Google does not give one. */
    fun current(): String {
        val account =
            accounts.find()?.takeIf { it.email == properties.account.lowercase() }
                ?: throw SyncFailure(SyncFailureReason.NOT_CONNECTED)
        val token =
            cached
                ?.takeIf { (refreshToken, token) ->
                    refreshToken == account.refreshToken && token.expiresAt > clock.instant().plus(MARGIN)
                }?.second ?: refreshed(account)
        return token.value
    }

    /** Like [current], for an account that also let the app manage a calendar. */
    fun currentForCalendar(): String {
        if (accounts.find()?.calendarGranted != true) throw SyncFailure(SyncFailureReason.NOT_CONNECTED)
        return current()
    }

    /** Like [current], for an account that also let the app send emails. */
    fun currentForEmail(): String {
        if (accounts.find()?.emailGranted != true) throw SyncFailure(SyncFailureReason.NOT_CONNECTED)
        return current()
    }

    /** Forgets the access token, which Google refused: the next call asks for a new one. */
    fun forget() {
        cached = null
    }

    private fun refreshed(account: ConnectedAccount): GoogleAccessToken =
        try {
            google.refresh(account.refreshToken).also { cached = account.refreshToken to it }
        } catch (error: GoogleAccessRevokedException) {
            // The refresh token will never work again: the account shows as not connected, to connect again. Not a
            // connection made meanwhile, though, which brought a new refresh token.
            accounts.delete(account)
            throw SyncFailure(SyncFailureReason.ACCESS_REVOKED, error)
        } catch (error: RestClientException) {
            throw SyncFailure(SyncFailureReason.GOOGLE_UNAVAILABLE, error)
        }

    private companion object {
        // Renewed a little before it expires, so that it does not expire during a request.
        val MARGIN: Duration = Duration.ofMinutes(1)
    }
}
