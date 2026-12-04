plugins {
    kotlin("jvm") version "2.1.10"
    kotlin("plugin.serialization") version "2.1.10"
    application
}

group = "org.example"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
}
val ktorVersion = "3.1.1"
dependencies {
    // Ktor server
    implementation("io.ktor:ktor-server-core:$ktorVersion")
    implementation("io.ktor:ktor-server-netty:$ktorVersion")

    // JSON serialization
    implementation("io.ktor:ktor-server-content-negotiation:$ktorVersion")
    implementation("io.ktor:ktor-serialization-kotlinx-json:$ktorVersion")

    // Ktor plugins
    implementation("io.ktor:ktor-server-status-pages:$ktorVersion")
    implementation("io.ktor:ktor-server-call-logging:$ktorVersion")

    // Logging implementation
    implementation("ch.qos.logback:logback-classic:1.5.18")

    // Testing
    testImplementation("io.ktor:ktor-server-test-host:$ktorVersion")
    testImplementation(kotlin("test"))
    testImplementation("io.mockk:mockk:1.13.16")
    // PostgreSQL driver
    implementation("org.postgresql:postgresql:42.7.5")

// Exposed SQL
    implementation("org.jetbrains.exposed:exposed-core:0.58.0")
    implementation("org.jetbrains.exposed:exposed-jdbc:0.58.0")
    implementation("org.jetbrains.exposed:exposed-java-time:0.58.0")
//KAFKA
    // Kafka
    implementation("org.apache.kafka:kafka-clients:3.9.1")
// HikariCP
    implementation("com.zaxxer:HikariCP:6.2.1")
// REDIS
    implementation("io.lettuce:lettuce-core:6.5.5.RELEASE")
// Flyway
    implementation("org.flywaydb:flyway-core:11.3.4")
    implementation("org.flywaydb:flyway-database-postgresql:11.3.4")
}

tasks.test {
    useJUnitPlatform()
    systemProperty("user.timezone", "Asia/Kolkata")
}
kotlin {
    jvmToolchain(17)
}
application {
    mainClass.set("org.example.ApplicationKt")
    applicationDefaultJvmArgs = listOf("-Duser.timezone=Asia/Kolkata")
}