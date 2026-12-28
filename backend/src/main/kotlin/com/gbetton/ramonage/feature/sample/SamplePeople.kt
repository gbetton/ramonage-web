package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.common.Insert
import com.gbetton.ramonage.feature.customer.HeatingSystem
import java.text.Normalizer
import java.util.UUID

/** A fictitious customer, at a real address. */
data class SampleCustomer(
    val id: UUID,
    val firstName: String,
    val lastName: String,
    val phone: String,
    val email: String?,
    val address: FoundAddress,
    val notes: String?,
    val inserts: Set<Insert>,
    val fluePipe: Boolean,
    val heatingSystems: Set<HeatingSystem>,
)

/** The name and phone of a fictitious person. */
data class SampleIdentity(
    val firstName: String,
    val lastName: String,
    val phone: String,
)

/**
 * The fictitious identities of the sample customers: made-up names, phones in a range kept for fiction, e-mails at
 * example.com, and varied appliances.
 */
object SamplePeople {
    private const val EMAIL_EVERY = 3
    private const val NOTES_EVERY = 4
    private const val PHONE_DIGITS = 100

    private val FIRST_NAMES =
        listOf(
            "Agathe",
            "Albane",
            "Anatole",
            "Apolline",
            "Aristide",
            "Armel",
            "Aurèle",
            "Bastien",
            "Bérénice",
            "Célestin",
            "Clémence",
            "Colombe",
            "Corentin",
            "Daphné",
            "Désiré",
            "Edmée",
            "Eliott",
            "Éloïse",
            "Ferdinand",
            "Firmin",
            "Gaspard",
            "Gervaise",
            "Hortense",
            "Ignace",
            "Isaure",
            "Jacinthe",
            "Joachim",
            "Léontine",
            "Lucien",
            "Mahaut",
            "Marius",
            "Mathurin",
            "Noémie",
            "Octave",
            "Odile",
            "Philémon",
            "Prudence",
            "Quentin",
            "Rosalie",
            "Séraphin",
            "Sidonie",
            "Solène",
            "Tancrède",
            "Ursule",
            "Valentin",
            "Victoire",
            "Zélie",
        )
    private val LAST_NAMES =
        listOf(
            "Aubertin",
            "Balandras",
            "Bellegarde",
            "Bourdelais",
            "Brissonnet",
            "Chambrelan",
            "Charvieux",
            "Courtenay",
            "Dalmasse",
            "Davignon",
            "Delorgeril",
            "Desmarchais",
            "Duvernois",
            "Escoffet",
            "Faverolles",
            "Fontanieu",
            "Gambetty",
            "Grandsire",
            "Guillerme",
            "Hautecourt",
            "Jouvenel",
            "Labarthe",
            "Lanvellec",
            "Latreille",
            "Malescot",
            "Marcillac",
            "Montrevel",
            "Noirclerc",
            "Orsonnens",
            "Pellissard",
            "Peyrolles",
            "Quillebeuf",
            "Rambures",
            "Riverolles",
            "Rochechaude",
            "Saint-Aubry",
            "Sauveterre",
            "Tardivel",
            "Thorigny",
            "Valdeyron",
            "Vaucelles",
            "Verneuillet",
            "Villaret",
        )
    private val NOTES =
        listOf(
            "Accès par le portail du fond.",
            "Prévenir la veille par téléphone.",
            "Chien dans le jardin.",
            "Conduit difficile d'accès, prévoir l'échelle.",
        )
    private val INSERT_SETS =
        listOf(setOf(Insert.WOOD), setOf(Insert.GAS), setOf(Insert.OIL), setOf(Insert.WOOD, Insert.OIL))
    private val HEATING_SETS =
        listOf(
            setOf(HeatingSystem.WOOD_STOVE),
            setOf(HeatingSystem.INSERT),
            setOf(HeatingSystem.OPEN_FIREPLACE),
            setOf(HeatingSystem.OIL_BOILER),
            setOf(HeatingSystem.INSERT, HeatingSystem.OIL_BOILER),
            setOf(HeatingSystem.RANGE_COOKER),
            setOf(HeatingSystem.CESA, HeatingSystem.WOOD_STOVE),
            setOf(HeatingSystem.OIL_STOVE),
        )

    /** The identifier of the sample customer [index]: always the same, so that adding them again duplicates none. */
    fun customerId(index: Int): UUID = UUID.nameUUIDFromBytes("ramonage-sample-customer-$index".toByteArray())

    /** The fictitious person [index]: their name and phone. */
    fun identity(index: Int) =
        SampleIdentity(
            firstName = FIRST_NAMES[index % FIRST_NAMES.size],
            // Another step through the last names, so that no two people have the same name.
            lastName = LAST_NAMES[(index * 2 + index / LAST_NAMES.size) % LAST_NAMES.size],
            // In the 06 39 98 range, kept by the French regulator for fiction: it never rings anyone.
            phone = "06 39 98 %02d %02d".format(index / PHONE_DIGITS % PHONE_DIGITS, index % PHONE_DIGITS),
        )

    /**
     * The fictitious customers living at the [addresses], one each, in their order; from [firstIndex] on, so that
     * customers added later have other names and phones.
     */
    fun customers(
        addresses: List<FoundAddress>,
        firstIndex: Int = 0,
    ): List<SampleCustomer> =
        addresses.mapIndexed { position, address ->
            val index = firstIndex + position
            val (firstName, lastName, phone) = identity(index)
            val hasEmail = index % EMAIL_EVERY == 0
            SampleCustomer(
                id = customerId(index),
                firstName = firstName,
                lastName = lastName,
                phone = phone,
                // With the index: the names come back after some 2,000 customers, but an address is never given twice.
                email = if (hasEmail) "${ascii(firstName)}.${ascii(lastName)}.$index@example.com" else null,
                address = address,
                notes = if (index % NOTES_EVERY == 1) NOTES[index / NOTES_EVERY % NOTES.size] else null,
                inserts = INSERT_SETS[index % INSERT_SETS.size],
                fluePipe = index % 2 == 0,
                heatingSystems = HEATING_SETS[index % HEATING_SETS.size],
            )
        }

    /** "Éloïse" → "eloise", for an e-mail address. */
    private fun ascii(name: String) =
        Normalizer
            .normalize(name, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "")
            .replace(Regex("[^A-Za-z-]"), "")
            .lowercase()
}
