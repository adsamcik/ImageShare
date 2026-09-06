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
        exclusiveContent {
            forRepository {
                maven {
                    name = "TraceboxGitHubPackages"
                    url = uri("https://maven.pkg.github.com/adsamcik/tracebox")
                    credentials {
                        username = providers.gradleProperty("gpr.user")
                            .orElse(providers.environmentVariable("GITHUB_ACTOR")).orNull
                        password = providers.gradleProperty("gpr.key")
                            .orElse(providers.environmentVariable("TRACEBOX_PACKAGES_TOKEN"))
                            .orElse(providers.environmentVariable("GITHUB_TOKEN")).orNull
                    }
                }
            }
            filter { includeGroup("io.github.tracebox") }
        }
    }
}

rootProject.name = "ImageShare"

include(":app")
include(":sdk:imageshare-api")
include(":core:processing")
include(":core:io")
include(":feature:preset")
include(":benchmark:micro")
include(":benchmark:macro")
include(":samples:minimal-host")
include(":samples:picker-host")
