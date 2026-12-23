// Persistence library module.
plugins {
    id("backend.java-conventions")
    `java-library`
}

dependencies {
    implementation(project(":core"))
    api("org.springframework.boot:spring-boot-starter-data-jpa")
    api(libs.querydsl.jpa)

    implementation("org.springframework.boot:spring-boot-starter-flyway")

    annotationProcessor(variantOf(libs.querydsl.apt) { classifier("jpa") })
    annotationProcessor("jakarta.annotation:jakarta.annotation-api")
    annotationProcessor("jakarta.persistence:jakarta.persistence-api")

    runtimeOnly("org.flywaydb:flyway-mysql")
    runtimeOnly("com.mysql:mysql-connector-j")
}
