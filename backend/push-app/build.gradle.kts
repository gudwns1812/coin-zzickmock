// Browser-facing push delivery executable.
plugins {
    id("backend.java-conventions")
    id("org.springframework.boot")
}

dependencies {
    implementation(project(":core"))
    implementation(project(":stream"))

    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    implementation("org.springframework:spring-tx")

    runtimeOnly("io.micrometer:micrometer-registry-prometheus")
}

tasks.bootJar {
    archiveFileName = "push-app.jar"
}
