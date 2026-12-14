plugins {
    id("buildsrc.convention.kotlin-jvm")
    alias(libs.plugins.shikkanimeFrameworkKoin)
}

dependencies {
    api(project(":models"))
    implementation(libs.shikkanimeFrameworkKoin)
    implementation(libs.shikkanimeFrameworkKtor)
    testImplementation(kotlin("test"))
    testImplementation(libs.bundles.testEcosystem)
    testImplementation(libs.shikkanimeFrameworkKtorTest)
}

tasks.register<Sync>("installDist") {
    from(tasks.jar)
    from(configurations.runtimeClasspath)
    into(layout.buildDirectory.dir("install/media/lib"))
}

tasks.test {
    jvmArgs(
        "--enable-native-access=ALL-UNNAMED",
        "-Djava.awt.headless=true"
    )
}
