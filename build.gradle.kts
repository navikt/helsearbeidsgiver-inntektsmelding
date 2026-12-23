plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
    id("io.kotest")
    id("org.jmailen.kotlinter")
    id("java")
    id("jacoco")
    id("jacoco-report-aggregation")
    id("jvm-test-suite")
}

kotlin {
    jvmToolchain(25)
}

allprojects {
    repositories {
        val githubPassword = project.property("githubPassword") as String
        mavenCentral()
        maven {
            setUrl("https://maven.pkg.github.com/navikt/*")
            credentials {
                username = "x-access-token"
                password = githubPassword
            }
        }
    }
}

subprojects {
    group = "no.nav.helsearbeidsgiver.inntektsmelding"

    applyPlugins(
        "org.jetbrains.kotlin.jvm",
        "org.jetbrains.kotlin.plugin.serialization",
        "org.jmailen.kotlinter",
        "java",
        "jacoco",
    )

    tasks {
        register<DependencyReportTask>("allDependencies") {
            description = "Printer alle avhengigheter."
        }

        withType<Test> {
            useJUnitPlatform()
            testLogging {
                events("skipped", "failed")
            }
        }

        if (project.erAppModul()) {
            named<Jar>("jar") {
                archiveBaseName.set("app")

                val mainClass = project.mainClass()
                val dependencies = configurations.runtimeClasspath.get()

                doLast {
                    validateMainClassFound(mainClass)
                }

                manifest {
                    attributes["Main-Class"] = mainClass
                    attributes["Class-Path"] = dependencies.joinToString(separator = " ") { it.name }
                }

                doLast {
                    dependencies.forEach {
                        val file =
                            layout.buildDirectory
                                .file("libs/${it.name}")
                                .get()
                                .asFile
                        if (!file.exists()) {
                            it.copyTo(file)
                        }
                    }
                }
            }
        }

        jacocoTestReport {
            dependsOn(test)
            reports {
                xml.required.set(true)
                html.required.set(true)
                csv.required.set(true)
                html.outputLocation.set(layout.buildDirectory.dir("jacocoHtml"))
            }
        }
    }

    val hagDomeneInntektsmeldingVersion = project.property("hagDomeneInntektsmeldingVersion") as String
    val junitJupiterVersion = project.property("junitJupiterVersion") as String
    val kotestVersion = project.property("kotestVersion") as String
    val kotlinxCoroutinesVersion = project.property("kotlinxCoroutinesVersion") as String
    val kotlinxSerializationVersion = project.property("kotlinxSerializationVersion") as String
    val mockkVersion = project.property("mockkVersion") as String
    val utilsVersion = project.property("utilsVersion") as String

    dependencies {
        // Sjekk om disse er nødvendige ved oppgradering av pakker
        constraints {
            implementation("io.ktor:ktor-client-core-jvm:2.3.13") {
                because("hag-bakgrunnsjobb")
            }
            implementation("at.yawk.lz4:lz4-java:1.11.4") {
                because("com.github.navikt:rapids-and-rivers")
                because("org.apache.kafka:kafka-clients")
            }
            implementation("org.xerial.snappy:snappy-java:1.1.10.9") {
                because("com.github.navikt:rapids-and-rivers")
                because("org.apache.kafka:kafka-clients")
            }
            implementation("org.jetbrains.kotlinx:kotlinx-datetime-jvm:0.7.1-0.6.x-compat") {
                because("integrasjonstestene krasjer fordi exposed og ktor bruker ikke-kompatible versjoner")
            }
        }

        if (erAppModul()) {
            implementation(project(":utils-felles"))

            testImplementation(testFixtures(project(":utils-felles")))
        }

        implementation("no.nav.helsearbeidsgiver:domene-inntektsmelding:$hagDomeneInntektsmeldingVersion")
        implementation("no.nav.helsearbeidsgiver:utils:$utilsVersion")
        implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:$kotlinxCoroutinesVersion")
        implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:$kotlinxSerializationVersion")

        testImplementation(testFixtures("no.nav.helsearbeidsgiver:utils:$utilsVersion"))
        testImplementation("io.kotest:kotest-assertions-core:$kotestVersion")
        testImplementation("io.kotest:kotest-framework-engine:$kotestVersion")
        testImplementation("io.kotest:kotest-runner-junit5:$kotestVersion")
        testImplementation("io.mockk:mockk:$mockkVersion")
        testImplementation("org.junit.jupiter:junit-jupiter-api:$junitJupiterVersion")
        testImplementation("org.junit.jupiter:junit-jupiter-params:$junitJupiterVersion")

        testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine:$junitJupiterVersion")
    }
}

