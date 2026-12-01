plugins {
    java
}

val isJitPack = System.getenv("JITPACK")?.equals("true", ignoreCase = true) == true
val cliGroup = gradle.startParameter.projectProperties["group"]?.takeIf { it.isNotBlank() }
val cliVersion = gradle.startParameter.projectProperties["version"]?.takeIf { it.isNotBlank() }

allprojects {
    group = cliGroup
        ?: (if (isJitPack) System.getenv("GROUP")?.takeIf { it.isNotBlank() } else null)
        ?: "dev.decorate"
    version = cliVersion
        ?: (if (isJitPack) System.getenv("VERSION")?.takeIf { it.isNotBlank() } else null)
        ?: "0.6.0"

    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/") {
            name = "papermc"
        }
        maven("https://repo.codemc.io/repository/maven-releases/") {
            name = "codemc-releases"
        }
        maven("https://repo.extendedclip.com/releases/") {
            name = "placeholderapi"
        }
        maven("https://maven.enginehub.org/repo/") {
            name = "enginehub"
        }
        maven("https://repo.alessiodp.com/releases/") {
            name = "alessiodp"
        }
    }
}

subprojects {
    apply(plugin = "java-library")

    java {
        toolchain.languageVersion.set(JavaLanguageVersion.of(21))
        withSourcesJar()
        withJavadocJar()
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release.set(21)
        options.compilerArgs.addAll(listOf("-parameters"))
    }

    tasks.withType<Javadoc>().configureEach {
        options.encoding = "UTF-8"
        (options as? StandardJavadocDocletOptions)?.addStringOption("Xdoclint:none", "-quiet")
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
    }
}
