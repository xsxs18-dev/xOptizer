plugins {
    id("dev.kikugie.stonecutter")
}

stonecutter active "26.4"

stonecutter parameters {
}

// Builds every Minecraft version and collects the jars in dist/
tasks.register("buildAll") {
    group = "build"
    dependsOn(stonecutter.tasks.named("build"))
}
