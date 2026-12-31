package com.gbetton.ramonage.feature.customeraccount

import com.gbetton.ramonage.feature.email.EmailMessage
import com.gbetton.ramonage.feature.email.EmailWriter
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.UUID

/**
 * Writes the email with the link to choose a password, the first one or in place of a forgotten one. The link is made
 * here, as the email is sent, so that its token never waits in the queue. An address shared by several records opens no
 * account: the email asks to write to the company instead.
 */
@Component
class CustomerLinkEmail(
    private val emails: CustomerAccountEmails,
    private val links: CustomerAccountStore,
) : EmailWriter {
    override val kind = KIND

    override fun write(
        customerId: UUID,
        changeId: Long?,
    ): EmailMessage? {
        val address = emails.addressOf(customerId)
        return when {
            address == null -> null
            emails.isShared(address) -> emails.message(address, "shared")
            else -> linkEmail(LinkOwner(customerId, address))
        }
    }

    private fun linkEmail(owner: LinkOwner): EmailMessage {
        val token = LinkToken.create()
        links.addLink(token.hash, owner, VALIDITY)
        val (text, page) =
            if (links.hasPassword(owner.customerId)) {
                "forgotten" to CustomerAccountEmails.FORGOTTEN_PASSWORD_PAGE
            } else {
                "link" to CustomerAccountEmails.PASSWORD_PAGE
            }
        return emails.message(owner.email, text, emails.linkTo(page, token))
    }

    companion object {
        const val KIND = "customer-link"

        /** The screens and the email tell it too. */
        val VALIDITY: Duration = Duration.ofHours(1)
    }
}

/**
 * Tells a customer who asked for a first password that they already have one, and leads to where a forgotten one is
 * replaced.
 */
@Component
class CustomerHasPasswordEmail(
    private val emails: CustomerAccountEmails,
    private val accounts: CustomerAccountStore,
) : EmailWriter {
    override val kind = KIND

    override fun write(
        customerId: UUID,
        changeId: Long?,
    ): EmailMessage? {
        val address = emails.addressOf(customerId)
        return when {
            // The password went meanwhile, with the account of the previous address of the record.
            address == null || !accounts.hasPassword(customerId) -> null

            emails.isShared(address) -> emails.message(address, "shared")

            else -> emails.message(address, "existing", emails.linkTo(CustomerAccountEmails.FORGOTTEN_PASSWORD_PAGE))
        }
    }

    companion object {
        const val KIND = "customer-has-password"
    }
}
