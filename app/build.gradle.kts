import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.desktop)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.thangkieu.tick"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.thangkieu.tick"
        minSdk = 26
        targetSdk = 35
        // The Build workflow's run number, so every build is higher than the one before it.
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        // A version tag builds that exact version (v1.4.0 -> 1.4.0); other builds are dev.<run number>.
        versionName = System.getenv("GITHUB_REF_NAME")?.takeIf { System.getenv("GITHUB_REF_TYPE") == "tag" }?.removePrefix("v")
            ?: ("dev." + (System.getenv("GITHUB_RUN_NUMBER") ?: "0"))
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // One shared key, kept in the repo, for test builds. Tagged releases are signed again with the
    // private release key by .github/scripts/sign-release.sh.
    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("keystore/tick.keystore")
            storePassword = "android"
            keyAlias = "tick"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

// One app, two homes. The phone app is in src/main as before, the Mac app in src/desktopMain, and what they share
// in src/commonMain. Shared code is only ever compiled as part of one of the two, each with its own Compose:
// Google's on the phone and JetBrains' on the Mac, so the Mac app can't change which one the phone gets.
kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    jvm("desktop") {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        androidMain {
            kotlin.srcDir("src/main/java")
            dependencies {
                implementation(libs.androidx.core.ktx)
                implementation(libs.androidx.activity.compose)
                implementation(libs.androidx.lifecycle.runtime.compose)
                implementation(libs.androidx.lifecycle.viewmodel.compose)
                implementation(project.dependencies.platform(libs.compose.bom))
                implementation(libs.compose.ui)
                implementation(libs.compose.ui.graphics)
                implementation(libs.compose.ui.tooling.preview)
                implementation(libs.compose.material3)
                implementation(libs.compose.material.icons.core)
                implementation(libs.compose.animation)
                implementation(libs.room.runtime)
                implementation(libs.room.ktx)
                implementation(libs.glance.appwidget)
                implementation(libs.glance.material3)
                implementation(libs.datastore.preferences)
                implementation(libs.kotlinx.coroutines.android)
                implementation(libs.mlkit.genai.prompt)
                implementation(libs.play.services.auth)
                implementation(libs.work.runtime)
                implementation(libs.media3.transformer)
                implementation(libs.media3.effect)
            }
        }
        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(compose.animation)
                implementation(libs.desktop.material3)
                implementation(libs.desktop.material.icons.core)
                implementation(libs.desktop.lifecycle.runtime.compose)
                implementation(libs.desktop.lifecycle.viewmodel)
                implementation(libs.room.runtime)
                implementation(libs.sqlite.bundled)
                implementation(libs.datastore.preferences.core)
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.org.json)
            }
        }
        androidUnitTest {
            kotlin.srcDir("src/test/java")
            dependencies {
                implementation(libs.junit)
                implementation(libs.org.json)
            }
        }
        androidInstrumentedTest {
            kotlin.srcDir("src/androidTest/java")
            dependencies {
                implementation(libs.junit)
                implementation(libs.androidx.test.ext.junit)
                implementation(libs.androidx.test.runner)
            }
        }
        val desktopTest by getting {
            // The same tests as the phone app, then its own.
            kotlin.srcDir("src/test/java")
            dependencies {
                implementation(libs.junit)
            }
        }
    }
}

// Having two homes in one module would move the phone app's files; they stay where they were. This comes after
// the kotlin block, which would otherwise set it back.
android.sourceSets {
    getByName("main") {
        manifest.srcFile("src/main/AndroidManifest.xml")
        res.srcDir("src/main/res")
        assets.srcDir("src/main/assets")
    }
    getByName("androidTest").assets.srcDir("src/androidTest/assets")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Room writes the same schema file for debug and release, so building both at once can read it half
// written and fail. Run them one after the other.
tasks.matching { it.name == "kspReleaseKotlinAndroid" }.configureEach { mustRunAfter("kspDebugKotlinAndroid") }

dependencies {
    debugImplementation(libs.compose.ui.tooling)
    add("kspAndroid", libs.room.compiler)
    add("kspDesktop", libs.room.compiler)
}

// Google's client for an app on a computer. Its "secret" ships inside every copy, so it isn't one.
val googleClient = tasks.register("googleClient") {
    val id = providers.environmentVariable("PURRDO_GOOGLE_CLIENT_ID").orElse("")
    val secret = providers.environmentVariable("PURRDO_GOOGLE_CLIENT_SECRET").orElse("")
    val out = layout.buildDirectory.dir("google-client")
    inputs.property("id", id)
    inputs.property("secret", secret)
    outputs.dir(out)
    doLast { out.get().file("google-client.properties").asFile.writeText("id=${id.get()}\nsecret=${secret.get()}\n") }
}
// The pictures and the typeface come from the phone app's own files, so there is one copy of each.
tasks.named<ProcessResources>("desktopProcessResources") {
    from("src/main/res/drawable-nodpi") { include("*.webp"); into("pictures") }
    from("src/main/res/font") { into("font") }
    from("src/main/assets/licenses") { into("licenses") }
    from(googleClient)
}

// On an Apple chip the app always gets a seal, even without an Apple account, but on Intel it gets none. Without
// one macOS can't tell the app's files belong together. This gives it the same free seal, from the inside out.
val intelMac = System.getProperty("os.name").startsWith("Mac") && System.getProperty("os.arch") == "x86_64"
if (intelMac) tasks.matching { it.name == "createDistributable" }.configureEach {
    doLast {
        val app = layout.buildDirectory.dir("compose/binaries/main/app/Purrdo.app").get().asFile
        val runtime = File(app, "Contents/runtime")
        val inside = app.walk().filter { it.isFile && (it.extension == "dylib" || it.name == "jspawnhelper") }.toList()
        (inside + runtime + app).forEach {
            val sign = ProcessBuilder("/usr/bin/codesign", "--force", "--sign", "-", it.path).inheritIO().start()
            check(sign.waitFor() == 0) { "Couldn't seal $it" }
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.thangkieu.tick.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg)
            packageName = "Purrdo"
            // A Mac app's version is numbers only, so a test version carries the number it is a test of.
            packageVersion = System.getenv("GITHUB_REF_NAME")?.takeIf { System.getenv("GITHUB_REF_TYPE") == "tag" }
                ?.removePrefix("v")?.substringBefore('-') ?: "1.0.0"
            copyright = "Made with \u2764\uFE0F by thangkieu in Singapore, me.purrspective.uk"
            modules("java.sql", "java.naming", "jdk.crypto.ec", "jdk.unsupported")
            macOS {
                bundleID = "com.thangkieu.tick"
                dockName = "Purrdo"
                packageBuildVersion = System.getenv("GITHUB_RUN_NUMBER") ?: "1"
                iconFile.set(file("src/desktopMain/icon/purrdo.icns"))
                // macOS slows down apps with no window on screen, and a reminder has to ring on time.
                infoPlist { extraKeysRawXml = "<key>LSAppNapIsDisabled</key><true/>" }
            }
        }
    }
}
