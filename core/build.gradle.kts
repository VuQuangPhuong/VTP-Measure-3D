plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}
// Lõi thuần JVM: không phụ thuộc Android để kiểm thử tự động được mọi phép tính và tệp xuất.
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
dependencies {
    api(libs.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.tink.jvm)
}
tasks.test {
    maxParallelForks = 4
    testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
    systemProperty("outDir", layout.buildDirectory.dir("mau").get().asFile.path)
}
