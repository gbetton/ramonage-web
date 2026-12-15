import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.spring)
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spring.dependency.management)
    alias(libs.plugins.openapi.generator)
    alias(libs.plugins.kover)
}

// The version comes from the version tag vX.Y.Z when the production instance is deployed
// (.github/workflows/deploy.yml): elsewhere, locally and on the test instance, it is "dev".
version = providers.gradleProperty("appVersion").getOrElse("dev")

kotlin {
    jvmToolchain(25)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_25)
        // Null-safety annotations of Spring (JSpecify) are enforced by the compiler.
        freeCompilerArgs.add("-Xjsr305=strict")
        allWarningsAsErrors.set(true)
    }
}

val generatedApiDir = layout.buildDirectory.dir("generated/openapi")

// Generates the Spring interfaces and models from the OpenAPI contract: a controller that drifts from the contract
// does not compile.
openApiGenerate {
    generatorName.set("kotlin-spring")
    inputSpec.set(rootProject.file("api/openapi.yaml").absolutePath)
    outputDir.set(generatedApiDir)
    apiPackage.set("com.gbetton.ramonage.api")
    modelPackage.set("com.gbetton.ramonage.api.model")
    configOptions.set(
        mapOf(
            "interfaceOnly" to "true",
            "useSpringBoot3" to "true",
            "useTags" to "true",
            "skipDefaultInterface" to "true",
            "documentationProvider" to "none",
            "annotationLibrary" to "none",
            "enumPropertyNaming" to "UPPERCASE",
            "sourceFolder" to "src/main/kotlin",
            // Property inclusion and null handling are left to the global ObjectMapper.
            "generateJsonIncludeAnnotations" to "false",
            "generateJsonSetterNullsAnnotations" to "false",
        ),
    )
    globalProperties.set(mapOf("apis" to "", "models" to ""))
}

sourceSets {
    main {
        kotlin.srcDir(generatedApiDir.map { it.dir("src/main/kotlin") })
    }
}

tasks.named("compileKotlin") {
    dependsOn(tasks.named("openApiGenerate"))
}

springBoot {
    buildInfo {
        // Without the build time, build-info.properties only changes with the version: the jar and the tests stay up
        // to date, and come from the build cache, when nothing else changed. Only the version is used (/api/status).
        excludes.set(setOf("time"))
    }
}

tasks.bootRun {
    // Runs from the repository root, where compose.yaml and the local configuration live.
    workingDir = rootProject.projectDir
}

dependencies {
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.spring.boot.starter.jdbc)
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.spring.boot.starter.security.oauth2.client)
    // The sessions are kept in the database, so that they outlast a restart of the back end.
    implementation(libs.spring.boot.starter.session.jdbc)
    implementation(libs.flyway.database.postgresql)
    implementation(libs.google.api.client)
    // The token of the service account that Cloud Run runs the back end as, to create the Cloud Tasks tasks.
    implementation(libs.google.auth.library)
    implementation(libs.jackson.module.kotlin)
    implementation(libs.kotlin.reflect)
    runtimeOnly(libs.postgresql)
    // Starts the PostgreSQL container of compose.yaml with bootRun; never packaged.
    developmentOnly(libs.spring.boot.docker.compose)

    testImplementation(libs.spring.boot.starter.webmvc.test)
    testImplementation(libs.spring.boot.starter.security.oauth2.client.test)
    testImplementation(libs.spring.boot.testcontainers)
    testImplementation(platform(libs.testcontainers.bom))
    testImplementation(libs.testcontainers.junit.jupiter)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.mockk)
    testImplementation(libs.springmockk)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}

// Test coverage, measured by Kover on every test run; `check` (and so `build`) fails below the minimum.
kover {
    reports {
        filters {
            excludes {
                // Generated from the OpenAPI contract: its behavior is tested through the controllers.
                packages("com.gbetton.ramonage.api", "com.gbetton.ramonage.api.model")
            }
        }
        total {
            html { onCheck = true }
            xml { onCheck = true }
            verify {
                rule {
                    // Minimum line coverage, in percent (see docs/CONVENTIONS.md).
                    minBound(80)
                }
            }
        }
    }
}
