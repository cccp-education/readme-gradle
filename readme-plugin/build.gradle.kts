import build.workspace.WorkspaceCatalogCoordinates

buildscript {
    repositories {
        mavenLocal()
        mavenCentral()
    }
    configurations.all {
        resolutionStrategy {
            force("org.jetbrains:annotations:26.0.2-1")
        }
    }
}

plugins {
    // CNV-27 — ergonomic borough facade: gradle-plugin, publishing, quality,
    // lint, kover and hygiene composed from the conventions source tree.
    id("education.cccp.build.borough.plugin")
    alias(libs.plugins.publish)
    alias(libs.plugins.codebase)
}

// CNV-HYG-3 — `readme-plugin/` is the Gradle build directory while the git
// repository root holds `.github/` and `CHANGELOG.md`.
hygieneConventions {
    actionsPinned {
        enabled = true
        rootDir = rootProject.projectDir.parentFile
    }
    changelog {
        enabled = true
        file = "../CHANGELOG.md"
    }
    evals {
        enabled = true
    }
}

group = "education.cccp"
// MEM-CAT-ROLLOUT-6 (D3) — self version derived from the published workspace catalog.
version =
    ws.versions.readme.plugin
        .get()

publishingConventions {
    publicationType = "PLUGIN"
    // CNV-20.7 — published-pin guard from conventions; the expected version is
    // injected from the published workspace catalogue.
    publishedPinArtifact = "readme-plugin"
    publishedPinExpectedVersion =
        ws.versions.readme.plugin
            .get()
    publishedPinPluginId = "education.cccp.readme"
    pomName = "README helper Plugin"
    pomDescription =
        "Generates GitHub-compatible README.adoc files from README_truth.adoc source files. " +
        "Replaces diagram blocks with PNG images committed back to the repository via GitHub Actions and JGit."
}

// PINS-BOM-5 — channel-aware workspace-bom platform derived from the `ws` catalogue.
val workspaceBomPlatform: String =
    WorkspaceCatalogCoordinates.workspaceBomNotation(
        providers.gradleProperty("channel").getOrElse("central"),
        ws.versions.workspace.bom
            .get(),
    )

dependencies {
    compileOnly(platform(workspaceBomPlatform))
    testImplementation(platform(workspaceBomPlatform))

    implementation(kotlin("stdlib-jdk8"))
    implementation(gradleApi())
    implementation(gradleKotlinDsl())

    // Active plugin dependencies
    implementation(libs.bundles.readme)
    implementation(libs.bundles.jgit)

    compileOnly(libs.bundles.readme.utils)

    // Unit test dependencies
    testImplementation(kotlin("test-junit5"))
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation(libs.slf4j)
    testRuntimeOnly(libs.logback)
    testImplementation(libs.assertj.core)
    testImplementation(libs.mockito.kotlin)
    testImplementation(libs.mockito.junit.jupiter)
    testImplementation(libs.kotlin.test.junit5)
    testImplementation(libs.bundles.coroutines)

    // Cucumber dependencies (unit test scope)
    testImplementation(libs.bundles.cucumber)
}

// ── Test logging ─────────────────────────────────────────────────────────────
tasks.withType<Test> {
    // Publication hygiene (D5) — the *published* catalog version is injected by
    // Gradle instead of read from the sibling worktree (racy across sessions and
    // absent in CI, which clones only this repository). Patron graphify D5-RACE
    // (S-029). The test falls back to the sibling toml only for local runs.
    systemProperty(
        "readme.publishedCatalog.version",
        ws.versions.readme.plugin
            .get(),
    )
}

// ── Unit tests — exclude Cucumber scenarios and functional tests ──────────────
tasks.named<Test>("test") {
    filter {
        excludeTestsMatching("readme.scenarios.**")
        excludeTestsMatching("readme.ReadmeGradlePluginFunctionalTests")
    }
}

// ── Functional test source set ────────────────────────────────────────────────
// IMPORTANT: declared via sourceSets.creating so that gradlePlugin.testSourceSets
// can register it — this is what makes Gradle generate plugin-under-test-metadata.properties
// which is required by GradleRunner.withPluginClasspath()
val functionalTest: SourceSet by sourceSets.creating {
    java { srcDirs("src/functionalTest/kotlin") }
    resources { srcDirs("src/functionalTest/resources") }
}

