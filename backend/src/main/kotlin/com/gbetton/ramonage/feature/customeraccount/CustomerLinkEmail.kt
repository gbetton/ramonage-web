package com.gbetton.ramonage.feature.customeraccount

import com.gbetton.ramonage.feature.auth.CustomerAccounts
import com.gbetton.ramonage.feature.company.CompanySettingsStore
import com.gbetton.ramonage.feature.customer.CustomerStore
import com.gbetton.ramonage.feature.email.EmailMessage
import com.gbetton.ramonage.feature.email.EmailProperties
import com.gbetton.ramonage.feature.email.EmailWriter
import org.springframework.context.MessageSource
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.Locale
import java.util.UUID

/**
 * Writes the email with the link to choose a password. The link is made here, as the email is sent, so that its token
 * never waits in the queue. An address shared by several records opens no account: the email asks to write to the
 * company instead.
 */
@Component
class CustomerLinkEmail(
    private val customers: CustomerStore,
    private val links: CustomerAccountStore,
    private val accounts: CustomerAccounts,
    private val company: CompanySettingsStore,
    private val properties: EmailProperties,
    private val texts: MessageSource,
) : EmailWriter {
    override val kind = KIND

    override fun write(customerId: UUID): EmailMessage? {
        val address = customers.find(customerId)?.fields?.email
        return when {
            // The record lost its address, or the accounts were closed, since the link was asked for.
            address == null || !accounts.areOpen() -> null

            customers.findByEmail(address).size > 1 -> message(address, "shared")

            else -> message(address, "link", newLink(LinkOwner(customerId, address)))
        }
    }

    private fun newLink(owner: LinkOwner): String {
        val token = LinkToken.create()
        links.addLink(token.hash, owner, VALIDITY)
        // After the #, which a browser keeps to itself: the token is in no log.
        return "${properties.siteUrl.resolve(PASSWORD_PAGE)}#${token.value}"
    }

    private fun message(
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
        const val KIND = "customer-link"

        /** The screens and the email tell it too. */
        val VALIDITY: Duration = Duration.ofHours(1)

        /** The page of the front end that reads the token (customerSignInPaths.ts). */
        internal const val PASSWORD_PAGE = "/espace-client/mot-de-passe"
    }
}
