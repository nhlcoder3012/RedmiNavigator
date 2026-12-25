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

rootProject.name = "RedmiNavigator"

include(
    ":app",
    ":core:model",
    ":core:navigation",
    ":core:routing",
    ":core:location",
    ":core:map",
    ":core:notification",
    ":core:smartwatch",
)
