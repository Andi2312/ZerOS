// ZeroUI — приложения ZerOS (About, Battery, Themes, Setup, Updater).
// Все вместе, одним Gradle-проектом, прямо в исходниках ZerOS: путь ASCII,
// поэтому копировать в %TEMP% или городить junction'ы не нужно (кириллица
// ломает aapt2/apksigner).
//
//   gradlew :about:assembleRelease
//   gradlew :battery:assembleRelease
//   gradlew :themes:assembleRelease
//   gradlew :setup:assembleRelease
//   gradlew :updater:assembleRelease
//
// Результат — неподписанный APK в <модуль>/build/outputs/apk/release/;
// выравнивание и подпись платформенным ключом делает build.ps1.
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    plugins {
        id("com.android.application") version "9.5.3"
        id("org.jetbrains.kotlin.android") version "2.4.21"
        id("org.jetbrains.kotlin.plugin.compose") version "2.4.21"
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "zeroapps"

include(":about")
include(":battery")
include(":themes")
include(":setup")
include(":updater")
