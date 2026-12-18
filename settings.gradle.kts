pluginManagement {
    // gradlePluginPortal()이 먼저 와야 한다: org.jetbrains.kotlin.android 같은 플러그인 ID는
    // Gradle Plugin Portal(plugins.gradle.org)에 퍼블리시된 "플러그인 마커" 아티팩트로 먼저
    // 해석된다. google()/mavenCentral() 만 있으면 그 마커를 못 찾아서
    // "Plugin [id: '...'] was not found in any of the following sources: Google, MavenRepo"
    // 에러로 플러그인 해석 자체가 실패할 수 있다(특히 캐시가 비어 있는 CI 환경에서).
    repositories { gradlePluginPortal(); google(); mavenCentral() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "KeySync"
include(":app")
