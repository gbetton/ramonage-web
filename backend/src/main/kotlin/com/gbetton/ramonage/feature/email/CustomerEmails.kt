package com.gbetton.ramonage.feature.email

import com.gbetton.ramonage.feature.auth.CustomerAccounts
import com.gbetton.ramonage.feature.company.CompanySettingsStore
import com.gbetton.ramonage.feature.customer.CustomerStore
import org.springframework.context.MessageSource
import org.springframework.stereotype.Component
import java.util.Locale
import java.util.UUID

/** What the emails to the customers about their visits share: whom to write to, the links, and the texts. */
@Component
class CustomerEmails(
    private val customers: CustomerStore,
    private val accounts: CustomerAccounts,
    private val company: CompanySettingsStore,
    private val properties: EmailProperties,
    private val messages: MessageSource,
) {
    /** Where to write to the customer; null when their record has no address, or lost it since. */
    fun addressOf(customerId: UUID): String? = customers.find(customerId)?.fields?.email

    /** Where a [page] of the customer space is; null while it is closed. */
    fun linkTo(page: String): String? = if (accounts.areOpen()) properties.linkTo(page).toString() else null

    /** The texts of messages.properties whose keys start with [prefix]. */
    fun textsOf(prefix: String) = Texts(prefix)

    inner class Texts internal constructor(
        private val prefix: String,
    ) {
        /** The text [key], with its [values]. */
        fun text(
            key: String,
            vararg values: Any,
        ): String = messages.getMessage("$prefix.$key", values, Locale.FRENCH)

        /** How to write to the company, at the end of the email [name]. */
        fun contact(name: String): String =
            company.find().email?.let { text("$name.contactAt", it) } ?: text("$name.contact")
    }

    companion object {
        // The front end has the same addresses (customerSpacePaths.ts).
        const val SPACE_PAGE = "/espace-client"

        /** Where a customer asks for an appointment; leads to the sign-in when signed out. */
        const val REQUEST_PAGE = "/espace-client/rendez-vous"
    }
}