// Register with gradlePlugin so plugin-under-test-metadata.properties is generated
gradlePlugin.testSourceSets.add(functionalTest)

dependencies {
    add(functionalTest.implementationConfigurationName, gradleTestKit())
    add(functionalTest.implementationConfigurationName, kotlin("stdlib-jdk8"))
    add(functionalTest.implementationConfigurationName, kotlin("test-junit5"))
    add(functionalTest.implementationConfigurationName, "org.slf4j:slf4j-api:2.0.17")
    add(functionalTest.runtimeOnlyConfigurationName, "org.junit.platform:junit-platform-launcher")
    add(functionalTest.implementationConfigurationName, libs.assertj.core)
    add(functionalTest.implementationConfigurationName, libs.mockito.kotlin)
    add(functionalTest.implementationConfigurationName, libs.mockito.junit.jupiter)
    libs.bundles.coroutines.get().forEach { dep ->
        add(functionalTest.implementationConfigurationName, dep)
    }
}

// Exclude logback from test classpaths to avoid SLF4J conflicts with Gradle's own logging
configurations {
    named("testRuntimeClasspath") {
        exclude(group = "ch.qos.logback", module = "logback-classic")
    }
    named("testImplementation") {
        exclude(group = "ch.qos.logback", module = "logback-classic")
    }
    named(functionalTest.runtimeClasspathConfigurationName) {
        exclude(group = "ch.qos.logback", module = "logback-classic")
    }
}

tasks.named<ProcessResources>(functionalTest.processResourcesTaskName) {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

val functionalTestTask =
    tasks.register<Test>("functionalTest") {
        description = "Runs functional tests."
        group = "verification"
        testClassesDirs = functionalTest.output.classesDirs
        classpath = configurations[functionalTest.runtimeClasspathConfigurationName] + functionalTest.output
        useJUnitPlatform()
    }

// ── Cucumber source set config ────────────────────────────────────────────────
sourceSets {
    test {
        resources { srcDir("src/test/features") }
        java { srcDir("src/test/scenarios") }
    }
}

configurations.named("testImplementation").configure {
    extendsFrom(configurations.named(functionalTest.implementationConfigurationName).get())
}
configurations.named("testRuntimeOnly").configure {
    extendsFrom(configurations.named(functionalTest.runtimeOnlyConfigurationName).get())
}
dependencies {
    testImplementation(functionalTest.output)
}

// ── Cucumber test task ────────────────────────────────────────────────────────
val cucumberTest =
    tasks.register<Test>("cucumberTest") {
        description = "Runs Cucumber BDD tests."
        group = "verification"
        testClassesDirs =
            sourceSets.test
                .get()
                .output.classesDirs
        classpath = configurations.testRuntimeClasspath.get() +
            sourceSets.test.get().output +
            functionalTest.output +
            sourceSets.main.get().output
        useJUnitPlatform {
            excludeEngines("junit-jupiter")
        }
        systemProperty("cucumber.junit-platform.naming-strategy", "long")
        outputs.upToDateWhen { false }
        dependsOn(functionalTest.classesTaskName)
        dependsOn(tasks.classes)
    }

tasks.check {
    dependsOn(functionalTestTask)
    dependsOn(cucumberTest)
}

// ── Gradle plugin metadata ────────────────────────────────────────────────────
gradlePlugin {
    website.set("https://github.com/cccp-education/readme-gradle/")
    vcsUrl.set("https://github.com/cccp-education/readme-gradle.git")

    plugins {
        create("readme") {
            // MEM-CAT-ROLLOUT-6 — plugin id declared inline (stable publication identity, D5 hygiene).
            id = "education.cccp.readme"
            implementationClass = "readme.ReadmePlugin"
            displayName = "README helper Plugin"
            description =
                """
                Generates GitHub-compatible README.adoc files from README_truth.adoc
                source files. Replaces diagram blocks with PNG images committed back
                to the repository via GitHub Actions and JGit.
                """.trimIndent()
            tags.set(
                listOf(
                    "asciidoc",
                    "plantuml",
                    "readme",
                    "documentation",
                    "github",
                    "diagram",
                ),
            )
        }
    }
}
