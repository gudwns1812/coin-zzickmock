// Runs PIT against selected production classes using selected unit tests of this module.
// Not part of check: it is started on demand through scripts/mutation/run.mjs.
import org.gradle.api.artifacts.component.ProjectComponentIdentifier

plugins {
    java
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

val pitest = configurations.create("pitest") {
    isCanBeConsumed = false
}

dependencies {
    pitest(libs.findLibrary("pitest-command-line").get())
    pitest(libs.findLibrary("pitest-junit5-plugin").get())
}

tasks.register<JavaExec>("mutationTest") {
    group = "verification"
    description = "Runs PIT. Requires -Pmutation.<module>.classes and -Pmutation.<module>.tests (comma separated globs)."

    val targetClasses = providers.gradleProperty("mutation.${project.name}.classes")
    val targetTests = providers.gradleProperty("mutation.${project.name}.tests")
    val threads = providers.gradleProperty("mutation.threads").orElse("4")
    // Property-based tests must see the same inputs for every mutant, otherwise results are not comparable.
    val seed = providers.gradleProperty("property.seed").orElse("20260101")
    val examples = providers.gradleProperty("property.examples").orElse("200")

    val testRuntime = sourceSets.test.get().runtimeClasspath
    // Domain tests in app exercise core classes, so classes of dependency modules are mutable too.
    val moduleArtifacts = configurations.testRuntimeClasspath.get().incoming
        .artifactView { componentFilter { it is ProjectComponentIdentifier } }.files
    val mutableCode = files(sourceSets.main.get().output.classesDirs, moduleArtifacts)
    val sourceDirs = rootProject.subprojects.map { it.file("src/main/java") } + file("src/test/java")
    val reportDir = layout.buildDirectory.dir("reports/pitest")

    classpath = files(pitest, testRuntime)
    mainClass = "org.pitest.mutationtest.commandline.MutationCoverageReport"
    inputs.files(mutableCode)
    outputs.dir(reportDir)
    outputs.upToDateWhen { false }

    argumentProviders.add(CommandLineArgumentProvider {
        listOf(
            "--targetClasses", targetClasses.orNull ?: throw GradleException("-Pmutation.${project.name}.classes is required"),
            "--targetTests", targetTests.orNull ?: throw GradleException("-Pmutation.${project.name}.tests is required"),
            "--mutableCodePaths", mutableCode.joinToString(","),
            "--sourceDirs", sourceDirs.joinToString(","),
            "--reportDir", reportDir.get().asFile.path,
            "--outputFormats", "XML,HTML",
            "--timestampedReports=false",
            // Classes without mutable code are reported by the runner instead of failing the whole run.
            "--failWhenNoMutations=false",
            "--excludedGroups", "integration",
            "--threads", threads.get(),
            "--jvmArgs", listOf(
                "-Dproperty.seed=${seed.get()}",
                "-Djqwik.tries.default=${examples.get()}",
                // Failures recorded for one mutant must not change the inputs another mutant sees.
                "-Djqwik.database=",
                "-Djqwik.failures.after.default=RANDOM_SEED",
                // PIT only needs to know that a test failed, not the smallest failing input.
                "-Djqwik.shrinking.default=OFF",
                "-XX:+EnableDynamicAgentLoading",
            ).joinToString(","),
        )
    })
}
