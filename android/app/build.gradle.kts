import java.io.File
import java.net.URL
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Public Android runtime, pinned to the publisher's release asset digest.
// Store it locally; CodeAssist users may also put the verified AAR in app/libs.
val sherpaAar = layout.projectDirectory.file("libs/sherpa-onnx-1.12.34.aar").asFile
val sherpaSha = "9042637b206ef2dd98ea3a2fe28ffaa7e8767557848d94b5e25c268db188535b"
val sherpaBytes = 47194272L
fun verifySherpa(file: File): Boolean {
    if (!file.isFile || file.length() != sherpaBytes) return false
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
        val buf = ByteArray(65536)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            digest.update(buf, 0, n)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) } == sherpaSha
}
val prepareSherpaRuntime = tasks.register("prepareSherpaRuntime") {
    outputs.file(sherpaAar)
    outputs.upToDateWhen { verifySherpa(sherpaAar) }
    doLast {
        if (!verifySherpa(sherpaAar)) {
            sherpaAar.parentFile.mkdirs()
            val stage = File(sherpaAar.parentFile, "sherpa-onnx.download")
            try {
                val conn = URL("https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.12.34/sherpa-onnx-1.12.34.aar").openConnection()
                conn.connectTimeout = 30000
                conn.readTimeout = 30000
                conn.getInputStream().use { input ->
                    stage.outputStream().use { output ->
                        val buf = ByteArray(65536)
                        var count = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            count += n
                            check(count <= sherpaBytes)
                            output.write(buf, 0, n)
                        }
                    }
                }
                check(verifySherpa(stage)) { "Sherpa runtime checksum or size mismatch" }
                if (sherpaAar.exists()) check(sherpaAar.delete())
                check(stage.renameTo(sherpaAar))
            } finally { stage.delete() }
        }
        check(verifySherpa(sherpaAar)) { "Sherpa runtime verification failed" }
    }
}
android {
    namespace = "com.felria.assistant"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.felria.assistant"
        minSdk = 31
        targetSdk = 34
        versionCode = 46
        versionName = "0.37.0"
    }
    // Optional owner signing. Never fall back to a random release key.
    val ownerStore = System.getenv("FELRIA_KEYSTORE")
    if (!ownerStore.isNullOrBlank()) {
        val ownerSigning = signingConfigs.create("owner") {
            storeFile = File(ownerStore)
            storePassword = requireNotNull(System.getenv("FELRIA_STORE_PASSWORD"))
            keyAlias = requireNotNull(System.getenv("FELRIA_KEY_ALIAS"))
            keyPassword = requireNotNull(System.getenv("FELRIA_KEY_PASSWORD"))
        }
        buildTypes.getByName("release").signingConfig = ownerSigning
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
tasks.named("preBuild") { dependsOn(prepareSherpaRuntime) }
dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation("dev.ffmpegkit-maintained:llama-android:0.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.alphacephei:vosk-android:0.3.75")
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation(files("libs/sherpa-onnx-1.12.34.aar").builtBy(prepareSherpaRuntime))
}
