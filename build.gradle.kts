// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    // 使うKotlinのバージョンに対応したKSPバージョンを指定（例: Kotlin 2.0.21 なら 2.0.21-1.0.25 などの系統）
    id("com.google.devtools.ksp") version "2.3.14" apply false
}