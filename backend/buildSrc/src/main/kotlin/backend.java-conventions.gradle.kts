import org.springframework.boot.gradle.plugin.SpringBootPlugin

// Shared conventions for every backend module.
plugins {
    java
    id("io.spring.dependency-management")
    id("backend.mutation-test")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

repositories {
    mavenCentral()
}

dependencyManagement {
    imports {
        mavenBom(SpringBootPlugin.BOM_COORDINATES)
    }
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(libs.findVersion("java").get().requiredVersion)
    }
}

// Shared by every module: fixes the seed of property-based tests and configures jqwik.
sourceSets.test {
    java.srcDir(rootProject.file("gradle/property-test/java"))
    resources.srcDir(rootProject.file("gradle/property-test/resources"))
}

configurations {
    compileOnly {
        extendsFrom(annotationProcessor.get())
    }
    testCompileOnly {
        extendsFrom(testAnnotationProcessor.get())
    }
}

dependencies {
    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation(libs.findLibrary("jqwik").get())
    testCompileOnly("org.projectlombok:lombok")
    testAnnotationProcessor("org.projectlombok:lombok")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test>().configureEach {
    // jqwik picks a random seed by default. CI must be repeatable, so exploring other inputs is explicit.
    systemProperty("property.seed", providers.gradleProperty("property.seed").getOrElse("20260101"))
    providers.gradleProperty("property.examples").orNull?.let { systemProperty("jqwik.tries.default", it) }
    System.getProperty("coin.redis.integration")?.let { systemProperty("coin.redis.integration", it) }
}

tasks.test {
    description = "Runs unit tests only. Tests tagged integration run in integrationTest."
    useJUnitPlatform {
        excludeTags("integration")
    }
}

val integrationTest = tasks.register<Test>("integrationTest") {
    group = "verification"
    description = "Runs integration tests tagged with JUnit tag \"integration\"."
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    shouldRunAfter(tasks.test)
    useJUnitPlatform {
        includeTags("integration")
    }
}

// Most modules own only one kind of test, so an empty selection is expected.
tasks.withType<Test>().configureEach {
    failOnNoDiscoveredTests = false
}

tasks.check {
    dependsOn(integrationTest)
}
