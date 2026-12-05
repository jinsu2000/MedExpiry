plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.kapt")
}

android {
    namespace = "com.example.medexpiry"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.medexpiry"
        minSdk = 26
        targetSdk = 34
        versionCode = 13
        // 1.3.8：WCAG 收尾——去掉位置指路（1.3.3）、5 秒后停掉循环动画（2.2.2）、章节标题加 heading 语义（1.3.1/2.4.6）、表单加 imePadding（2.4.11 防护）
        versionName = "1.3.8"
        vectorDrawables { useSupportLibrary = true }
        // 仪器化测试（模拟器/真机）：用于自动跑 UI 冒烟测试
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // PaddleLite 的预编译库仅提供 ARM 版本，限制 ABI 避免 x86 缺库导致安装失败
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures { compose = true }
    // Compose 编译器版本独立于 Kotlin：Kotlin 1.9.24 对应 Compose compiler 1.5.14
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }

    sourceSets {
        // 把导出的 schema 作为 androidTest 的 assets，迁移测试才能读到 2.json
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kapt {
    arguments {
        // Room 导出 schema 到 app/schemas：迁移是否覆盖了所有列，靠它核对
        arg("room.schemaLocation", "$projectDir/schemas")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.2")
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("com.google.accompanist:accompanist-permissions:0.34.0")

    // CameraX
    implementation("androidx.camera:camera-core:1.3.4")
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")
    implementation("androidx.camera:camera-view:1.3.4")

    // OCR：Google ML Kit（独立版 v2，中文识别模块，端侧离线、默认可用）
    implementation("com.google.mlkit:text-recognition-chinese:16.0.1")

    // OCR 备选：PaddleOCR（真实推理库，已把 PaddlePredictor.jar 放入 app/libs）。
    // 启用需在 app/src/main/assets 放入模型/字典（见根目录 download_paddle_models 脚本），
    // 并在“设置”中将 OCR 引擎切到 PaddleOCR。
    implementation(files("libs/PaddlePredictor.jar"))

    // Room
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    kapt("androidx.room:room-compiler:2.6.1")

    // WorkManager（过期提醒）
    implementation("androidx.work:work-runtime-ktx:2.9.0")

    // DataStore（设置项）
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // 单元测试（JVM，验证日期解析等纯逻辑）
    testImplementation("junit:junit:4.13.2")

    // 仪器化测试（androidTest，跑在模拟器/真机上）
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.06.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.1")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.room:room-testing:2.6.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
