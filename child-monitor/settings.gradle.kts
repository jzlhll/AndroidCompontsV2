pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    defaultLibrariesExtensionName.set("childMonitorLibs")
    versionCatalogs {
        create("libs") { from(files("../gradle/libs.versions.toml")) }
    }
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

gradle.extra["compileSdk"] = 37
gradle.extra["targetSdk"] = 36
gradle.extra["minSdk"] = 29
gradle.extra["sourceCompatibility"] = JavaVersion.VERSION_17
gradle.extra["targetCompatibility"] = JavaVersion.VERSION_17

rootProject.name = "ChildMonitor"
include(":androidApp")
include(":Module-AndroidCommon")
project(":Module-AndroidCommon").projectDir = file("../Module-AndroidCommon")

include(":Module-AndroidUi")
project(":Module-AndroidUi").projectDir = file("../Module-AndroidUi")

include(":Module-AndroidUiEx")
project(":Module-AndroidUiEx").projectDir = file("../Module-AndroidUiEx")

include(":Module-AndroidColor")
project(":Module-AndroidColor").projectDir = file("../Module-AndroidColor")

include(":Module-AuSimplePermission")
project(":Module-AuSimplePermission").projectDir = file("../Module-AuSimplePermission")
