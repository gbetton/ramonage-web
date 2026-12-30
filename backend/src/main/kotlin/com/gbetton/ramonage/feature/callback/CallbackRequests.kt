package com.gbetton.ramonage.feature.callback

import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/** Published once a visitor asked to be called back, in the same transaction, for what tells the administrators. */
data object CallbackRequested

/** Receives the requests of the visitors. */
@Component
class CallbackRequests(
    private val store: CallbackRequestStore,
    private val events: ApplicationEventPublisher,
) {
    @Transactional
    fun send(request: CallbackRequest) {
        store.insert(request)
        events.publishEvent(CallbackRequested)
    }
}
