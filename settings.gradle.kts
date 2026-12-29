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

rootProject.name = "headunit-launcher"

include(":app:launcher")
include(":app:cluster")
include(":core:car")
include(":core:design")
include(":core:connect")
include(":core:map")
include(":app:companion")
include(":feature:hvac")
include(":feature:drivemode")
include(":feature:media")
include(":feature:weather")
include(":feature:apprail")
include(":feature:topstatus")
include(":feature:uxrestrictions")
include(":feature:ev")
include(":provider:weather-mock")
