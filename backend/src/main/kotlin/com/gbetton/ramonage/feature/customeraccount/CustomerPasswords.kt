package com.gbetton.ramonage.feature.customeraccount

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.crypto.factory.PasswordEncoderFactories
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.text.Normalizer

/** Has the customers choose their password, with the link received by email. */
@Component
class CustomerPasswords(
    private val accounts: CustomerAccountStore,
    private val encoder: PasswordEncoder,
) {
    /**
     * Opens the account of the customer whom the link was sent to with this [password], or changes the one it has. The
     * link is used up, unless the password is refused.
     */
    @Transactional
    fun choose(
        token: LinkToken,
        password: String,
    ): Outcome {
        val normalized = normalize(password)
        val owner = if (isValid(normalized)) accounts.useLink(token.hash) else return Outcome.InvalidPassword
        owner?.let { accounts.savePassword(it.customerId, checkNotNull(encoder.encode(normalized))) }
        return if (owner == null) Outcome.InvalidLink else Outcome.Saved(owner.email)
    }

    sealed interface Outcome {
        /** The customer signs in with this [email], in its stored form. */
        data class Saved(
            val email: String,
        ) : Outcome

        data object InvalidPassword : Outcome

        data object InvalidLink : Outcome
    }

    companion object {
        const val MIN_LENGTH = 8

        /** What bcrypt reads: it refuses more. An accented letter takes two. */
        const val MAX_BYTES = 72
        private const val MIN_KINDS = 3

        /** Lower case, upper case, digits, and everything else: the same as the front end (common/password.ts). */
        private val KINDS = listOf("\\p{Ll}", "\\p{Lu}", "\\p{Nd}", "[^\\p{Ll}\\p{Lu}\\p{Nd}]").map(::Regex)

        /** The same letters, however the keyboard writes an accent: in one character, or in two. */
        fun normalize(password: String): String = Normalizer.normalize(password, Normalizer.Form.NFC)

        fun isValid(password: String): Boolean =
            password.codePointCount(0, password.length) >= MIN_LENGTH &&
                password.toByteArray().size <= MAX_BYTES &&
                KINDS.count { it.containsMatchIn(password) } >= MIN_KINDS
    }
}

@Configuration
class CustomerPasswordConfig {
    /** bcrypt today; each hash starts with the name of its algorithm, so that it can change later. */
    @Bean
    fun passwordEncoder(): PasswordEncoder = PasswordEncoderFactories.createDelegatingPasswordEncoder()
}
