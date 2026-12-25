plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

val natives by configurations.creating

android {
    namespace = "com.hopehospital.life.android"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.hopehospital.life"
        minSdk = libs.versions.androidMinSdk.get().toInt()
        targetSdk = libs.versions.androidTargetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = libs.versions.jvmTarget.get()
    }

    sourceSets {
        getByName("main") {
            assets.srcDirs("../assets")
        }
    }

    packaging {
        jniLibs {
            pickFirsts += listOf(
                "lib/armeabi-v7a/libgdx.so",
                "lib/arm64-v8a/libgdx.so",
                "lib/x86/libgdx.so",
                "lib/x86_64/libgdx.so"
            )
        }
    }
}

val gdxVersion = libs.versions.gdx.get()

dependencies {
    implementation(project(":core"))
    implementation(libs.gdx.core)
    implementation(libs.gdx.backend.android)

    natives("com.badlogicgames.gdx:gdx-platform:$gdxVersion:natives-armeabi-v7a")
    natives("com.badlogicgames.gdx:gdx-platform:$gdxVersion:natives-arm64-v8a")
    natives("com.badlogicgames.gdx:gdx-platform:$gdxVersion:natives-x86")
    natives("com.badlogicgames.gdx:gdx-platform:$gdxVersion:natives-x86_64")

}

fun resolveAndroidAbi(jarName: String): String? = when {
    jarName.endsWith("-natives-armeabi-v7a.jar") -> "armeabi-v7a"
    jarName.endsWith("-natives-arm64-v8a.jar") -> "arm64-v8a"
    jarName.endsWith("-natives-x86.jar") -> "x86"
    jarName.endsWith("-natives-x86_64.jar") -> "x86_64"
    else -> null
}

tasks.register("copyAndroidNatives") {
    doLast {
        val jniRoot = layout.buildDirectory.dir("extracted-jniLibs").get().asFile
        jniRoot.deleteRecursively()

        natives.files.forEach { jar ->
            val abi = resolveAndroidAbi(jar.name) ?: return@forEach
            val outputDir = file("${jniRoot.absolutePath}/$abi")
            outputDir.mkdirs()
            copy {
                from(zipTree(jar)) {
                    include("*.so")
                    eachFile {
                        path = name
                    }
                }
                into(outputDir)
                includeEmptyDirs = false
            }
        }
    }
}

android {
    sourceSets {
        getByName("main") {
            jniLibs.srcDirs(layout.buildDirectory.dir("extracted-jniLibs"))
        }
    }
}

tasks.matching { it.name == "preBuild" }.configureEach {
    dependsOn("copyAndroidNatives")
}
