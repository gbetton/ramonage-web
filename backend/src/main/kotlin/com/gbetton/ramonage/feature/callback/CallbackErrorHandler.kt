package com.gbetton.ramonage.feature.callback

import com.gbetton.ramonage.api.model.CustomerConflict
import com.gbetton.ramonage.feature.customer.CustomerEmailUsedException
import com.gbetton.ramonage.feature.customer.CustomerPhoneUsedException
import com.gbetton.ramonage.feature.customer.InvalidCustomerException
import com.gbetton.ramonage.feature.customer.conflict
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

/** The errors met while creating the customer of a callback request. */
@RestControllerAdvice(assignableTypes = [CallbackController::class])
class CallbackErrorHandler {
    @ExceptionHandler(InvalidCustomerException::class)
    fun invalidCustomer(): ResponseEntity<Unit> = ResponseEntity.badRequest().build()

    @ExceptionHandler(UnknownCallbackRequestException::class)
    fun unknownRequest(): ResponseEntity<Unit> = ResponseEntity.notFound().build()

    @ExceptionHandler(CallbackCustomerExistsException::class)
    fun customerExists(): ResponseEntity<CustomerConflict> = conflict(CustomerConflict.Code.CUSTOMER_EXISTS)

    @ExceptionHandler(CustomerPhoneUsedException::class)
    fun phoneUsed(exception: CustomerPhoneUsedException): ResponseEntity<CustomerConflict> = conflict(exception)

    @ExceptionHandler(CustomerEmailUsedException::class)
    fun emailUsed(): ResponseEntity<CustomerConflict> = conflict(CustomerConflict.Code.EMAIL_USED)
}
