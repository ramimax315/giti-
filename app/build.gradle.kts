plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.giti.assistant"
    compileSdk = 35
    defaultConfig { applicationId = "com.giti.assistant"; minSdk = 26; targetSdk = 35; versionCode = 12; versionName = "0.12.0" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
dependencies {
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.18.1")
    implementation("com.github.msnilsen:openwakeword-android:0.1.0")
}
