// Domain model of the hexagonal architecture. Aggregates are JPA entities.
// No other module depends on it yet. architectureLint enforces this.
plugins {
    id("backend.java-conventions")
    `java-library`
}

dependencies {
    api("jakarta.persistence:jakarta.persistence-api")
    api("org.jspecify:jspecify")
    implementation("org.hibernate.orm:hibernate-core")
    implementation("org.springframework:spring-core")

    testImplementation(libs.archunit)
    testRuntimeOnly("com.h2database:h2")
}
