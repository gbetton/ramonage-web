package com.gbetton.ramonage

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.extension
import kotlin.io.path.name
import kotlin.io.path.readLines
import kotlin.io.path.walk

/**
 * Keeps the features to the dependencies chosen in docs/ARCHITECTURE.md, read from the imports of the sources: a new
 * feature, or a new dependency, is a choice to write in [ALLOWED] and in that page.
 */
class FeatureDependenciesTest {
    private data class Import(
        val feature: String,
        val file: String,
        val imported: String,
    )

    private val imports: List<Import> =
        SOURCES
            .walk()
            .filter { it.extension == "kt" }
            .flatMap { file -> file.readLines().mapNotNull { importOf(file, it) } }
            .toList()

    private fun importOf(
        file: Path,
        line: String,
    ): Import? {
        val imported = line.takeIf { it.startsWith("import $ROOT.") }?.removePrefix("import $ROOT.") ?: return null
        return Import(SOURCES.relativize(file).first().name, file.name, imported)
    }

    @Test
    fun `finds the features`() {
        val features =
            SOURCES
                .walk()
                .map { SOURCES.relativize(it).first().name }
                .toSet()

        assertTrue("customer" in features, "The features are not found in $SOURCES")
        assertEquals(emptySet<String>(), features - ALLOWED.keys, "Declare these features in ALLOWED")
    }

    @Test
    fun `keeps each feature to its dependencies`() {
        val unexpected =
            imports
                .filter { it.imported.startsWith("feature.") }
                .map { it to it.imported.removePrefix("feature.").substringBefore('.') }
                .filter { (import, target) -> target != import.feature }
                .filterNot { (import, target) -> target in ALLOWED[import.feature].orEmpty() }
                .map { (import, target) -> "${import.feature} -> $target (${import.file})" }
                .distinct()

        assertEquals(emptyList<String>(), unexpected, "See docs/ARCHITECTURE.md before allowing these dependencies")
    }

    @Test
    fun `answers the customers with their own models only`() {
        val shared =
            imports
                .filter { it.feature == CUSTOMER_SPACE && it.imported.startsWith("api.model.") }
                .map { it.imported.removePrefix("api.model.") }
                .filterNot { it.startsWith("Space") }

        assertEquals(emptyList<String>(), shared, "A model of the administrators may hold what customers must not read")
    }

    private companion object {
        const val ROOT = "com.gbetton.ramonage"
        const val CUSTOMER_SPACE = "customerspace"

        // Gradle runs the tests from the folder of the module.
        val SOURCES: Path = Path("src/main/kotlin/com/gbetton/ramonage/feature")

        /** The features that each feature may import, those of the epic #148 still to come included. */
        val ALLOWED: Map<String, Set<String>> =
            mapOf(
                "absence" to setOf("auth"),
                "address" to emptySet(),
                "admin" to setOf("auth", "instance"),
                "alert" to setOf("admin", "auth", "background", "customer", "email"),
                "appointment" to setOf("auth", "customer", "history", "location", "services"),
                "appointmentemail" to setOf("appointment", "email", "history"),
                "appointmentrequest" to
                    setOf("appointment", "auth", "availability", "email", "services"),
                "auth" to setOf("admin", "background", "contacts"),
                "availability" to setOf("absence", "appointment", "auth", "location", "services", "workinghours"),
                "background" to setOf("auth"),
                "calendar" to
                    setOf("appointment", "auth", "background", "contacts", "customer", "history", "sample"),
                "callback" to setOf("auth", "background", "customer", "services"),
                "company" to setOf("auth"),
                "contacts" to setOf("auth", "background", "customer", "history", "sample"),
                "customer" to setOf("appointment", "auth", "history"),
                "customeraccount" to setOf("auth", "background", "company", "customer", "email"),
                CUSTOMER_SPACE to
                    setOf(
                        "address",
                        "appointment",
                        "appointmentrequest",
                        "auth",
                        "availability",
                        "callback",
                        "customer",
                        "customeraccount",
                        "invoice",
                        "services",
                    ),
                "email" to setOf("admin", "auth", "background", "company", "contacts", "customer", "instance"),
                "history" to setOf("background"),
                "instance" to emptySet(),
                "invoice" to setOf("auth", "customer"),
                "location" to setOf("address", "background", "customer"),
                "notice" to setOf("appointment", "auth", "customer"),
                "opening" to setOf("admin", "auth"),
                "phone" to setOf("admin", "appointmentrequest", "auth", "background", "callback"),
                "planning" to setOf("auth"),
                "retention" to setOf("appointment", "auth", "background", "customer", "customeraccount"),
                "route" to setOf("address", "appointment", "auth", "location", "planning"),
                "sample" to
                    setOf(
                        "absence",
                        "address",
                        "appointment",
                        "auth",
                        "background",
                        "callback",
                        "customer",
                        "instance",
                        "location",
                        "route",
                        "services",
                        "workinghours",
                    ),
                "services" to setOf("auth"),
                "status" to emptySet(),
                "waiting" to setOf("appointmentrequest", "callback"),
                "workinghours" to setOf("auth"),
            )
    }
}
