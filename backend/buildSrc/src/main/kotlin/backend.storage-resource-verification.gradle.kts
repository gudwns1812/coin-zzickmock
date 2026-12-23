// Verifies storage-owned runtime resources are packaged into the executable app artifact.
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

tasks.register("verifyExecutableStorageResources") {
    group = "verification"
    description = "Verifies the executable app jar carries storage-owned Flyway migrations and runtime config."
    dependsOn(":app:bootJar")

    val migrations = project(":storage").fileTree("src/main/resources/db/migration") { include("V*.sql") }
    val appJar = project(":app").layout.buildDirectory.file("libs/app.jar")
    inputs.files(migrations)
    inputs.file(appJar)

    doLast {
        val expected = migrations.files.map { "db/migration/${it.name}" }
        if (expected.isEmpty()) {
            throw GradleException("No storage Flyway migrations were found to validate.")
        }
        val packaged = ZipFile(appJar.get().asFile).use { zip ->
            val storageJar = zip.entries().asSequence()
                .firstOrNull { Regex("""BOOT-INF/lib/storage-[^/]+\.jar""").matches(it.name) }
                ?: throw GradleException("Expected app.jar to contain the storage module jar under BOOT-INF/lib.")
            ZipInputStream(zip.getInputStream(storageJar)).use { nested ->
                generateSequence { nested.nextEntry }.map { it.name }.toSet()
            }
        }
        val missing = (expected + "db.yml").filterNot(packaged::contains)
        if (missing.isNotEmpty()) {
            throw GradleException("Storage jar in app.jar is missing: ${missing.joinToString()}")
        }
    }
}
