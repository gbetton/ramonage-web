package com.gbetton.ramonage.feature.customeraccount

import com.gbetton.ramonage.feature.auth.CustomerAccounts
import com.gbetton.ramonage.feature.background.BackgroundDispatcher
import com.gbetton.ramonage.feature.background.BackgroundWork
import com.gbetton.ramonage.feature.background.BackgroundWorker
import com.gbetton.ramonage.feature.customer.CustomerStore
import com.gbetton.ramonage.feature.email.EmailQueue
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

/** The addresses that asked for a link, until their customer is looked for. */
interface CustomerLinkRequestStore {
    /** Keeps the address; asked for again meanwhile, it still gets a single email. */
    fun add(email: String)

    /** Takes all the addresses out. */
    fun takeAll(): List<String>
}

@Repository
class JdbcCustomerLinkRequestStore(
    private val jdbcClient: JdbcClient,
) : CustomerLinkRequestStore {
    override fun add(email: String) {
        jdbcClient
            .sql("INSERT INTO customer_link_request (email) VALUES (:email) ON CONFLICT DO NOTHING")
            .param("email", email)
            .update()
    }

    override fun takeAll(): List<String> =
        jdbcClient
            .sql("DELETE FROM customer_link_request RETURNING email")
            .query { rs, _ -> rs.getString("email") }
            .list()
}

/**
 * Has the links asked for sent by email. The request only keeps the address, a customer's or not, so that neither the
 * answer nor its duration tells which: the customer is looked for in the background.
 */
@Component
class CustomerLinkRequests(
    private val requests: CustomerLinkRequestStore,
    private val customers: CustomerStore,
    private val accounts: CustomerAccounts,
    private val emails: EmailQueue,
    private val dispatcher: BackgroundDispatcher,
) : BackgroundWorker {
    override val work = BackgroundWork.CUSTOMER_LINKS

    /** Asks for a link for this [email], in its stored form (see EmailAddress). */
    fun add(email: String) {
        requests.add(email)
        dispatcher.dispatch(work)
    }

    /** Does at each start what was left waiting. */
    @EventListener(ApplicationReadyEvent::class)
    fun onStart() {
        dispatcher.dispatch(work)
    }

    /**
     * Queues an email for the customer of each address; the others are forgotten, and so are all of them once the
     * accounts are closed. In a single transaction: when it fails, the addresses still wait. The records that share an
     * address get a single email, which says so.
     */
    @Transactional
    override fun run() {
        val addresses = requests.takeAll()
        if (!accounts.areOpen()) return
        for (address in addresses) {
            customers.findByEmail(address).firstOrNull()?.let { emails.add(CustomerLinkEmail.KIND, it.id) }
        }
    }
}