dependencies {
    subprojects
        .filterNot { it.erIntegrasjonstestModul() }
        .forEach {
            jacocoAggregation(project(":${it.name}"))
        }
}

tasks {
    // Krever -PchangedFiles=<filA,filB,filC,...>
    register("buildMatrix") {
        description = "Printer byggbare prosjekter basert på endrede filer. Krever -PchangedFiles=<filA,filB,filC,...>."
        doLast {
            taskOutputJson(
                "project" to getBuildableProjects().toJsonList(),
            )
        }
    }

    // Krever -PclusterEnv=<dev/prod> og -PchangedFiles=<filA,filB,filC,...>
    register("deployMatrix") {
        description = "Printer deploybare prosjekter basert på endrede filer og cluster. Krever -PclusterEnv=<dev/prod> og -PchangedFiles=<filA,filB,filC,...>."
        doLast {
            deployMatrix()
        }
    }

    check {
        dependsOn(named<JacocoReport>("testCodeCoverageReport"))
    }
}

fun getBuildableProjects(): List<String> {
    val testfilRegex = Regex("^(?:apps|kontrakt|utils)/[\\w-]+/src/test(?:Fixtures)?.+")

    val changedFiles =
        project
            .property("changedFiles")
            ?.toString()
            ?.takeIf(String::isNotBlank)
            ?.split(",")
            ?.filterNot(testfilRegex::matches)
            ?: throw IllegalStateException("Ingen endrede filer funnet.")

    val hasCommonChanges =
        changedFiles.any {
            it.startsWith("kontrakt/") ||
                it.startsWith("utils/") ||
                it in
                listOf(
                    "Dockerfile",
                    "build.gradle.kts",
                    "settings.gradle.kts",
                    "gradle.properties",
                )
        }

    return subprojects
        .filter { it.erAppModul() }
        .filterNot { it.erIntegrasjonstestModul() }
        .map { it.name }
        .let { projects ->
            if (hasCommonChanges) {
                projects
            } else {
                projects.filter { project ->
                    changedFiles.any {
                        it.startsWith("apps/$project/") ||
                            it.startsWith(".nais/$project/")
                    }
                }
            }
        }
}

fun deployMatrix() {
    val cluster = "${project.property("clusterEnv")}-gcp"

    val deployableProjects =
        getBuildableProjects()
            .filterNot { project ->
                File(".nais", project)
                    .listFiles()
                    ?.filter { it.isFile && it.name == "app.$cluster.yml" }
                    .isNullOrEmpty()
            }

    taskOutputJson(
        "project" to deployableProjects.toJsonList(),
        "cluster" to setOf(cluster).toJsonList(),
    )
}

fun PluginAware.applyPlugins(vararg ids: String) {
    ids.forEach {
        pluginManager.apply(it)
    }
}

fun Task.validateMainClassFound(mainClass: String) {
    val mainClassOsSpecific = mainClass.replace(".", File.separator)

    val mainClassFound =
        this.project.sourceSets
            .findByName("main")
            ?.output
            ?.classesDirs
            ?.asFileTree
            ?.any { it.path.contains(mainClassOsSpecific) }
            ?: false

    if (!mainClassFound) throw RuntimeException("Kunne ikke finne main class: $mainClass")
}

fun Project.mainClass(): String = "$group.${name.replace("-", "")}.AppKt"

fun Project.erAppModul(): Boolean =
    !name.startsWith("kontrakt-") &&
        !name.startsWith("utils-")

fun Project.erIntegrasjonstestModul(): Boolean = name == "integrasjonstest"

fun taskOutputJson(vararg keyValuePairs: Pair<String, String>) {
    keyValuePairs
        .toList()
        .joinToString(prefix = "{", postfix = "}") { (key, value) ->
            "${key.inQuotes()}: $value"
        }.let(::print)
}

fun Iterable<String>.toJsonList(): String = joinToString(prefix = "[", postfix = "]", transform = String::inQuotes)

fun String.inQuotes(): String = "\"$this\""
