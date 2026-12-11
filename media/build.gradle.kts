plugins {
    id("buildsrc.convention.kotlin-jvm")
}

dependencies {
    api(project(":models"))
    testImplementation(kotlin("test"))
    testImplementation(libs.bundles.testEcosystem)
}

tasks.test {
    jvmArgs(
        "--enable-native-access=ALL-UNNAMED",
        "-Djava.awt.headless=true"
    )
}
