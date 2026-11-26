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
        val takUser = System.getenv("ARTIFACTORY_USER")?.takeIf(String::isNotBlank)
        val takPassword = System.getenv("ARTIFACTORY_PASSWORD")?.takeIf(String::isNotBlank)
        require((takUser == null) == (takPassword == null)) {
            "Both ARTIFACTORY_USER and ARTIFACTORY_PASSWORD are required"
        }
        if (takUser != null && takPassword != null) {
            maven {
                name = "takArtifactory"
                url = uri("https://artifacts.tak.gov/artifactory/maven-release")
                credentials {
                    username = takUser
                    password = takPassword
                }
                content { includeGroup("org.robolectric") }
            }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "weartak-plugin-handler"
include(":app")
