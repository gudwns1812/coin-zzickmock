// External adapter library module.
plugins {
    id("backend.java-conventions")
    `java-library`
}

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.aws.sdk.bom))
    implementation("software.amazon.awssdk:s3")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
}
