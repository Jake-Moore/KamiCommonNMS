@Suppress("PropertyName")
val VERSION = "1.2.40-SNAPSHOT" // -SNAPSHOT marks WIP versions (snapshots are not CI published)

plugins {
    id("com.gradleup.shadow") version "9.6.1" apply false
    // beta.23's own task classes are Java 21, so versions/build.gradle.kts pins paperweight's workers
    //  to each module's toolchain, which is never below 21: see the TOOLCHAIN note there, where the
    //  toolchain is deliberately not the floor. Decompiling on 21 is why the Java 17 era dev bundles
    //  go through gradle/respell-dev-bundle-floats.gradle.kts.
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.23" apply false
}

val highestPaperDep = "26.2.build.124-stable"

// Testing server APIs (the earliest supported version, and the latest PaperMC version)
val oldestServerAPI = "net.techcable.tacospigot:server:1.8.8-R0.2-REDUCED-KC"
val newestServerAPI = "io.papermc.paper:paper-api:$highestPaperDep"

ext {
    // Use ENV variable to switch between oldest and newest API for testing
    val useNewestAPI: String? = System.getenv("MC_SERVER_NEWEST_API")
    val testingServerAPI = if (useNewestAPI != null && useNewestAPI.equals("true", true)) {
        newestServerAPI
    } else {
        oldestServerAPI
    }

    // Run Configurations can be set up to supply alternate server API dependencies for quick compilation testing.
    //  This is used by the `api` and `core` modules which just use generic version-independent server APIs
    val serverVersionAPI = System.getenv("MC_SERVER_API") ?: testingServerAPI
    set("serverAPI", serverVersionAPI)

    // project property exposing the highest paper version currently verified to work
    //   the project may support newer versions, but we have not tested or compiled against them yet
    set("highestPaperDep", highestPaperDep)
    // standalone-utils is compileOnly in all four places NMS references it, so it is never bundled:
    // the parser that actually runs arrives inside the consuming KamiCommon jar. That is also what
    // stops the two repos deadlocking, since standalone-utils names nothing from NMS.
    // The pin still matters for COMPILE-time correctness: anything reasoning about dispatch from
    // this classpath gets that version's answers. Verified 2026-08-30 against alpha.40, which
    // encodes 26.2.build.115 as 260200 and 1.21.11 as 12111, so it reads both eras correctly.
    // (The previous note here claimed this module must support Java 17 'since it's used in nms
    //  modules requiring Java 17'. That predates the floor work: standalone-utils is floor 8 now
    //  and every versions/* toolchain is 21 or 25, so the constraint it described no longer exists.)
    set("standaloneUtils", "com.kamikazejam.kamicommon:standalone-utils:5.0.0-alpha.50")
    // Lombok Dependency
    set("lombokDep", "org.projectlombok:lombok:1.18.48")
    set("jetbrainsDep", "org.jetbrains:annotations:26.1.0")
    set("adventureDep", ":text")
}
extra["commonDependencies"] = listOf(
    // 2.15.3's MinecraftVersion stops at MC1_21_R6; 2.16.0 adds MC26_1 and MC26_2.
    "de.tr7zw:item-nbt-api:2.16.2",
    // 13.5.1 reads only a single-digit major and throws from XMaterial's <clinit> on 26.x.
    "com.github.cryptomorin:XSeries:13.8.0",
)

allprojects {
    group = "com.kamikazejam.kamicommon"
    version = VERSION
    description = "KamikazeJAM's nms library for Paper."

    tasks.withType<Javadoc> {
        (options as StandardJavadocDocletOptions).apply {
            encoding = "UTF-8"
            charSet = "UTF-8"
        }
    }
}

subprojects {
    repositories {
        mavenLocal()
        mavenCentral()
        // PaperMC & SpigotMC
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
        // Luxious Nexus
        maven("https://repo.luxiouslabs.net/repository/maven-public/")
        // Spigot Plugin Repos
        maven("https://repo.codemc.org/repository/maven-public/")
        maven("https://maven.citizensnpcs.co/repo")
        maven("https://mvn.lumine.io/repository/maven-public/") {
            content {
                includeGroup("io.lumine")
                excludeGroup("org.jetbrains")
            }
        }
        maven("https://repo.extendedclip.com/content/repositories/placeholderapi/")

        // Misc repos
        maven("https://jitpack.io")
        gradlePluginPortal()
    }

    // We want UTF-8 for everything
    tasks.withType<JavaCompile> {
        options.encoding = Charsets.UTF_8.name()
    }
}

tasks.register("printVersion") {
    doLast {
        println(project.version)
    }
}

tasks.register("printPaperVersion") {
    doLast {
        println(highestPaperDep)
    }
}

tasks.register("printOldestServerAPI") {
    doLast {
        println(oldestServerAPI)
    }
}
tasks.register("printNewestServerAPI") {
    doLast {
        println(newestServerAPI)
    }
}

tasks.register("printOldestServerAPI-short") {
    val version = oldestServerAPI.split(":").lastOrNull()
        ?: throw GradleException("Invalid oldestServerAPI format")
    val semver = version.split("-").firstOrNull()
        ?: throw GradleException("Invalid oldestServerAPI version format")
    doLast {
        println(semver)
    }
}

tasks.register("printNewestServerAPI-short") {
    val version = newestServerAPI.split(":").lastOrNull()
        ?: throw GradleException("Invalid newestServerAPI format")
    val semver = version.split("-").firstOrNull()
        ?: throw GradleException("Invalid newestServerAPI version format")
    doLast {
        println(semver)
    }
}