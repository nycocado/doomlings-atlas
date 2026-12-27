plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    // Java reads no WebP: with this on the class path, ImageIO does.
    runtimeOnly(libs.twelvemonkeys.imageio.webp)
    testImplementation(libs.kotlin.test)
}

application {
    mainClass = "dev.nycocado.atlas.pages.MainKt"
    applicationDefaultJvmArgs = listOf("-Djava.awt.headless=true", "-Xmx2g")
}

tasks.withType<Test>().configureEach {
    // A page is built from the template, the tokens, the fonts and the logo of the repo.
    val sources = listOf(".claude/skills/pages/template", "design", "app/src/main/res/font").map(rootDir::resolve)
    sources.forEach { inputs.dir(it).withPathSensitivity(PathSensitivity.RELATIVE) }
    systemProperty("repo.dir", rootDir.path)
}
