package com.gbetton.ramonage.feature.contacts

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.web.client.ResourceAccessException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class GoogleAccessTokensTest {
    private val accounts = InMemoryGoogleAccountStore()
    private val google = mockk<GoogleOAuth>()
    private val now = Instant.parse("2026-12-04T10:00:00Z")
    private val tokens =
        GoogleAccessTokens(
            accounts,
            GoogleContactsProperties(account = "Ramonage@example.com", tokenKey = "00".repeat(32)),
            google,
        ).apply { clock = Clock.fixed(now, ZoneOffset.UTC) }

    private fun connect(refreshToken: String = "1//refresh-token") =
        accounts.save("ramonage@example.com", refreshToken, by = "admin@example.com")

    private fun failure(block: () -> Unit) = assertThrows<SyncFailure> { block() }.reason

    @Test
    fun `fails when no account is connected, or another one`() {
        assertEquals(SyncFailureReason.NOT_CONNECTED, failure { tokens.current() })

        accounts.save("ancien@example.com", "1//refresh-token", by = "admin@example.com")
        assertEquals(SyncFailureReason.NOT_CONNECTED, failure { tokens.current() })
    }

    @Test
    fun `gives no access to the calendar of an account that was only asked for its contacts`() {
        every { google.refresh(any()) } returns GoogleAccessToken("ya29.first", now.plusSeconds(3600))
        connect()
        assertEquals("ya29.first", tokens.currentForCalendar())

        accounts.account = accounts.account?.copy(calendarGranted = false)

        assertEquals("ya29.first", tokens.current())
        assertEquals(SyncFailureReason.NOT_CONNECTED, failure { tokens.currentForCalendar() })
    }

    @Test
    fun `sends no email for an account that was not asked for it`() {
        every { google.refresh(any()) } returns GoogleAccessToken("ya29.first", now.plusSeconds(3600))
        connect()
        assertEquals("ya29.first", tokens.currentForEmail())

        accounts.account = accounts.account?.copy(emailGranted = false)

        assertEquals("ya29.first", tokens.currentForCalendar())
        assertEquals(SyncFailureReason.NOT_CONNECTED, failure { tokens.currentForEmail() })
    }

    @Test
    fun `gives the backups a new access of their own, for Google Drive only`() {
        every { google.refresh("1//refresh-token") } returns GoogleAccessToken("ya29.all", now.plusSeconds(3600))
        every { google.refresh("1//refresh-token", "https://www.googleapis.com/auth/drive.file") } returnsMany
            listOf("ya29.drive-1", "ya29.drive-2").map { GoogleAccessToken(it, now.plusSeconds(3600)) }
        connect()

        assertEquals("ya29.all", tokens.current())
        assertEquals("ya29.drive-1", tokens.forBackups().value)
        assertEquals("ya29.drive-2", tokens.forBackups().value)
        assertEquals("ya29.all", tokens.current())
    }

    @Test
    fun `gives the backups no access without the permission, nor once it was withdrawn`() {
        connect()
        accounts.account = accounts.account?.copy(driveGranted = false)
        assertEquals(SyncFailureReason.NOT_CONNECTED, failure { tokens.forBackups() })

        connect()
        every { google.refresh(any(), any()) } throws GoogleAccessRevokedException()
        assertEquals(SyncFailureReason.ACCESS_REVOKED, failure { tokens.forBackups() })
        assertNull(accounts.find())
    }

    @Test
    fun `keeps an access token until shortly before it expires`() {
        connect()
        every { google.refresh("1//refresh-token") } returnsMany
            listOf(
                GoogleAccessToken("ya29.first", now.plus(Duration.ofMinutes(30))),
                GoogleAccessToken("ya29.second", now.plus(Duration.ofHours(1))),
            )

        assertEquals("ya29.first", tokens.current())
        assertEquals("ya29.first", tokens.current())
        tokens.clock = Clock.fixed(now.plus(Duration.ofMinutes(29).plusSeconds(30)), ZoneOffset.UTC)
        assertEquals("ya29.second", tokens.current())
    }

    @Test
    fun `asks for a new one once forgotten, or after a new connection`() {
        connect()
        every { google.refresh(any()) } returnsMany
            listOf("ya29.first", "ya29.second", "ya29.third").map { GoogleAccessToken(it, now.plusSeconds(3600)) }

        tokens.current()
        tokens.forget()
        assertEquals("ya29.second", tokens.current())
        connect("1//other")
        assertEquals("ya29.third", tokens.current())
        verify { google.refresh("1//other") }
    }

    @Test
    fun `forgets the account whose access was withdrawn`() {
        connect()
        every { google.refresh(any()) } throws GoogleAccessRevokedException()

        assertEquals(SyncFailureReason.ACCESS_REVOKED, failure { tokens.current() })
        assertNull(accounts.find())
    }

    @Test
    fun `keeps a connection made while the old access was refused`() {
        connect("1//old")
        every { google.refresh("1//old") } answers {
            connect("1//new")
            throw GoogleAccessRevokedException()
        }

        assertEquals(SyncFailureReason.ACCESS_REVOKED, failure { tokens.current() })
        assertEquals("1//new", accounts.find()?.refreshToken)
    }

    @Test
    fun `keeps the account when Google does not answer`() {
        connect()
        every { google.refresh(any()) } throws ResourceAccessException("timeout")

        assertEquals(SyncFailureReason.GOOGLE_UNAVAILABLE, failure { tokens.current() })
        assertEquals("ramonage@example.com", accounts.find()?.email)
    }
}
