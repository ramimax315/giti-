plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.giti.assistant"
    compileSdk = 35
    defaultConfig { applicationId = "com.giti.assistant"; minSdk = 26; targetSdk = 35; versionCode = 5; versionName = "0.5.0" }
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
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.20.0")
}
