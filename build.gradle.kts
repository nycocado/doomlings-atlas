// The build tools bring older versions, with known vulnerabilities: Dependabot's alerts 1, 5, 7, 8, 11 and 14. None is in the
// APK. For Bouncy Castle and httpclient this can go with AGP 9.6, and for guava once Hilt's compiler brings 33.7.2 too.
buildscript {
    dependencies {
        constraints {
            listOf(
                libs.bouncycastle.prov,
                libs.bouncycastle.pkix,
                libs.guava,
                libs.httpclient,
            ).forEach { classpath(it) }
        }
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.screenshot) apply false
    alias(libs.plugins.aboutlibraries) apply false
    alias(libs.plugins.spotless)
}

// The same for what a tool of the build resolves by itself, in a configuration of its own: Lint, KSP, Hilt, the screenshot tests.
val raised = libs.run { listOf(bouncycastle.prov, bouncycastle.pkix, guava, httpclient) }
subprojects {
    configurations.configureEach {
        if (isCanBeResolved && isCanBeDeclared) {
            raised.forEach { dependencyConstraints.add(project.dependencies.constraints.create(it.get())) }
        }
    }
}

spotless {
    val ktlintVersion = libs.versions.ktlint.get()
    kotlin {
        target("app/src/**/*.kt", "shared/src/**/*.kt")
        // Not run by default with ktlint 1.8.
        ktlint(ktlintVersion).editorConfigOverride(mapOf("ktlint_standard_no-unused-imports" to "enabled"))
    }
    kotlinGradle {
        target("*.gradle.kts", "app/*.gradle.kts", "shared/*.gradle.kts")
        ktlint(ktlintVersion)
    }
}
