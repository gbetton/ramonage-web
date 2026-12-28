package com.gbetton.ramonage.feature.sample

import com.gbetton.ramonage.common.FrenchPhone
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SamplePeopleTest {
    private val customers = SamplePeople.customers(sampleAddresses())

    @Test
    fun `gives each address a fictitious customer with a name of their own`() {
        assertEquals(100, customers.size)
        assertEquals(100, customers.map { "${it.firstName} ${it.lastName}" }.toSet().size)
        assertEquals(100, customers.map { it.id }.toSet().size)
        assertEquals(SamplePeople.customerId(7), customers[7].id)
        assertEquals("1 Rue de l'Exemple 74000 Ville", customers[0].address.label)
    }

    @Test
    fun `gives phones of the range kept for fiction, and e-mails at example com`() {
        assertEquals(100, customers.map { it.phone }.toSet().size)
        customers.forEach {
            assertTrue(it.phone.startsWith("06 39 98 "), it.phone)
            assertTrue(FrenchPhone.isValid(it.phone), it.phone)
        }
        val emails = customers.mapNotNull { it.email }
        assertTrue(emails.size in 30..40)
        emails.forEach { assertTrue(Regex("[a-z-]+\\.[a-z-]+\\.\\d+@example\\.com").matches(it), it) }
    }

    @Test
    fun `never gives an e-mail twice, even once the names come back`() {
        val emails =
            (0 until 5_000 step 100)
                .flatMap {
                    SamplePeople.customers(
                        sampleAddresses(),
                        firstIndex = it,
                    )
                }.mapNotNull { it.email }

        assertEquals(emails.size, emails.toSet().size)
    }

    @Test
    fun `gives every customer appliances, as the form asks, and notes to some`() {
        customers.forEach {
            assertTrue(it.inserts.isNotEmpty())
            assertTrue(it.heatingSystems.isNotEmpty())
        }
        assertEquals(setOf(true, false), customers.map { it.fluePipe }.toSet())
        assertTrue(customers.count { it.notes != null } in 20..30)
    }

    @Test
    fun `gives the customers added later other names and phones`() {
        val first = SamplePeople.customers(sampleAddresses().take(5))
        val later = SamplePeople.customers(sampleAddresses().take(5), firstIndex = 5)

        assertTrue(first.map { it.phone }.intersect(later.map { it.phone }.toSet()).isEmpty())
        assertEquals("06 39 98 00 05", later.first().phone)
        assertEquals(
            "06 39 98 00 00",
            SamplePeople.customers(sampleAddresses().take(1), firstIndex = 10_000).single().phone,
        )
    }
}
