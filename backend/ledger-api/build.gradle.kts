// The core banking API: auth, accounts, the double-entry ledger, the outbox and statements.
plugins {
    alias(libs.plugins.spring.boot)
}

dependencies {
    implementation(platform(libs.spring.boot.bom))
    implementation(project(":events"))

    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.data.jpa)
    implementation(libs.spring.boot.starter.security)
    implementation(libs.spring.boot.starter.oauth2.resource.server)
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.spring.boot.starter.kafka)
    implementation(libs.flyway.postgresql)
    implementation(libs.springdoc.webmvc.ui)
    implementation(libs.pdfbox)
    implementation(libs.commons.csv)
    implementation(libs.stripe.java)
    runtimeOnly(libs.postgresql)

    testImplementation(platform(libs.testcontainers.bom))
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.starter.webmvc.test)
    testImplementation(libs.spring.boot.starter.security.test)
    testImplementation(libs.spring.boot.testcontainers)
    testImplementation(libs.testcontainers.junit)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.redpanda)
    testImplementation(libs.awaitility)
    testImplementation(libs.archunit)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.bootJar {
    archiveFileName = "ledger-api.jar"
}

tasks.jar {
    enabled = false
}

// OpenApiExportIT writes the API description here. Declaring the folder as a test output
// means a test run restored from the build cache brings the file back too, so CI always
// has it for the API types check.
tasks.test {
    outputs.dir(layout.buildDirectory.dir("openapi"))
}
