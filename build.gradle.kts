plugins {
    id("dev.kikugie.loom-back-compat")
}

version = "${property("mod.version")}+${sc.current.version}"
base.archivesName = property("mod.id") as String

val requiredJava: JavaVersion = when {
    sc.current.parsed >= "26.1" -> JavaVersion.VERSION_25
    else -> JavaVersion.VERSION_21
}

repositories {
    fun strictMaven(url: String, alias: String, vararg groups: String) = exclusiveContent {
        forRepository { maven(url) { name = alias } }
        filter { groups.forEach(::includeGroup) }
    }
    strictMaven("https://api.modrinth.com/maven", "Modrinth", "maven.modrinth")
    mavenCentral()
}

dependencies {
    minecraft("com.mojang:minecraft:${sc.current.version}")
    loomx.applyMojangMappings()

    modImplementation("net.fabricmc:fabric-loader:${property("deps.fabric_loader")}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${sc.properties.get<String>("deps.fabric_api")}")

    // Optional: the settings button in Mod Menu.
    modCompileOnly("maven.modrinth:modmenu:${sc.properties.get<String>("deps.modmenu")}")
    modLocalRuntime("maven.modrinth:modmenu:${sc.properties.get<String>("deps.modmenu")}")
}

loom {
    fabricModJsonPath = rootProject.file("src/main/resources/fabric.mod.json")

    decompilerOptions.named("vineflower") {
        options.put("mark-corresponding-synthetics", "1")
    }

    runConfigs.all {
        preferGradleTask = true
        generateRunConfig = true
        runDirectory = rootProject.file("run")
    }
}

java {
    targetCompatibility = requiredJava
    sourceCompatibility = requiredJava

    toolchain {
        vendor = JvmVendorSpec.ADOPTIUM
        languageVersion = JavaLanguageVersion.of(requiredJava.majorVersion)
    }
}

tasks {
    processResources {
        fun MutableMap<String, String>.register(key: String, value: String) {
            inputs.property(key, value)
            set(key, value)
        }

        val props = buildMap {
            register("id", sc.properties["mod.id"])
            register("name", sc.properties["mod.name"])
            register("version", project.version.toString())
            register("minecraft", sc.properties["mod.mc_compat"])
            register("java", requiredJava.majorVersion)
        }

        filesMatching("fabric.mod.json") { expand(props) }

        val mixinJava = "JAVA_${requiredJava.majorVersion}"
        filesMatching("*.mixins.json") { expand("java" to mixinJava) }
    }

    withType<JavaCompile> {
        options.encoding = "UTF-8"
    }

    withType<Jar> {
        val name = project.property("mod.id")
        inputs.property("mod_id", name)
        from(rootProject.file("LICENSE")) { rename { "${it}_$name" } }
    }

    // Collects the finished jar in dist/ (gitignored) after every build.
    val collect = register<Copy>("collectJar") {
        from(loomx.modJar.flatMap { it.archiveFile })
        into(rootProject.layout.projectDirectory.dir("dist"))
    }
    named("build") { finalizedBy(collect) }
}

// In-game end-to-end test against a real dedicated server:
// ./gradlew :26.4:runClientGameTest -> "XOPTIZER TEST PASSED" in the log
fabricApi {
    configureTests {
        createSourceSet = true
        modId = "xoptizer-test"
        enableGameTests = false
        enableClientGameTests = true
        eula = true
        username = "XOptizerTester"
    }
}

// 1.21.11 is obfuscated: in development it runs with Mojang names, players run intermediary names. Its test also
// runs the remapped jar the way a player would: ./gradlew :1.21.11:prodClientGameTest -> "XOPTIZER TEST PASSED"
if (sc.current.version == "1.21.11") {
    val gametestSources = sourceSets.getByName("gametest")
    val gametestJar = tasks.register<Jar>("gametestJar") {
        from(gametestSources.output)
        archiveBaseName = "xoptizer-test"
        archiveClassifier = "dev"
        destinationDirectory = layout.buildDirectory.dir("gametest")
    }
    val remapGametestJar = tasks.register<net.fabricmc.loom.task.RemapJarTask>("remapGametestJar") {
        inputFile = gametestJar.flatMap { it.archiveFile }
        classpath.from(gametestSources.compileClasspath)
        archiveBaseName = "xoptizer-test"
        archiveClassifier = ""
        destinationDirectory = layout.buildDirectory.dir("gametest")
    }
    val prodMods = configurations.create("prodGameTestMods") { isTransitive = false }
    dependencies {
        prodMods("net.fabricmc.fabric-api:fabric-api:${sc.properties.get<String>("deps.fabric_api")}")
        // The published Fabric API jar leaves the test modules out.
        prodMods(fabricApi.module("fabric-client-gametest-api-v1", sc.properties.get<String>("deps.fabric_api")))
    }
    val prodRun = layout.buildDirectory.dir("run/prodGameTest")
    val prepareProdMods = tasks.register<Sync>("prepareProdGameTestMods") {
        from(tasks.named("remapJar"), remapGametestJar, prodMods)
        into(prodRun.map { it.dir("mods") })
    }
    tasks.register<net.fabricmc.loom.task.prod.ClientProductionRunTask>("prodClientGameTest") {
        dependsOn(prepareProdMods)
        mods.setFrom()
        runDir = prodRun
        jvmArgs.addAll("-Dfabric.client.gametest", "-Xmx3G")
        // A test run is never "up to date".
        outputs.upToDateWhen { false }
        val run = prodRun.get().asFile
        doFirst {
            // The test starts its own dedicated server in this folder.
            run.mkdirs()
            run.resolve("eula.txt").writeText("eula=true\n")
        }
    }
}
