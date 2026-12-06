plugins {
  java
  id("com.diffplug.spotless")
}

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

spotless {
  java {
    target("src/**/*.java")
    googleJavaFormat()
    removeUnusedImports()
    trimTrailingWhitespace()
    endWithNewline()
    importOrder("java", "javax", "org", "com", "", "\\#")
  }
}

tasks.withType<JavaCompile>().configureEach {
  options.encoding = "UTF-8"
  options.compilerArgs.addAll(listOf("-parameters", "-Xlint:all,-processing,-serial"))
}

tasks.withType<Test>().configureEach { useJUnitPlatform() }
