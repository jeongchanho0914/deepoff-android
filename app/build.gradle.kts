plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    id("com.google.gms.google-services")
}

android {
    namespace = "pony.tothemoon.focusguard"
    compileSdk = 35

    defaultConfig {
        applicationId = "pony.tothemoon.focusguard"
        minSdk = 28
        targetSdk = 35
        versionCode = 64004
        versionName = "6.4.4-pro"

        // 전용 Private DeepOff OTA 릴리즈 채널 (신규 버전 배포 시 폰 연결 없이 앱 내 즉시 업데이트)
        buildConfigField("String", "UPDATE_MANIFEST_URL", "\"https://api.github.com/repos/jeongchanho0914/deepoff-releases/releases/latest\"")
        // deepoff-releases 전용 Contents: Read-only Fine-Grained Token (만료: 2027-11-28)
        buildConfigField("String", "UPDATE_GITHUB_TOKEN", "\"${System.getenv("UPDATE_GITHUB_TOKEN") ?: ""}\"")
        // 무음 사용자 피드백 수집 웹훅 (선택적 원격 수집용, 로컬 files/feedback/user_feedback.jsonl은 항상 자동 저장)
        buildConfigField("String", "FEEDBACK_WEBHOOK_URL", "\"\"")
        // 설정 '이 앱 공유하기' 클릭 시 복사되는 Google Drive 다운로드 링크 (링크 보유자 전용, 비공개 저장)
        buildConfigField("String", "SHARE_DOWNLOAD_URL", "\"https://drive.google.com/file/d/1O-mhEdlRD2dmbJVO5p3sUCIRzl0El5Kr/view?usp=sharing\"")
        // DeepOff 6자리 이메일 인증코드 발송용 Google Apps Script 웹앱 URL
        buildConfigField("String", "EMAIL_OTP_ENDPOINT", "\"https://script.google.com/macros/s/AKfycbwS6I4eyrCYJwtZkGrIS_Q_dm14jLU3xTa0BB2TfVHGNO4Sqp9lKQkrbbjt9DIZzwIY/exec\"")
        buildConfigField("String", "EMAIL_OTP_SECRET", "\"${System.getenv("EMAIL_OTP_SECRET") ?: ""}\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.startup.runtime)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    // Firebase Auth + Firestore (Google 로그인 · 이메일 가입 · 친구 리더보드)
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth-ktx")
    implementation("com.google.firebase:firebase-firestore-ktx")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    // Shizuku SDK (1회 연동으로 WRITE_SECURE_SETTINGS 영구 부여 -> 진짜 시스템 흑백/저채도 모드)
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")

    // QR Code 생성 및 스캔 (친구 추가 QR)
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")

    testImplementation(libs.junit)
}
