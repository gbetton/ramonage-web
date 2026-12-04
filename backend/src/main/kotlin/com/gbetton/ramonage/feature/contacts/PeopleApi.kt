package com.gbetton.ramonage.feature.contacts

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonInclude
import com.gbetton.ramonage.feature.customer.CustomerFields
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpStatus
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.RestClientResponseException
import org.springframework.web.client.body
import java.net.http.HttpClient

/** A contact found in Google Contacts, with what tells whether it is a customer's. */
data class FoundContact(
    val resourceName: String,
    val emails: List<String>,
    val phones: List<String>,
)

/**
 * The contacts of the connected account, through the Google People API. Every failure is a [SyncFailure] with its
 * reason.
 */
@Component
class PeopleApi internal constructor(
    private val people: RestClient,
) {
    @Autowired
    constructor(properties: GoogleContactsProperties) : this(
        RestClient
            .builder()
            .baseUrl(properties.peopleUrl.toString())
            .requestFactory(
                JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(properties.timeout).build())
                    .apply { setReadTimeout(properties.timeout) },
            ).build(),
    )

    /** The contacts that match the text: an address, a phone number or a name. */
    fun search(
        token: String,
        query: String,
    ): List<FoundContact> =
        call {
            people
                .get()
                .uri("/v1/people:searchContacts?query={query}&readMask=emailAddresses,phoneNumbers&pageSize=10", query)
                .headers { it.setBearerAuth(token) }
                .retrieve()
                .body<SearchResponse>()
                ?.results
                .orEmpty()
                .mapNotNull { it.person }
                .map { person ->
                    FoundContact(
                        // Google gives a resource name to every contact it finds.
                        resourceName = checkNotNull(person.resourceName),
                        emails = person.emailAddresses.orEmpty().mapNotNull { it.value },
                        phones = person.phoneNumbers.orEmpty().mapNotNull { it.canonicalForm ?: it.value },
                    )
                }
        }

    /** Creates the contact of a customer, and returns its resource name. */
    fun create(
        token: String,
        customer: CustomerFields,
    ): String =
        call {
            people
                .post()
                .uri("/v1/people:createContact?personFields=metadata")
                .headers { it.setBearerAuth(token) }
                .body(Person.of(customer))
                .retrieve()
                .body<Person>()
                .let { checkNotNull(it?.resourceName) }
        }

    /** Writes the customer over the contact, and returns its resource name; null if the contact is not there. */
    fun update(
        token: String,
        resourceName: String,
        customer: CustomerFields,
    ): String? =
        call {
            val contact = ContactId.of(resourceName)
            try {
                // Google refuses a change made without the version of the contact it applies to.
                val current =
                    people
                        .get()
                        .uri("/v1/people/{id}?personFields=metadata", contact.id)
                        .headers { it.setBearerAuth(token) }
                        .retrieve()
                        .body<Person>()
                people
                    .patch()
                    .uri("/v1/people/{id}:updateContact?updatePersonFields=$WRITTEN_FIELDS", contact.id)
                    .headers { it.setBearerAuth(token) }
                    .body(Person.of(customer).copy(etag = current?.etag))
                    .retrieve()
                    .body<Person>()
                    ?.resourceName ?: resourceName
            } catch (_: HttpClientErrorException.NotFound) {
                // Deleted in Google Contacts since: the caller creates it again.
                null
            }
        }

    /** Deletes the contact; nothing if it is not there anymore. */
    fun delete(
        token: String,
        resourceName: String,
    ) {
        call {
            try {
                people
                    .delete()
                    .uri("/v1/people/{id}:deleteContact", ContactId.of(resourceName).id)
                    .headers { it.setBearerAuth(token) }
                    .retrieve()
                    .toBodilessEntity()
            } catch (_: HttpClientErrorException.NotFound) {
                // Already deleted in Google Contacts.
            }
        }
    }

    private fun <T> call(request: () -> T): T =
        try {
            request()
        } catch (error: RestClientResponseException) {
            val status = error.statusCode
            val reason =
                when {
                    status.isSameCodeAs(HttpStatus.UNAUTHORIZED) -> {
                        SyncFailureReason.ACCESS_REVOKED
                    }

                    status.isSameCodeAs(HttpStatus.TOO_MANY_REQUESTS) || status.is5xxServerError -> {
                        SyncFailureReason.GOOGLE_UNAVAILABLE
                    }

                    else -> {
                        SyncFailureReason.GOOGLE_REFUSED
                    }
                }
            throw SyncFailure(reason, error)
        } catch (error: RestClientException) {
            throw SyncFailure(SyncFailureReason.GOOGLE_UNAVAILABLE, error)
        }

    /** The id of a contact, from its resource name: a path variable, so that it is encoded as one. */
    private data class ContactId(
        val id: String,
    ) {
        companion object {
            private val RESOURCE_NAME = Regex("^people/([A-Za-z0-9_-]+)$")

            fun of(resourceName: String) =
                ContactId(
                    checkNotNull(RESOURCE_NAME.find(resourceName)?.groupValues?.get(1)) {
                        "Not a contact: $resourceName"
                    },
                )
        }
    }

    // The JSON of the People API, reduced to what the synchronization reads and writes.
    @JsonIgnoreProperties(ignoreUnknown = true)
    data class SearchResponse(
        val results: List<SearchResult>? = null,
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class SearchResult(
        val person: Person? = null,
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    data class Person(
        val resourceName: String? = null,
        val etag: String? = null,
        val names: List<Name>? = null,
        val phoneNumbers: List<Value>? = null,
        val emailAddresses: List<Value>? = null,
        val addresses: List<Address>? = null,
        val biographies: List<Biography>? = null,
    ) {
        companion object {
            /** The customer as a contact: every written field is sent, empty to clear it. */
            fun of(customer: CustomerFields) =
                Person(
                    names = listOf(Name(givenName = customer.firstName, familyName = customer.lastName)),
                    phoneNumbers = listOf(Value(value = customer.phone)),
                    emailAddresses = listOfNotNull(customer.email?.let { Value(value = it) }),
                    addresses = listOf(Address(streetAddress = customer.address)),
                    biographies = listOfNotNull(customer.notes?.let { Biography(value = it) }),
                )
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    data class Name(
        val givenName: String? = null,
        val familyName: String? = null,
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    data class Value(
        val value: String? = null,
        val canonicalForm: String? = null,
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class Address(
        val streetAddress: String? = null,
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class Biography(
        val value: String? = null,
        val contentType: String = "TEXT_PLAIN",
    )

    private companion object {
        // The fields of the contact that the app writes; the others, set in Google Contacts, are kept.
        const val WRITTEN_FIELDS = "names,phoneNumbers,emailAddresses,addresses,biographies"
    }
}
