plugins {
  alias(libs.plugins.spring.boot)
  id("java-conventions")
}

dependencies {
  implementation(platform(libs.spring.boot.bom))
  implementation(libs.bundles.spring.boot.web)
  implementation(libs.spring.boot.starter.jdbc)
  implementation(libs.spring.boot.starter.flyway)
  implementation(libs.springdoc.openapi.starter.webmvc.ui)
  runtimeOnly(libs.flyway.database.postgresql)
  runtimeOnly(libs.postgresql)

  testImplementation(platform(libs.spring.boot.bom))
  testImplementation(libs.bundles.testing)
  testImplementation(libs.bundles.testcontainers)
  testRuntimeOnly(libs.junit.platform.launcher)
}

springBoot { mainClass.set("com.cdms.service.CdmsServiceApplication") }

tasks.named<org.springframework.boot.gradle.tasks.bundling.BootJar>("bootJar") {
  archiveFileName.set("app.jar")
}

tasks.named<Jar>("jar") { enabled = false }
