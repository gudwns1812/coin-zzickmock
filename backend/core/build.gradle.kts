// Business core library module. Owns common contracts, provider contracts, and feature domain/application code.
plugins {
    id("backend.java-conventions")
    `java-library`
}

dependencies {
    api("org.slf4j:slf4j-api")
    implementation("org.springframework:spring-context")
    implementation("org.springframework:spring-tx")
    implementation(libs.spring.retry)
}
