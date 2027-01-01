package com.gbetton.ramonage.common

/** Who makes a change. */
sealed interface Author {
    /** What the database keeps of them, where it holds the address of an administrator, and what the API gives. */
    val recorded: String

    /** An administrator, by the address of their Google account. */
    data class Admin(
        val email: String,
    ) : Author {
        override val recorded = email
    }

    /** The customer whose record it is: a word that is no address, and names nobody. */
    data object Customer : Author {
        override val recorded = "customer"
    }

    /** The app by itself, such as at the end of a retention period: a word too. */
    data object Automatic : Author {
        override val recorded = "automatic"
    }
}
