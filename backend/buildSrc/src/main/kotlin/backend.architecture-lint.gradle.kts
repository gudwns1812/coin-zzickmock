// Project-specific backend architecture lint task. Emits JSONL to stdout and the report file.
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.io.Writer
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit

private val rootPackage = "coin.coinzzickmock"
private val allowedTopLevel = setOf("common", "providers", "feature")
private val forbiddenTopLevel = setOf("bootstrap", "support", "core", "extern", "storage")
private val layers = setOf("web", "job", "application", "domain", "infrastructure")
private val backendModules = setOf("app", "push-app", "core", "stream", "storage", "external")
private val leafAdapterModules = setOf("stream", "storage", "external")
// These modules follow docs/architecture/hexagonal.md and are checked by their own ArchUnit tests.
private val hexagonalModules = setOf("domain")
private val executableModules = setOf("app", "push-app")
private val pushAppAllowedDependencies = setOf("core", "stream")
private val mappingAnnotations =
    listOf("@RequestMapping", "@GetMapping", "@PostMapping", "@PutMapping", "@DeleteMapping", "@PatchMapping")
private val requiredAllowlistFields = listOf("filePath", "reason", "ownerPhase", "targetRemovalPhase")

private val packagePattern = Regex("""(?m)^\s*package\s+([A-Za-z0-9_.]+)\s*;""")
private val importPattern = Regex("""^\s*import\s+([A-Za-z0-9_.]+)\s*;""")
private val interfacePattern = Regex("""(?m)^\s*(public\s+)?interface\s+\w+""")

private data class SourceClass(val module: String, val path: String, val simpleName: String)

private class LintReport(private val writer: Writer, private val root: File) {
    var violations = 0
        private set
    var advisories = 0
        private set

    fun emit(level: String, event: String, payload: Map<String, Any?>) {
        val line = JsonOutput.toJson(
            linkedMapOf<String, Any?>(
                "ts" to OffsetDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString(),
                "level" to level,
                "tool" to "backend-architecture-lint",
                "event" to event,
            ) + payload,
        )
        writer.write(line + System.lineSeparator())
        println(line)
    }

    fun violation(file: File, line: Int, rule: String, message: String, fix: String, vararg extras: Pair<String, Any?>) {
        violations++
        emit("ERROR", "architecture_violation", finding(file, line, rule, "ERROR", message, fix) + extras)
    }

    fun advisory(file: File, line: Int, rule: String, message: String, fix: String, vararg extras: Pair<String, Any?>) {
        advisories++
        emit("WARN", "architecture_advisory", finding(file, line, rule, "WARN", message, fix) + extras)
    }

    private fun finding(file: File, line: Int, rule: String, severity: String, message: String, fix: String) =
        linkedMapOf<String, Any?>(
            "rule" to rule,
            "category" to "architecture",
            "severity" to severity,
            "file" to file.relativeTo(root).invariantSeparatorsPath,
            "line" to line,
            "message" to message,
            "suggestedFix" to fix,
        )
}

private fun isComment(trimmed: String) =
    trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")

private fun wordPattern(name: String) = Regex("\\b" + Regex.escape(name) + "\\b")

/** 1-based line of the first match, or [fallback] when nothing matches. */
private fun List<String>.lineOf(fallback: Int = 1, predicate: (String) -> Boolean): Int =
    indexOfFirst(predicate).let { if (it >= 0) it + 1 else fallback }

