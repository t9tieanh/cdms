plugins {
  alias(libs.plugins.spring.boot)
  id("java-conventions")
}

dependencies {
  implementation(platform(libs.spring.boot.bom))
  implementation(libs.bundles.spring.boot.web)
  implementation(libs.springdoc.openapi.starter.webmvc.ui)
  implementation(libs.datafaker)

  testImplementation(platform(libs.spring.boot.bom))
  testImplementation(libs.bundles.testing)
  testRuntimeOnly(libs.junit.platform.launcher)
}

springBoot { mainClass.set("com.cdms.emulator.VietfulEmulatorApplication") }

tasks.named<org.springframework.boot.gradle.tasks.bundling.BootJar>("bootJar") {
  archiveFileName.set("app.jar")
}

tasks.named<Jar>("jar") { enabled = false }
