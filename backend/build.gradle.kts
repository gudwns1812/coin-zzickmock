plugins {
    base
    id("backend.architecture-lint")
    id("backend.runtime-verification")
    id("backend.storage-resource-verification")
}

allprojects {
    group = "coin"
    version = "0.0.1-SNAPSHOT"
}

val unitTest = tasks.register("unitTest") {
    group = "verification"
    description = "Runs backend unit tests across all subprojects."
    dependsOn(subprojects.map { "${it.path}:test" })
}

val integrationTest = tasks.register("integrationTest") {
    group = "verification"
    description = "Runs backend integration tests across all subprojects."
    dependsOn(subprojects.map { "${it.path}:integrationTest" })
}

tasks.check {
    description = "Runs backend subproject checks and project architecture/runtime lint."
    dependsOn("verifyExecutableRuntimes", "architectureLint", "verifyExecutableStorageResources")
    dependsOn(":push-app:bootJar", unitTest, integrationTest)
    dependsOn(subprojects.map { "${it.path}:check" })
}
