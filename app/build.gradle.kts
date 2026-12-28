import com.google.protobuf.gradle.id

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.protobuf)
    // Capturas de pantalla de Compose en la JVM (sin emulador): gradle recordPaparazziDebug
    alias(libs.plugins.paparazzi)
}

// APK de cobro (docs/cobro.md): la cobradora elige el periodo (TAXI PLUS cobra
// de sábado a viernes), ve la lista por móvil-clave, cobra, imprime el recibo
// en una impresora de tickets Bluetooth (opcional) y suspende a quien no paga.
// Sin mapas ni GPS.
android {
    namespace = "mx.pixel.yallegue.cobro"
    compileSdk = 35

    defaultConfig {
        applicationId = "mx.pixel.yallegue.cobro"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "2.0.0"

        val brandColor = (project.findProperty("brandColor") as String?) ?: "#e6000b"
        require(Regex("^#[0-9a-fA-F]{6}$").matches(brandColor)) { "brandColor: «$brandColor» no es #rrggbb" }
        buildConfigField("String", "BRAND_COLOR", "\"$brandColor\"")
        // Nombre en el encabezado del recibo impreso.
        val brandName = (project.findProperty("brandName") as String?) ?: "TAXI PLUS Coatepec"
        buildConfigField("String", "BRAND_NAME", "\"${brandName.replace("\"", "")}\"")
        resValue("color", "ic_launcher_bg", brandColor)
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/INDEX.LIST",
                "META-INF/io.netty.versions.properties",
                "META-INF/*.kotlin_module",
            )
        }
    }
}

protobuf {
    protoc { artifact = "com.google.protobuf:protoc:${libs.versions.protobuf.get()}" }
    plugins {
        id("grpc") { artifact = "io.grpc:protoc-gen-grpc-java:${libs.versions.grpc.get()}" }
        id("grpckt") { artifact = "io.grpc:protoc-gen-grpc-kotlin:${libs.versions.grpcKotlin.get()}:jdk8@jar" }
    }
    generateProtoTasks {
        all().forEach { task ->
            task.builtins {
                id("java") { option("lite") }
                id("kotlin") { option("lite") }
            }
            task.plugins {
                id("grpc") { option("lite") }
                id("grpckt") { option("lite") }
            }
        }
    }
}

dependencies {
    testImplementation(libs.junit)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.datastore.preferences)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.grpc.okhttp)
    implementation(libs.grpc.protobuf.lite)
    implementation(libs.grpc.stub)
    implementation(libs.grpc.kotlin.stub)
    implementation(libs.protobuf.kotlin.lite)
    compileOnly(libs.javax.annotation.api)
}
