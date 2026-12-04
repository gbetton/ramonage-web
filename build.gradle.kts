import io.gitlab.arturbosch.detekt.Detekt

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.spring) apply false
    alias(libs.plugins.spring.boot) apply false
    alias(libs.plugins.spring.dependency.management) apply false
    alias(libs.plugins.openapi.generator) apply false
    alias(libs.plugins.spotless)
    alias(libs.plugins.detekt)
    alias(libs.plugins.kover) apply false
}

val ktlintVersion = libs.versions.ktlint.get()

spotless {
    // Targets list source folders explicitly: scanning the whole tree would
    // also walk build/ and node_modules/ directories.
    kotlin {
        target("backend/src/**/*.kt")
        ktlint(ktlintVersion)
    }
    kotlinGradle {
        target("*.gradle.kts", "backend/*.gradle.kts")
        ktlint(ktlintVersion)
    }
    format("misc") {
        target(
            "*.md",
            "docs/**/*.md",
            ".github/**/*.md",
            ".github/**/*.yml",
            "api/**/*.yaml",
            "backend/src/**/*.yaml",
            "backend/src/**/*.sql",
            "config/**/*.yml",
            "gradle/*.toml",
            "compose.yaml",
            ".gitignore",
            ".editorconfig",
        )
        trimTrailingWhitespace()
        endWithNewline()
    }
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(files("config/detekt/detekt.yml"))
    source.setFrom(files("backend/src/main/kotlin", "backend/src/test/kotlin"))
    parallel = true
}

tasks.withType<Detekt>().configureEach {
    // The highest JVM target detekt 1.23 knows; it only affects type resolution in analysis.
    jvmTarget = "22"
    reports {
        html.required.set(true)
        sarif.required.set(true)
        xml.required.set(false)
        txt.required.set(false)
        md.required.set(false)
    }
}
