pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://maven.aliyun.com/repository/google") {
            content { 
                includeGroupByRegex("androidx\\..*")
                excludeGroupByRegex("androidx\\.compose\\..*")
            }
        }
    }
}
rootProject.name = "Amalor"
include(":app")
