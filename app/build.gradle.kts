import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// ---------- Conexión con los microservicios (backend/) ----------
// Se configura en local.properties, sin tocar código:
//   backend.host=192.168.1.50   IP del PC donde corre Docker. Por defecto 10.0.2.2 (el PC visto desde el emulador).
//                               Con un teléfono por USB también sirve localhost + "adb reverse" (ver README).
//   backend.usar=false          La app no llama al backend y la sincronización se simula.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val backendUsar = localProps.getProperty("backend.usar", "true").trim().toBoolean()
val backendHost = localProps.getProperty("backend.host", "10.0.2.2").trim()
require(Regex("^[A-Za-z0-9.-]+$").matches(backendHost)) {
    "backend.host debe ser solo una IP o un nombre de host (sin http:// ni puerto): '$backendHost'"
}

// network_security_config.xml se genera para permitir http (sin TLS) SOLO hacia el host del backend.
// Todo el resto del tráfico (por ejemplo Open-Meteo) sigue exigiendo https.
val resGenerados = layout.buildDirectory.dir("generated/res/backend").get().asFile
resGenerados.resolve("xml").apply { mkdirs() }.resolve("network_security_config.xml").writeText(
    """
    <?xml version="1.0" encoding="utf-8"?>
    <!-- Archivo generado por app/build.gradle.kts a partir de backend.host. No editar a mano. -->
    <network-security-config>
        <domain-config cleartextTrafficPermitted="true">
            ${setOf(backendHost, "10.0.2.2", "localhost").joinToString("\n            ") { "<domain includeSubdomains=\"false\">$it</domain>" }}
        </domain-config>
    </network-security-config>
    """.trimIndent() + "\n"
)

android {
    namespace = "cl.duoc.agronutri"
    compileSdk = 35

    signingConfigs {
        create("release") {
            storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
            storePassword = keystoreProps.getProperty("storePassword")
            keyAlias = keystoreProps.getProperty("keyAlias")
            keyPassword = keystoreProps.getProperty("keyPassword")
        }
    }


    defaultConfig {
        applicationId = "cl.duoc.agronutri"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        buildConfigField("boolean", "USAR_BACKEND_REAL", backendUsar.toString())
        buildConfigField("String", "BACKEND_HOST", "\"$backendHost\"")
    }

    sourceSets["main"].res.srcDir(resGenerados)

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"

            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.navigation.compose)

    // Room (almacenamiento local offline)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Retrofit (sincronización con backend Spring Boot)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    // Gson explícito: ClimaApi.kt usa @SerializedName para leer la API externa Open-Meteo.
    implementation(libs.gson)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    debugImplementation(libs.androidx.ui.tooling)
}
