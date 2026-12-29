package com.gbetton.ramonage.feature.customeraccount

import com.gbetton.ramonage.feature.auth.CustomerAccountHolders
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

/** An address that asked for a link, to replace a [forgotten] password or to choose the first one. */
data class AskedLink(
    val email: String,
    val forgotten: Boolean,
)

/** The addresses that asked for a link, until their customer is looked for. */
interface CustomerLinkRequestStore {
    /** Keeps the request; an address that asks again meanwhile still gets a single email, for its last request. */
    fun add(request: AskedLink)

    /** Takes all the requests out. */
    fun takeAll(): List<AskedLink>
}

@Repository
class JdbcCustomerLinkRequestStore(
    private val jdbcClient: JdbcClient,
) : CustomerLinkRequestStore {
    override fun add(request: AskedLink) {
        jdbcClient
            .sql(
                """
                INSERT INTO customer_link_request (email, forgotten) VALUES (:email, :forgotten)
                ON CONFLICT (email) DO UPDATE SET forgotten = excluded.forgotten
                """.trimIndent(),
            ).param("email", request.email)
            .param("forgotten", request.forgotten)
            .update()
    }

    override fun takeAll(): List<AskedLink> =
        jdbcClient
            .sql("DELETE FROM customer_link_request RETURNING email, forgotten")
            .query { rs, _ -> AskedLink(rs.getString("email"), rs.getBoolean("forgotten")) }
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
    private val holders: CustomerAccountHolders,
    private val emails: EmailQueue,
    private val dispatcher: BackgroundDispatcher,
) : BackgroundWorker {
    override val work = BackgroundWork.CUSTOMER_LINKS

    /** Asks for a link for this [email], in its stored form (see EmailAddress), for a [forgotten] password or not. */
    fun add(
        email: String,
        forgotten: Boolean,
    ) {
        requests.add(AskedLink(email, forgotten))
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
     * address get a single email, which says so. A customer who asks for a first password but has one is told so by
     * email, as the screen cannot say it.
     */
    @Transactional
    override fun run() {
        val asked = requests.takeAll()
        if (!accounts.areOpen()) return
        for ((email, forgotten) in asked) {
            val customerId = customers.findByEmail(email).firstOrNull()?.id ?: continue
            val hasPassword = !forgotten && holders.hasAccount(customerId)
            emails.add(if (hasPassword) CustomerHasPasswordEmail.KIND else CustomerLinkEmail.KIND, customerId)
        }
    }
}
