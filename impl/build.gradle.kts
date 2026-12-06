plugins {
  alias(libs.plugins.spring.boot) apply false
  alias(libs.plugins.spotless)
}

spotless {
  kotlinGradle {
    target("*.gradle.kts", "services/*/*.gradle.kts", "build-logic/*.gradle.kts")
    trimTrailingWhitespace()
    endWithNewline()
  }
}
