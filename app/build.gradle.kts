import java.util.Properties
import java.net.URI

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

fun quotedConfig(value: String): String = "\"" + value.replace("\\", "\\\\")
    .replace("\"", "\\\"").replace("\r", "\\r").replace("\n", "\\n") + "\""

// Una versión del producto. Las revisiones de Room y del catálogo son independientes.
val accountConfig = Properties().apply {
    val file = rootProject.file("accounts.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val accountUrl = (System.getenv("KUSKAGO_ACCOUNT_API_URL") ?: accountConfig.getProperty("ACCOUNT_API_URL", "")).trim().trimEnd('/')
if (accountUrl.isNotEmpty()) {
    val uri = URI(accountUrl)
    require(uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null &&
        uri.rawQuery == null && uri.fragment == null && uri.path.isNullOrEmpty()) {
        "ACCOUNT_API_URL debe ser un origen HTTPS sin ruta, credenciales ni parametros."
    }
}

val productVersion = Properties().apply {
    rootProject.file("version.properties").inputStream().use { load(it) }
}
val productName = productVersion.getProperty("versionName").also {
    val number = "(0|[1-9][0-9]*)"
    require(it.matches(Regex("""$number\.$number\.$number(-(alpha|beta|rc)\.[1-9][0-9]*)?"""))) {
        "Versión inválida en version.properties"
    }
}
val productCode = productVersion.getProperty("versionCode").toInt().also {
    require(it in 1..2100000000) { "Código de versión de Android inválido" }
}
val requirementsRevision = productVersion.getProperty("requisitosCommit").also {
    require(it.matches(Regex("[0-9a-f]{40}"))) { "Falta el commit completo de KuskaGo-Requisitos" }
}

android {
    namespace = "pe.kuskago.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "pe.kuskago.app"
        minSdk = 26
        targetSdk = 35
        versionCode = productCode
        versionName = productName
        buildConfigField("String", "REQUISITOS_COMMIT", quotedConfig(requirementsRevision))
        buildConfigField("String", "ACCOUNT_API_URL", quotedConfig(accountUrl))

        // Clave de la IA alternativa (Gemini). Se lee de local.properties para no subirla al repositorio:
        //   GEMINI_API_KEY=tu_clave
        //   GEMINI_MODEL=gemini-3.8-flash   (opcional; también se puede cambiar dentro de la app)
        val localProps = Properties().apply {
            val f = rootProject.file("local.properties")
            if (f.exists()) f.inputStream().use { load(it) }
        }
        buildConfigField("String", "GEMINI_API_KEY", quotedConfig(""))
        buildConfigField("String", "PENSION65_URL", quotedConfig(localProps.getProperty(
            "PENSION65_URL", "https://kuskago-requisitos.pages.dev/pension65.json"
        ).trim()))
        buildConfigField("String", "GEMINI_MODEL", quotedConfig(localProps.getProperty("GEMINI_MODEL", "gemini-3.8-flash").trim()))

        // Piloto Azure. No distribuir claves de proveedores en el APK.
        buildConfigField("String", "OLLAMA_URL", quotedConfig("https://kuskaia-usil-1217.westus2.cloudapp.azure.com"))
        buildConfigField("String", "OLLAMA_MODEL", quotedConfig("qwen2.5:1.5b"))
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

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            output.outputFileName.set("KuskaGo-$productName-${variant.name}.apk")
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    // Íconos de Material (Google) en lugar de emojis
    implementation("androidx.compose.material:material-icons-extended")

    testImplementation("junit:junit:4.13.2")
    implementation("com.squareup.okhttp3:okhttp:5.3.0")

    // Base de datos local SQLite con Room
    val roomVersion = "2.6.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    // Leer el texto del DNI con la cámara (ML Kit, gratis y sin internet; el modelo va dentro de la app)
    implementation("com.google.mlkit:text-recognition:16.0.1")

    // Mapa real con OpenStreetMap (gratis, sin clave)
    implementation("org.osmdroid:osmdroid-android:6.1.20")

    debugImplementation("androidx.compose.ui:ui-tooling")
}

// No distribuir una actualizacion sin el servicio requerido por las cuentas vinculadas.
tasks.configureEach {
    if (name == "preReleaseBuild") {
        doFirst { check(accountUrl.isNotBlank()) { "Configura ACCOUNT_API_URL antes de compilar release." } }
    }
}
