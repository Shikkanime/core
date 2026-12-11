plugins {
    id("buildsrc.convention.kotlin-jvm")
}

dependencies {
    api(project(":models"))
    testImplementation(kotlin("test"))
    testImplementation(libs.bundles.testEcosystem)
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
