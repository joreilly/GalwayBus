plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.shadowPlugin)
    application
}

dependencies {
    implementation(libs.mcp.server)
    implementation(libs.ktor.server.cio)
    implementation(libs.kotlinx.coroutinesCore)
    implementation(libs.kotlinx.io.core)
    implementation(libs.kotlinx.serializationJson)
    implementation(projects.shared)
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(17)
    }
}

application {
    mainClass = "MainKt"
}

// Some of JetBrains' Compose runtime and lifecycle desktop artifacts are empty redirects to Google's
// androidx ones and share their jar names, so lib/ would hold each name twice and distZip/distTar
// fail. Leave the empty redirects out; Google's jars carry the classes. Don't use a blanket
// duplicatesStrategy here: it can keep the empty jar. shadowJar does its own merging.
distributions {
    main {
        contents {
            exclude {
                it.file.path.contains("${File.separator}org.jetbrains.compose.runtime${File.separator}") ||
                    it.file.path.contains("${File.separator}org.jetbrains.androidx.lifecycle${File.separator}")
            }
        }
    }
}

tasks.shadowJar {
    archiveFileName.set("serverAll.jar")
    archiveClassifier.set("")
    manifest {
        attributes["Main-Class"] = "MainKt"
    }
}
