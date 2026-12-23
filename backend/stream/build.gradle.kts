// Realtime/SSE library module.
plugins {
    id("backend.java-conventions")
    `java-library`
}

dependencies {
    implementation(project(":core"))
    // Public stream APIs expose Spring Web's SseEmitter.
    api("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework:spring-tx")
}
