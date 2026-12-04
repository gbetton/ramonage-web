package com.gbetton.ramonage.feature.contacts

import com.gbetton.ramonage.feature.customer.CustomerFields
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.net.URI
import java.time.Duration

class PeopleApiTest {
    private val google = FakeGoogle()
    private val people =
        PeopleApi(
            GoogleContactsProperties(
                account = "ramonage@example.com",
                tokenKey = "00".repeat(32),
                peopleUrl = URI.create(google.url),
                timeout = Duration.ofSeconds(2),
            ),
        )

    private val camille =
        CustomerFields(
            firstName = "Camille",
            lastName = "Durand",
            phone = "06 12 34 56 78",
            email = "camille.durand@example.com",
            address = "12 Rue des Lilas 74000 Annecy",
            notes = "Chien dans le jardin.",
        )

    @AfterEach
    fun stopGoogle() {
        google.close()
    }

    @Test
    fun `finds the contacts that match, with their addresses and numbers`() {
        google.answer(
            "/v1/people:searchContacts",
            """{"results": [{"person": {"resourceName": "people/c1",
            "emailAddresses": [{"value": "camille.durand@example.com"}],
            "phoneNumbers": [{"value": "06 12 34 56 78", "canonicalForm": "+33612345678"}, {"value": "04 50"}]}}]}""",
        )

        val found = people.search("ya29.access", "camille durand")

        assertEquals(
            listOf(FoundContact("people/c1", listOf("camille.durand@example.com"), listOf("+33612345678", "04 50"))),
            found,
        )
        val request = google.requests.single()
        assertEquals("GET", request.method)
        assertTrue(request.uri.contains("query=camille%20durand"), request.uri)
        assertTrue(request.uri.contains("readMask=emailAddresses,phoneNumbers"), request.uri)
    }

    @Test
    fun `finds nothing in an empty answer`() {
        google.answer("/v1/people:searchContacts", "{}")

        assertTrue(people.search("ya29.access", "").isEmpty())
    }

    @Test
    fun `creates the contact of a customer`() {
        google.answer("/v1/people:createContact", """{"resourceName": "people/c1", "etag": "e1"}""")

        assertEquals("people/c1", people.create("ya29.access", camille))

        val sent = google.requests.single().body
        assertTrue(sent.contains(""""givenName":"Camille""""), sent)
        assertTrue(sent.contains(""""familyName":"Durand""""), sent)
        assertTrue(sent.contains(""""value":"06 12 34 56 78""""), sent)
        assertTrue(sent.contains(""""value":"camille.durand@example.com""""), sent)
        assertTrue(sent.contains(""""streetAddress":"12 Rue des Lilas 74000 Annecy""""), sent)
        assertTrue(sent.contains(""""value":"Chien dans le jardin.","contentType":"TEXT_PLAIN""""), sent)
    }

    @Test
    fun `writes the customer over its contact, with the version of the contact`() {
        google.answer("/v1/people/c1", """{"resourceName": "people/c1", "etag": "e1"}""")
        google.answer("/v1/people/c1:updateContact", """{"resourceName": "people/c1", "etag": "e2"}""")

        val updated = people.update("ya29.access", "people/c1", camille.copy(email = null, notes = null))

        assertEquals("people/c1", updated)
        val (read, write) = google.requests
        assertEquals("GET", read.method)
        assertEquals("PATCH", write.method)
        assertTrue(write.uri.contains("updatePersonFields=names,phoneNumbers,emailAddresses,addresses,biographies"))
        // The fields left empty are sent empty, to clear them in Google Contacts.
        assertTrue(write.body.contains(""""etag":"e1""""), write.body)
        assertTrue(write.body.contains(""""emailAddresses":[]"""), write.body)
        assertTrue(write.body.contains(""""biographies":[]"""), write.body)
    }

    @Test
    fun `tells when the contact to update is not there anymore`() {
        google.answer("/v1/people/c1", """{"error": {"code": 404}}""", status = 404)

        assertNull(people.update("ya29.access", "people/c1", camille))
    }

    @Test
    fun `deletes a contact, even one already deleted`() {
        google.answer("/v1/people/c1:deleteContact", "")
        google.answer("/v1/people/c2:deleteContact", """{"error": {"code": 404}}""", status = 404)

        people.delete("ya29.access", "people/c1")
        people.delete("ya29.access", "people/c2")

        assertEquals(listOf("DELETE", "DELETE"), google.requests.map { it.method })
    }

    @Test
    fun `refuses a resource name that is not a contact`() {
        assertThrows<IllegalStateException> { people.delete("ya29.access", "people/../admin") }
    }

    @Test
    fun `tells why Google did not take the change`() {
        mapOf(
            401 to SyncFailureReason.ACCESS_REVOKED,
            403 to SyncFailureReason.GOOGLE_REFUSED,
            400 to SyncFailureReason.GOOGLE_REFUSED,
            429 to SyncFailureReason.GOOGLE_UNAVAILABLE,
            503 to SyncFailureReason.GOOGLE_UNAVAILABLE,
        ).forEach { (status, reason) ->
            FakeGoogle().use { failing ->
                failing.answer("/v1/people:createContact", """{"error": {"code": $status}}""", status = status)
                val api =
                    PeopleApi(
                        GoogleContactsProperties("ramonage@example.com", "00".repeat(32), URI.create(failing.url)),
                    )

                assertEquals(reason, assertThrows<SyncFailure> { api.create("ya29.access", camille) }.reason, "$status")
            }
        }
    }

    @Test
    fun `tells when Google cannot be reached`() {
        val unreachable = URI.create(google.url)
        google.close()
        val api = PeopleApi(GoogleContactsProperties("ramonage@example.com", "00".repeat(32), unreachable))

        assertEquals(
            SyncFailureReason.GOOGLE_UNAVAILABLE,
            assertThrows<SyncFailure> { api.search("ya29.access", "camille") }.reason,
        )
    }
}
