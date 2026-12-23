// Verifies that app and push-app are the only executable Spring Boot runtimes.
import org.springframework.boot.gradle.tasks.bundling.BootJar

tasks.register("verifyExecutableRuntimes") {
    group = "verification"
    description = "Verifies app and push-app are the only executable Spring Boot runtimes."

    val sources = files(subprojects.map { module ->
        module.fileTree("src/main/java") { include("**/*.java") }
    })
    inputs.files(sources)

    doLast {
        val expected = listOf(":app", ":push-app")
        fun requireExactly(what: String, found: List<String>) {
            if (found.sorted() != expected) {
                throw GradleException("$what must be exactly $expected. Found: ${found.sorted()}")
            }
        }
        requireExactly(
            "Spring Boot plugin modules",
            subprojects.filter { it.plugins.hasPlugin("org.springframework.boot") }.map { it.path },
        )
        requireExactly(
            "Modules with an enabled bootJar",
            subprojects.filter { module -> module.tasks.withType<BootJar>().any { it.name == "bootJar" && it.enabled } }
                .map { it.path },
        )

        fun modulesContaining(vararg markers: String) = sources.files
            .filter { file -> file.readText().let { text -> markers.any(text::contains) } }
            .map { ":" + it.relativeTo(rootDir).invariantSeparatorsPath.substringBefore('/') }
        requireExactly(
            "Spring Boot application entrypoints",
            modulesContaining("@SpringBootApplication", "@SpringBootConfiguration"),
        )
        requireExactly("SpringApplication.run entrypoints", modulesContaining("SpringApplication.run("))
    }
}