tasks.register("architectureLint") {
    group = "verification"
    description = "Validates project-specific backend architecture rules and emits JSONL logs."

    val report = layout.buildDirectory.file("reports/architecture-lint/violations.jsonl")
    val allowlistFile = file("architecture-lint-allowlist.json")
    val sources = files(subprojects.filter { it.name !in hexagonalModules }.map { module ->
        module.fileTree("src/main/java") { include("**/*.java") }
    })
    inputs.files(sources)
    inputs.files(subprojects.map { it.buildFile })
    inputs.files(allowlistFile)
    outputs.file(report)

    doLast {
        fun relative(file: File) = file.relativeTo(rootDir).invariantSeparatorsPath

        @Suppress("UNCHECKED_CAST")
        val allowlist = (if (allowlistFile.exists()) JsonSlurper().parse(allowlistFile) else emptyMap<String, Any>())
            as Map<String, List<Map<String, Any?>>>
        fun allowlistSection(name: String) = allowlist[name].orEmpty()
        fun importKeys(name: String) = allowlistSection(name).map { "${it["filePath"]}|${it["importedType"]}" }.toSet()
        val residueAllowlist = allowlistSection("appApplicationDomainResidue").map { it["filePath"].toString() }.toSet()
        val leafImportAllowlist = importKeys("appLeafConcreteImports")
        val webJobImportAllowlist = importKeys("appWebJobNonCoreImports")

        val sourceFiles = sources.files.sortedBy { it.path }
        val classOwners = sourceFiles.mapNotNull { file ->
            packagePattern.find(file.readText())?.let { match ->
                val name = file.nameWithoutExtension
                "${match.groupValues[1]}.$name" to SourceClass(relative(file).substringBefore('/'), relative(file), name)
            }
        }.toMap()
        val leafClasses = classOwners.filterValues { it.module in leafAdapterModules }
        val applicationServices = sourceFiles
            .filter { "/application/service/" in relative(it) && it.name.endsWith("Service.java") }
            .map { it.nameWithoutExtension }

        val reportFile = report.get().asFile
        reportFile.parentFile.mkdirs()
        val violationCount = reportFile.bufferedWriter().use { writer ->
            val lint = LintReport(writer, rootDir)
            lint.emit(
                "INFO", "architecture_lint_started",
                mapOf("sourceSet" to "*/src/main/java", "reportPath" to relative(reportFile), "targetLayers" to layers),
            )

            // --- Allowlist entries must stay complete and point at code that still exists.
            listOf("appApplicationDomainResidue", "appLeafConcreteImports", "appWebJobNonCoreImports").forEach { section ->
                allowlistSection(section).forEach { entry ->
                    val rule = "ARCHITECTURE_ALLOWLIST_ENTRY_VALID"
                    val path = entry["filePath"]?.toString()
                    val importedType = entry["importedType"]?.toString()
                    val declaredModule = entry["sourceModule"]?.toString()
                    fun line(needle: String) = allowlistFile.readLines().lineOf { needle in it }

                    val missing = requiredAllowlistFields.filter { entry[it]?.toString().isNullOrEmpty() }
                    if (missing.isNotEmpty()) {
                        lint.violation(
                            allowlistFile, line(path ?: section), rule,
                            "$section allowlist entry에 필수 metadata가 없습니다: ${missing.joinToString()}.",
                            "각 entry에 filePath, reason, ownerPhase, targetRemovalPhase를 모두 채우세요.",
                            "sectionName" to section, "missingFields" to missing,
                        )
                    }
                    if (path != null && !file(path).exists()) {
                        lint.violation(
                            allowlistFile, line(path), rule,
                            "$section allowlist entry가 존재하지 않는 파일을 가리킵니다: $path.",
                            "이동/삭제된 파일의 allowlist entry를 제거하거나 현재 파일 경로로 갱신하세요.",
                            "sectionName" to section, "filePath" to path,
                        )
                    }
                    if (importedType != null) {
                        val owner = classOwners[importedType]
                        if (owner == null) {
                            lint.violation(
                                allowlistFile, line(importedType), rule,
                                "$section allowlist entry의 importedType을 현재 backend source에서 찾을 수 없습니다: $importedType.",
                                "사라지거나 이름이 바뀐 importedType allowlist entry를 제거하거나 갱신하세요.",
                                "sectionName" to section, "importedType" to importedType,
                            )
                        } else if (declaredModule != null && declaredModule != owner.module) {
                            lint.violation(
                                allowlistFile, line(importedType), rule,
                                "$section allowlist entry의 sourceModule이 실제 module과 다릅니다. 기록값: $declaredModule, 실제값: ${owner.module}.",
                                "module 이동 후에는 sourceModule을 갱신하거나 더 이상 필요 없는 allowlist entry를 제거하세요.",
                                "sectionName" to section, "importedType" to importedType,
                                "sourceModule" to declaredModule, "actualModule" to owner.module,
                            )
                        }
                    }
                }
            }

            // --- Gradle module boundaries.
            subprojects.filter { it.name in backendModules }.forEach { module ->
                val name = module.name
                val hasBootPlugin = module.plugins.hasPlugin("org.springframework.boot")
                val runtimeRule = "MODULE_EXECUTABLE_RUNTIME_ALLOWED_SET"
                if (name in executableModules) {
                    if (!hasBootPlugin) {
                        lint.violation(
                            module.buildFile, 1, runtimeRule,
                            "app와 push-app만 Spring Boot executable 진입점이며 둘 다 Spring Boot plugin이 필요합니다.",
                            "backend/$name/build.gradle.kts에 org.springframework.boot plugin을 유지하세요.",
                            "moduleName" to name,
                        )
                    }
                } else {
                    if (hasBootPlugin || module.tasks.findByName("bootJar")?.enabled == true) {
                        lint.violation(
                            module.buildFile, 1, runtimeRule,
                            "$name module은 executable Spring Boot app이 아니라 library module이어야 합니다.",
                            "core/stream/storage/external에는 org.springframework.boot plugin 또는 enabled bootJar task를 두지 마세요.",
                            "moduleName" to name,
                        )
                    }
                    if (module.tasks.findByName("jar")?.enabled == false) {
                        lint.violation(
                            module.buildFile, 1, runtimeRule,
                            "$name library module의 plain jar task가 비활성화되어 있습니다.",
                            "library module은 app bootJar에 포함될 수 있도록 jar task를 활성화하세요.",
                            "moduleName" to name,
                        )
                    }
                }

                module.configurations.forEach { configuration ->
                    configuration.dependencies.withType<ProjectDependency>()
                        .map { it.path.removePrefix(":") }
                        .filter { it in hexagonalModules }
                        .forEach { dependency ->
                            lint.violation(
                                module.buildFile,
                                module.buildFile.readLines().lineOf { "project(\":$dependency\")" in it },
                                "MODULE_HEXAGONAL_NOT_WIRED_YET",
                                "$dependency module은 아직 다른 module에 연결하지 않습니다. app이 새 엔티티를 스캔해 테이블 없이 기동합니다.",
                                "의존을 제거하세요. 테이블과 서비스가 준비되어 연결할 때는 hexagonal.md와 이 규칙을 함께 고칩니다.",
                                "moduleName" to name, "dependencyModuleName" to dependency,
                                "configurationName" to configuration.name,
                            )
                        }
                    configuration.dependencies.withType<ProjectDependency>()
                        .map { it.path.removePrefix(":") }
                        .filter { it in backendModules && it != name }
                        .forEach { dependency ->
                            fun report(rule: String, message: String, fix: String) = lint.violation(
                                module.buildFile,
                                module.buildFile.readLines().lineOf { "project(\":$dependency\")" in it },
                                rule, message, fix,
                                "moduleName" to name, "dependencyModuleName" to dependency,
                                "configurationName" to configuration.name,
                            )
                            when {
                                name == "core" -> report(
                                    "MODULE_CORE_NO_PROJECT_DEPENDENCY",
                                    "core business module은 다른 backend project module에 의존하면 안 됩니다.",
                                    "core에는 domain/application/common/provider contracts만 두고 adapter 구현 의존은 app assembly나 leaf module로 옮기세요.",
                                )
                                name in leafAdapterModules && dependency != "core" -> report(
                                    "MODULE_LEAF_DEPENDS_ONLY_ON_CORE",
                                    "$name leaf adapter module은 backend project module 중 core에만 의존할 수 있습니다.",
                                    "stream/storage/external은 서로와 app에 project dependency를 두지 말고 필요한 계약은 core로 이동하세요.",
                                )
                                name == "push-app" && dependency !in pushAppAllowedDependencies -> report(
                                    "MODULE_PUSH_APP_DEPENDENCY_BOUNDARY",
                                    "push-app은 browser push delivery executable이므로 backend project module 중 core와 stream에만 의존할 수 있습니다.",
                                    "push-app에서 storage/external/app 의존을 제거하고 필요한 값/계약은 core 또는 stream transport contract로 이동하세요.",
                                )
                            }
                        }
                }
            }

            // --- Source rules.
            sourceFiles.forEach source@{ file ->
                val path = relative(file)
                val text = file.readText()
                val lines = text.lines()
                val packageName = packagePattern.find(text)?.groupValues?.get(1)
                if (packageName == null) {
                    lint.violation(
                        file, 1, "PACKAGE_DECLARATION_REQUIRED",
                        "모든 백엔드 Java 파일은 package 선언을 가져야 합니다.",
                        "파일 상단에 `package $rootPackage.<...>;` 형태의 선언을 추가하세요.",
                    )
                    return@source
                }
                val packageLine = lines.lineOf { "package $packageName;" in it }
                fun violation(line: Int, rule: String, message: String, fix: String, vararg extras: Pair<String, Any?>) =
                    lint.violation(file, line, rule, message, fix, "packageName" to packageName, *extras)

                fun eachLine(rule: String, message: String, fix: String, matches: (String) -> Boolean) =
                    lines.forEachIndexed { index, line ->
                        if (matches(line.trim())) violation(index + 1, rule, message, fix, "code" to line.trim())
                    }

                val inRootPackage = packageName == rootPackage || packageName.startsWith("$rootPackage.")
                if (!inRootPackage) {
                    violation(
                        packageLine, "PACKAGE_ROOT_MATCH",
                        "패키지 루트는 `$rootPackage`여야 합니다. 현재 값: `$packageName`.",
                        "패키지를 `$rootPackage` 아래로 옮기세요.",
                    )
                }
                val expectedPath =
                    "${path.substringBefore('/')}/src/main/java/${packageName.replace('.', '/')}/${file.name}"
                if (path != expectedPath) {
                    violation(
                        packageLine, "PACKAGE_PATH_MATCH",
                        "패키지 선언과 파일 경로가 일치하지 않습니다. 기대 경로: `$expectedPath`.",
                        "package 선언에 맞게 파일을 옮기거나 package 선언을 수정하세요.",
                        "expectedPath" to expectedPath,
                    )
                }
                if (!inRootPackage) return@source

                val segments = packageName.removePrefix(rootPackage).split('.').filter { it.isNotEmpty() }
                if (segments.isEmpty()) {
                    if (!file.name.endsWith("Application.java")) {
                        violation(
                            packageLine, "TOP_LEVEL_PACKAGE_ALLOWED",
                            "루트 패키지 바로 아래에는 Spring Boot `*Application` 진입점만 둘 수 있습니다.",
                            "나머지 클래스는 `common`, `providers`, `feature` 중 하나의 하위 패키지로 옮기세요.",
                        )
                    }
                    return@source
                }

                val topLevel = segments[0]
                val isFeature = topLevel == "feature"
                if (topLevel !in allowedTopLevel) {
                    violation(
                        packageLine, "TOP_LEVEL_PACKAGE_ALLOWED",
                        "최상위 패키지 `$topLevel`는 허용되지 않습니다.",
                        "최상위 패키지는 `${allowedTopLevel.joinToString()}` 중 하나를 사용하세요.",
                        "topLevel" to topLevel,
                    )
                }
                if (topLevel in forbiddenTopLevel) {
                    violation(
                        packageLine, "FORBIDDEN_LEGACY_TOP_LEVEL",
                        "레거시 최상위 패키지 `$topLevel`는 금지됩니다.",
                        "루트 `*Application`과 `feature`, `providers`, `common` 구조로 재배치하세요.",
                        "topLevel" to topLevel,
                    )
                }

                val isApp = path.startsWith("app/src/main/java/")
                if (isApp && (topLevel == "providers" && file.name.startsWith("Bitget") ||
                        "/providers/connector/" in path || file.name == "DefaultConnectorProvider.java")
                ) {
                    violation(
                        packageLine, "EXTERNAL_ADAPTER_MODULE_BOUNDARY",
                        "Bitget/external provider adapter code must live in the backend external module.",
                        "Move Bitget providers, connector contracts, and external provider wiring to `backend/external/src/main/java` while preserving package roots.",
                    )
                }

                // feature.<name>.<layer> or feature.<name>.<capability>.<layer>
                val layerIndex = if (isFeature) listOf(2, 3).firstOrNull { segments.getOrNull(it) in layers } else null
                if (isFeature && layerIndex == null) {
                    violation(
                        packageLine, "FEATURE_LAYER_REQUIRED",
                        "feature 패키지 아래 파일은 `feature.<name>.<layer>` 또는 `feature.<name>.<capability>.<layer>` 형태를 따라야 합니다. 레이어는 `${layers.joinToString()}` 중 하나입니다.",
                        "예: `feature.market.application`, `feature.market.history.application`, `feature.member.domain`.",
                        "layer" to segments.getOrNull(2),
                    )
                }
                val layer = layerIndex?.let(segments::get) ?: segments.firstOrNull { it in layers }
                val isAssembly = listOf("configuration", "assembly", "config").any { "/$it/" in path }
                val imports = lines.mapNotNull { importPattern.find(it)?.groupValues?.get(1) }

                if (layerIndex != null && layer == "application" &&
                    segments.getOrNull(layerIndex + 1) in setOf("command", "result", "realtime")
                ) {
                    violation(
                        packageLine, "APPLICATION_CONTEXT_PACKAGE_RESIDUE_FORBIDDEN",
                        "feature application 하위에 command/result/realtime residue package가 다시 추가되었습니다.",
                        "application DTO는 `application.dto`, public use case는 `application.service`, query facade는 `application.query`, 실행 협력 객체는 `application.implement` 또는 책임별 purpose package로 이동하세요.",
                        "residuePackage" to segments[layerIndex + 1],
                    )
                }

                if (isApp && isFeature && layer in setOf("application", "domain") && path !in residueAllowlist) {
                    violation(
                        packageLine, "APP_FEATURE_APPLICATION_DOMAIN_RESIDUE_ALLOWLIST",
                        "app module에 새 feature application/domain 구현 residue가 추가되었습니다.",
                        "business core 구현은 backend/core로 이동하거나 architecture-lint-allowlist.json에 구조화 metadata와 제거 phase를 기록하세요.",
                    )
                }

                if (isApp) {
                    val isWebOrJob = layer == "web" || layer == "job"
                    fun leafImport(line: Int, type: String, owner: SourceClass, kind: String) = violation(
                        line, "APP_LEAF_IMPORTS_CONFIGURATION_ONLY",
                        "app에서 leaf adapter concrete type 참조는 configuration/assembly/config package에서만 허용됩니다.",
                        "leaf adapter wiring은 app configuration/assembly로 옮기고 web/job/application은 core contract에 의존하세요.",
                        "importedType" to type, "sourceModule" to owner.module, "referenceKind" to kind,
                    )

                    fun webJobImport(line: Int, type: String, owner: SourceClass, kind: String) = violation(
                        line, "APP_WEB_JOB_CORE_ONLY",
                        "app web/job code는 backend project module 중 core contract/use-case만 직접 참조해야 합니다.",
                        "delivery trigger는 core application DTO/query/result/use-case만 호출하고 leaf adapter 구현은 assembly에서 주입하세요.",
                        "importedType" to type, "sourceModule" to owner.module, "referenceKind" to kind,
                    )

                    imports.forEach { type ->
                        val owner = classOwners[type] ?: return@forEach
                        val line = lines.lineOf { type in it }
                        if (owner.module in leafAdapterModules && !isAssembly && "$path|$type" !in leafImportAllowlist) {
                            leafImport(line, type, owner, "import")
                        }
                        if (isWebOrJob && owner.module != "core" && owner.module != "app" &&
                            "$path|$type" !in webJobImportAllowlist
                        ) {
                            webJobImport(line, type, owner, "import")
                        }
                    }

                    // Modules share Java packages, so a leaf class can be used without an import.
                    if (isFeature && !isAssembly) {
                        leafClasses
                            .filter { (type, owner) ->
                                type.startsWith("$packageName.") && owner.simpleName != file.nameWithoutExtension &&
                                    type !in imports
                            }
                            .forEach { (type, owner) ->
                                val pattern = wordPattern(owner.simpleName)
                                val line = lines.lineOf(fallback = 0) {
                                    val trimmed = it.trim()
                                    !trimmed.startsWith("package ") && !trimmed.startsWith("import ") &&
                                        !isComment(trimmed) && pattern.containsMatchIn(it)
                                }
                                if (line == 0) return@forEach
                                val kind = "same_package_simple_name"
                                if (isWebOrJob) webJobImport(line, type, owner, kind) else leafImport(line, type, owner, kind)
                            }
                    }
                }

                if (interfacePattern.containsMatchIn(text)) {
                    eachLine(
                        "INTERFACE_DEFAULT_METHOD_FORBIDDEN",
                        "운영 인터페이스에는 default 메서드를 두지 않습니다.",
                        "메서드를 추상 계약으로 선언하고 운영 구현체가 명시적으로 구현하세요. 테스트 편의 기본 구현은 src/test/java의 테스트 전용 abstract/stub class로 옮기세요.",
                    ) { it.startsWith("default ") && !it.startsWith("default ->") }
                }

                if ("@Entity" in text && file.name.endsWith("JpaEntity.java")) {
                    violation(
                        1, "ENTITY_NAME_NO_TECH_SUFFIX",
                        "JPA 엔티티 이름에 `Jpa` 같은 기술 접미사를 넣지 않습니다.",
                        "엔티티 클래스명은 `*Entity`로 두고, 기술 세부사항은 패키지 경로와 프레임워크 타입으로만 드러내세요.",
                    )
                }
                if (".infrastructure.persistence" in packageName && ("Jpa" in file.name || "SpringData" in file.name)) {
                    violation(
                        1, "PERSISTENCE_NAME_NO_TECH_TERM",
                        "persistence 클래스 이름에 `Jpa`, `SpringData` 같은 기술명을 넣지 않습니다.",
                        "패키지 경로와 `JpaRepository` 같은 타입으로 기술 세부사항을 드러내고, 클래스명은 역할 중심으로 바꾸세요.",
                    )
                }

                val importsProviderInfrastructure = { line: String ->
                    line.startsWith("import $rootPackage.providers.infrastructure.")
                }
                val importsFeatureInfrastructure = { line: String ->
                    line.startsWith("import $rootPackage.feature.") && ".infrastructure." in line
                }

                if (layer == "domain") {
                    val stereotypes =
                        listOf("@Entity", "@Transactional", "@Service", "@Component", "@Repository", "@RestController")
                    eachLine(
                        "DOMAIN_FRAMEWORK_FREE",
                        "domain 레이어는 Spring 또는 JPA import/annotation에 의존하면 안 됩니다.",
                        "해당 의존성은 `application` 또는 `infrastructure`로 이동하세요.",
                    ) { line ->
                        line.startsWith("import org.springframework.") || line.startsWith("import jakarta.persistence.") ||
                            stereotypes.any { it in line }
                    }
                }

                if (layer == "application") {
                    eachLine(
                        "APPLICATION_NO_SECURITY_CONTEXT",
                        "application 레이어는 Spring Security context를 직접 읽으면 안 됩니다.",
                        "`Providers.auth()` 같은 추상화로 현재 actor를 주입하세요.",
                    ) {
                        it.startsWith("import org.springframework.security.core.context.SecurityContextHolder") ||
                            it.startsWith("import org.springframework.security.core.Authentication")
                    }
                    eachLine(
                        "APPLICATION_NO_WEB_ANNOTATION",
                        "application 레이어는 웹 annotation을 가지면 안 됩니다.",
                        "HTTP 진입점은 `web` 레이어로 이동하세요.",
                    ) { line -> (mappingAnnotations + "@RestController").any { it in line } }

                    if (file.nameWithoutExtension in applicationServices && "/application/service/" in path) {
                        applicationServices.filter { it != file.nameWithoutExtension }.forEach { other ->
                            val pattern = wordPattern(other)
                            val line = lines.lineOf(fallback = 0) {
                                !isComment(it.trim()) && pattern.containsMatchIn(it)
                            }
                            if (line > 0) {
                                violation(
                                    line, "APPLICATION_SERVICE_NO_SERVICE_DEPENDENCY",
                                    "application/service 유스케이스는 다른 service `$other`를 직접 참조하면 안 됩니다.",
                                    "공유 로직은 `application`의 목적별 비-Service 협력 객체나 `domain` 정책/서비스로 옮기고, 유스케이스 service는 자기 흐름만 조합하세요.",
                                    "dependency" to other,
                                )
                            }
                        }
                    }
                }

                if (layer == "web") {
                    eachLine(
                        "WEB_NO_INFRASTRUCTURE_IMPORTS",
                        "web 레이어는 persistence/provider infrastructure/feature infrastructure 구현에 직접 의존하면 안 됩니다.",
                        "영속성/보안 구현 의존은 `application` 또는 `providers` 계약 뒤로 숨기세요.",
                    ) {
                        it.startsWith("import org.springframework.data.") || it.startsWith("import jakarta.persistence.") ||
                            importsProviderInfrastructure(it) || importsFeatureInfrastructure(it)
                    }
                }

                if (topLevel == "providers") {
                    eachLine(
                        "PROVIDERS_NO_FEATURE_INFRASTRUCTURE_IMPORTS",
                        "providers package는 feature infrastructure 구현을 직접 import하면 안 됩니다.",
                        "provider 구현은 provider-owned infrastructure에 두고 feature와는 contract/domain/application 경계로만 연결하세요.",
                        importsFeatureInfrastructure,
                    )
                }

                if (!isFeature) return@source
                val featureName = segments.getOrNull(1)
                fun firstLineWith(patterns: List<String>) =
                    lines.lineOf(packageLine) { line -> patterns.any { it in line } }

                val httpMarkers =
                    listOf("@RestController", "SseEmitter", "HandlerInterceptor", "WebMvcConfigurer") + mappingAnnotations
                val triggerMarkers = listOf("@Scheduled", "ApplicationReadyEvent")
                val usesHttpDelivery = httpMarkers.any { it in text }
                val usesBackgroundTrigger = triggerMarkers.any { it in text }

                if (usesHttpDelivery && layer != "web") {
                    lint.advisory(
                        file, firstLineWith(httpMarkers), "WEB_OWNS_HTTP_DELIVERY_ADVISORY",
                        "HTTP/SSE delivery class는 최종적으로 `web` layer가 소유해야 합니다.",
                        "controller/DTO/interceptor/WebMvcConfigurer/SSE broker를 `feature.<name>.web`으로 이동하세요.",
                        "packageName" to packageName, "currentLayer" to layer, "targetLayer" to "web",
                    )
                }
                if (usesBackgroundTrigger && layer != "job") {
                    violation(
                        firstLineWith(triggerMarkers), "JOB_OWNS_BACKGROUND_TRIGGERS",
                        "feature scheduler/startup/background trigger는 `job` layer가 소유해야 합니다.",
                        "feature use case를 실행하는 scheduler/startup/backfill/retry trigger는 `feature.<name>.job`으로 이동하세요.",
                        "currentLayer" to layer, "targetLayer" to "job",
                    )
                }

                if (layer == "job") {
                    eachLine(
                        "JOB_TRIGGER_ONLY",
                        "job layer는 persistence, web, provider infrastructure, feature infrastructure 구현을 직접 import하면 안 됩니다.",
                        "job class는 얇은 trigger로 유지하고 application service/coordinator 또는 provider 계약만 호출하세요.",
                    ) {
                        it.startsWith("import org.springframework.data.") || it.startsWith("import jakarta.persistence.") ||
                            it.startsWith("import org.springframework.web.") || "SseEmitter" in it ||
                            importsProviderInfrastructure(it) || importsFeatureInfrastructure(it)
                    }
                }

                if (layer == "infrastructure") {
                    eachLine(
                        "CROSS_FEATURE_INFRASTRUCTURE_IMPORTS",
                        "feature infrastructure는 다른 feature infrastructure 구현을 직접 import하면 안 됩니다.",
                        "cross-feature read가 필요하면 application/domain contract 또는 feature-owned dedicated projection query로 격리하세요.",
                    ) {
                        importsFeatureInfrastructure(it) && !it.startsWith("import $rootPackage.feature.$featureName.")
                    }
                    val hasInboundDelivery = usesHttpDelivery || "org.springframework.web." in text
                    val hasJobRuntime = usesBackgroundTrigger || "TaskScheduler" in text
                    if (hasInboundDelivery || hasJobRuntime) {
                        violation(
                            firstLineWith(httpMarkers + triggerMarkers + "TaskScheduler" + "@Bean"),
                            "INFRASTRUCTURE_NO_INBOUND_DELIVERY",
                            "feature infrastructure는 inbound web delivery나 feature job runtime을 소유하면 안 됩니다.",
                            "MVC/SSE delivery config는 `web` 또는 shared web config로, scheduler/startup trigger wiring은 `job`으로 이동하세요.",
                            "webConfigCandidate" to hasInboundDelivery, "jobConfigCandidate" to hasJobRuntime,
                        )
                    }
                }

                if (featureName == "member" || featureName == "leaderboard") {
                    eachLine(
                        "ACTIVE_MEMBER_LOOKUP_GUARD",
                        "auth/member/profile 실행 경로는 active 여부가 드러나지 않는 member credential 조회를 쓰면 안 됩니다.",
                        "`findActiveByAccount`, `findActiveByMemberId`, 또는 의도가 드러나는 `IncludingWithdrawn`/`ForAudit` 조회로 바꾸세요.",
                    ) {
                        "memberCredentialRepository.findByAccount(" in it ||
                            "memberCredentialRepository.findByMemberId(" in it
                    }
                }
            }

            lint.emit(
                "INFO", "architecture_lint_summary",
                mapOf(
                    "status" to if (lint.violations == 0) "passed" else "failed",
                    "violations" to lint.violations,
                    "advisories" to lint.advisories,
                    "reportPath" to relative(reportFile),
                ),
            )
            lint.violations
        }

        if (violationCount > 0) {
            throw GradleException("Architecture lint failed with $violationCount violation(s). See ${relative(reportFile)}")
        }
    }
}
