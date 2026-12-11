pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "tane"
include(":app")

// 共通デザインシステム sumi(git submodule)
include(":sumi")
project(":sumi").projectDir = file("sumi/ds")
