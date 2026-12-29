package com.gbetton.ramonage.feature.customeraccount

import com.gbetton.ramonage.feature.auth.CustomerAccounts
import com.gbetton.ramonage.feature.company.CompanySettingsStore
import com.gbetton.ramonage.feature.customer.CustomerStore
import com.gbetton.ramonage.feature.email.EmailMessage
import com.gbetton.ramonage.feature.email.EmailProperties
import org.springframework.context.MessageSource
import org.springframework.stereotype.Component
import java.util.Locale
import java.util.UUID

/** What the emails of the customer accounts share. */
@Component
class CustomerAccountEmails(
    private val customers: CustomerStore,
    private val accounts: CustomerAccounts,
    private val company: CompanySettingsStore,
    private val properties: EmailProperties,
    private val texts: MessageSource,
) {
    /** Where to write to the customer; null when their record lost its address, or the accounts were closed, since. */
    fun addressOf(customerId: UUID): String? =
        customers
            .find(customerId)
            ?.fields
            ?.email
            ?.takeIf { accounts.areOpen() }

    fun isShared(address: String): Boolean = customers.findByEmail(address).size > 1

    /** Where a [page] of the front end is, with the [token] it reads, if any. */
    fun linkTo(
        page: String,
        token: LinkToken? = null,
    ): String {
        val url = properties.siteUrl.resolve(page).toString()
        // After the #, which a browser keeps to itself: the token is in no log.
        return if (token == null) url else "$url#${token.value}"
    }

    /** The [text] of messages.properties, with its [values], then how to write to the company. */
    fun message(
        to: String,
        text: String,
        vararg values: String,
    ): EmailMessage {
        val contact = company.find().email
        val howToWrite = if (contact == null) text("$text.contact") else text("$text.contactAt", contact)
        return EmailMessage(to, text("$text.subject"), text("$text.text", *values, howToWrite))
    }

    private fun text(
        key: String,
        vararg values: String,
    ): String = texts.getMessage("customerAccount.email.$key", values, Locale.FRENCH)

    companion object {
        /** Where a first password is chosen: the front end has the same addresses (customerSignInPaths.ts). */
        const val PASSWORD_PAGE = "/espace-client/mot-de-passe"

        /** Where a forgotten password is replaced; without a token, where the link to do so is asked for. */
        const val FORGOTTEN_PASSWORD_PAGE = "/espace-client/mot-de-passe-oublie"
    }
}
