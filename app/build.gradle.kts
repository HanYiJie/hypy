import com.android.build.gradle.internal.api.BaseVariantOutputImpl
import java.security.MessageDigest
import java.util.Base64
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

apply(from = "build-logic/tasks-native.gradle.kts")
apply(from = "build-logic/tasks-source-patches.gradle.kts")
apply(from = "build-logic/tasks-bundled-models.gradle.kts")
apply(from = "build-logic/tasks-builtin-sync.gradle.kts")
apply(from = "build-logic/tasks-plugin-dev.gradle.kts")
apply(from = "build-logic/tasks-japanese.gradle.kts")
apply(from = "build-logic/tasks-chinese.gradle.kts")
apply(from = "build-logic/tasks-word-association.gradle.kts")
apply(from = "build-logic/tasks-stroke.gradle.kts")
apply(from = "build-logic/tasks-cangjie.gradle.kts")
apply(from = "build-logic/tasks-char-coverage.gradle.kts")
apply(from = "build-logic/tasks-t9-grammar.gradle.kts")
apply(from = "build-logic/tasks-rime-manifest.gradle.kts")

// 纯离线自用：九键/14键+整句+中文手写+外语词表+日语词库引擎+通讯录+打字统计；
// 无语音/OCR/翻译/同步/形码注音/公式释义/日语手写/在线市场。

// 安装包里只带每个插件目录里写的当前版本（G9b）；旧版本还在 store/plugins/packages 里给商店下载，不进 APK。
val preparePluginMarket by tasks.registering {
    val store = rootProject.file("store/plugins")
    val index = store.resolve("index.yaml")
    val contactsDir = rootProject.file("plugins/contacts")
    val outRoot = layout.buildDirectory.dir("generated/plugin-market-assets")
    inputs.file(index)
    inputs.dir(contactsDir)
    outputs.dir(outRoot)
    doLast {
        val dest = outRoot.get().asFile.resolve("plugin-market")
        dest.deleteRecursively()
        dest.mkdirs()
        val pkgDir = dest.resolve("packages").also { it.mkdirs() }
            // 商店源里没有通讯录 xipk：从 plugins/contacts 现场打包，只保留这一项。
            val manifest = contactsDir.resolve("manifest.yaml").readText()
            val version = Regex("""(?m)^version:\s*(\S+)""").find(manifest)?.groupValues?.get(1)
                ?: error("contacts plugin missing version")
            val pkgName = "contacts-$version.xipk"
            val pkg = pkgDir.resolve(pkgName)
            ZipOutputStream(pkg.outputStream()).use { zip ->
                contactsDir.walkTopDown().filter { it.isFile }.forEach { file ->
                    val entry = ZipEntry(file.relativeTo(contactsDir).invariantSeparatorsPath)
                    zip.putNextEntry(entry)
                    file.inputStream().use { input -> input.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            val hash = sha256Of(pkg)
            dest.resolve("index.yaml").writeText(
                buildString {
                    appendLine("index_version: 1")
                    appendLine("plugins:")
                    appendLine("- id: com.kingzcheung.xime.plugin.contacts")
                    appendLine("  name: 通讯录")
                    appendLine("  description: 打联系人名字的拼音，候选里出这个名字。只读姓名，不联网。")
                    appendLine("  pluginType: tool")
                    appendLine("  appVersion: '>=1.16.0'")
                    appendLine("  currentVersion: $version")
                    appendLine("  versions:")
                    appendLine("  - version: $version")
                    appendLine("    downloadUrl:")
                    appendLine("    - url: asset://plugin-market/packages/$pkgName")
                    appendLine("      sha256: $hash")
                },
                Charsets.UTF_8,
            )
    }
}

/** index.yaml 里每个插件 currentVersion 对应的包文件名（packages/ 下）。 */
fun currentPluginPackages(index: String): List<String> =
    index.split(Regex("""(?m)^- id: """)).drop(1).mapNotNull { block ->
        val current = Regex("""(?m)^\s*currentVersion:\s*'?([^'\s]+)'?""").find(block)?.groupValues?.get(1) ?: return@mapNotNull null
        Regex("""packages/([^/\s]+\.xipk)""").findAll(block).map { it.groupValues[1] }
            .firstOrNull { it.endsWith("-$current.xipk") }
    }

fun sha256Of(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
    }
    return digest.digest().joinToString("") { b -> "%02x".format(b) }
}
tasks.named("preBuild").configure { dependsOn(preparePluginMarket) }

// 关于 › 更新内容：发 Release 用的 docs/<x.y.z>.md 一起打进安装包，看说明不联网。
val prepareReleaseNotes by tasks.registering(Sync::class) {
    from(rootProject.file("docs")) {
        include("*.md")
        eachFile { if (!name.matches(Regex("""\d+\.\d+\.\d+\.md"""))) exclude() }
        into("release-notes")
    }
    includeEmptyDirs = false
    into(layout.buildDirectory.dir("generated/release-notes-assets"))
}
tasks.named("preBuild").configure { dependsOn(prepareReleaseNotes) }

// 获取 Git 提交哈希
fun getGitHash(): String {
    return try {
        val process = ProcessBuilder("git", "rev-parse", "--short", "HEAD")
            .directory(rootDir)
            .start()
        process.inputStream.bufferedReader().readText().trim()
    } catch (e: Exception) {
        "unknown"
    }
}

// 获取构建时间已移除：构建时刻会写入 BuildConfig 进而进入 classes.dex，
// 破坏 F-Droid 可复现构建（不同环境构建时间不同导致产物不一致）。

// 加载签名配置
val keystorePropertiesFile = rootProject.file("app/keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(keystorePropertiesFile.inputStream())
}

android {
    namespace = "com.kingzcheung.xime"
    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/plugin-market-assets").get().asFile)
    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/release-notes-assets").get().asFile)
    val bundleModelAssets = providers.gradleProperty("bundleModels").orNull == "true" ||
        !providers.gradleProperty("bundledModelIds").orNull.isNullOrBlank()
    if (bundleModelAssets) {
        sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/bundled-model-assets").get().asFile)
    }
    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/japanese-azookey-assets").get().asFile)
    // libCyAzooKey.so per ABI (tasks-japanese.gradle.kts), loaded by the Japanese Rime translator.
    sourceSets.getByName("main").jniLibs.srcDir(layout.buildDirectory.dir("generated/azookey-jniLibs").get().asFile)
    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/chinese-assets").get().asFile)
    // association/dict-words-v1.gz (tasks-word-association.gradle.kts): what follows a whole word, for the association bar.
    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/word-association-assets").get().asFile)
    // 纯离线裁剪：不带仓颉/笔画生成码表
    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/rime-manifest").get().asFile)
    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/builtin-sync-assets").get().asFile)
    compileSdk = libs.versions.androidCompileSdk.get().toInt()

    // JVM 单测中未 mock 的 Android 框架方法（如 android.util.Log）返回默认值而非抛异常，
    // 使服务层状态机（如语音收尾流程）可直接实例化测试
    testOptions {
        unitTests.isReturnDefaultValues = true
        // Robolectric 渲染测试（如候选栏两端按钮对比图）需要真实资源与 assets。
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.maxHeapSize = "2g"
            it.forkEvery = 80L
        }
    }

    defaultConfig {
        // 安装身份（对外）与源码 namespace（内部）分离：
        // applicationId 使用 HyPy 包名，namespace 保留 com.kingzcheung.xime，
        // 以便继续跟踪上游、避免大规模移动源码目录。
        applicationId = "com.hypy.ime"
        minSdk = libs.versions.androidMinSdk.get().toInt()
        targetSdk = libs.versions.androidTargetSdk.get().toInt()
        // HyPy 自用版从 1.0.0 起独立编号（与上游 CyIME 版本号脱钩）。
        versionCode = 10000
        versionName = "1.0.0"


        // Isolated Compose rendering on a local x86 emulator; ordinary device tests keep the full app.
        testInstrumentationRunner = if (providers.gradleProperty("uiRenderingOnly").orNull == "true")
            "com.kingzcheung.xime.ui.UiRenderingTestRunner" else "androidx.test.runner.AndroidJUnitRunner"

        // NDK 配置
        // 构建信息
        buildConfigField("String", "GIT_HASH", "\"${getGitHash()}\"")
        // 精简版也当作「带模型」：内置手写/日语资源，向导不强制再下整句模型时走 bundled 分支需另配 t9 文件。
        buildConfigField("boolean", "BUNDLED_MODELS", (providers.gradleProperty("bundleModels").orNull == "true").toString())
        // The elder package (elder-pack-spec.md); other bundled-model builds such as the friend package keep normal behaviour.
        buildConfigField("boolean", "ELDER", (providers.gradleProperty("elderEdition").orNull == "true").toString())
        // Developer-only features (handwriting training / capture): only the packager's 装到我的设备 preset (-PdevTools=true)
        // and debug builds show them; public, elder and friend packages never do.
        buildConfigField("boolean", "DEV_TOOLS", (providers.gradleProperty("devTools").orNull == "true").toString())
        // The same preset lets `adb shell simpleperf` sample the app (tools/ime_lab/cpu_profile.py: where the CPU goes,
        // by thread and function). Every other package keeps the platform default: not profileable from the shell.
        manifestPlaceholders["profileableByShell"] = (providers.gradleProperty("devTools").orNull == "true").toString()
    }

    signingConfigs {
        create("release") {
            if (keystorePropertiesFile.exists()) {
                // 优先使用 storeFile（已存在的 keystore 文件）；否则解码 keyBase64。
                // keyBase64 方式用于 CI/F-Droid 从 secrets 注入签名。
                val storeFileProp = keystoreProperties.getProperty("storeFile")?.let { file(it) }
                storeFile = if (storeFileProp != null && storeFileProp.exists()) {
                    storeFileProp
                } else {
                    keystoreProperties.getProperty("keyBase64")?.let { keyBase64 ->
                        val ks = File(layout.buildDirectory.get().asFile, "release-keystore.jks")
                        ks.writeBytes(Base64.getDecoder().decode(keyBase64.replace("\n", "").trim()))
                        ks
                    }
                }
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
            // minSdk 28 时 AGP 默认只签 v2；vivo OriginOS 安装器只认 META-INF 里的 v1（JAR）证书，
            // 缺了就报「安装包缺乏开发者证书」并拒绝安装。同一把密钥补签 v1，不影响已装用户覆盖升级。
            enableV1Signing = true
            enableV2Signing = true
        }
    }

    buildTypes {
        debug {
            // 本地有正式密钥时沿用它，debug/release 都能覆盖原应用，避免卸载丢数据。
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // 只在本地有 keystore.properties 时才使用签名配置
            // GitHub Actions 使用自己的签名方式
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        // 离线构建类型：initWith(release)，由 src/offline 的 manifest 叠加层移除 INTERNET 权限。
        // 产物（assembleOffline）供高敏感环境使用：系统层面禁止一切联网，模型/词库下载、
        // 扩展商店、检查更新、在线语音、样本贡献、剪贴板同步在该构建中均不可用，
        // 需配合完整版离线模型内置包。现有 assembleDebug/assembleRelease 任务不受影响。
        create("offline") {
            initWith(getByName("release"))
            // :plugin-core 等 library 模块只有 debug/release，offline 变体回落到 release。
            matchingFallbacks += listOf("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
            freeCompilerArgs.add("-Xunused")
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true
    }

    // NDK 构建配置
    externalNativeBuild {
        cmake {
            path = file("src/main/jni/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    // 打包配置
    packaging {
        dex {
            // minSdk 28 默认将 classes*.dex 不压缩存入 APK（约 16.3 MiB），开启压缩后轻量版与完整版均立减约 10–11 MB。
            useLegacyPackaging = true
        }
        jniLibs {
            useLegacyPackaging = true
            // tasks-native.gradle.kts extracts onnxruntime for C++ Rime/T9.
            pickFirsts.add("**/libonnxruntime.so")
            pickFirsts.add("**/libc++_shared.so")
        }
        resources {
            // 剔除未使用的 Apache Commons Beider-Morse 语音规则表与协程调试元数据。
            excludes += setOf(
                "org/apache/commons/codec/language/bm/**",
                "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json",
            )
        }
    }
    // 九键长句重排已停用（t9_pinyin.schema.yaml），两种包都不再带这个模型；源文件只留给电脑回放对照。
    androidResources.ignoreAssetsPatterns.add("t9_sentence.onnx")
    // 纯离线：永不带日语手写模板；仓颉/注音/笔画方案文件不进包。
    listOf(
        "kana_default_strokes.json", "kana_default_och.bin", "kana_default_och.json",
        "japanese_kanji_strokes.json", "japanese_kanji_och.bin", "japanese_kanji_och.json",
        "cyime_cangjie.schema.yaml", "cyime_cangjie.dict.yaml",
        "cyime_quick.schema.yaml", "cyime_quick.dict.yaml",
        "cyime_zhuyin.schema.yaml",
        "stroke.schema.yaml", "stroke.dict.yaml", "stroke_phrase.dict.yaml",
    ).forEach { androidResources.ignoreAssetsPatterns.add(it) }
    val bundleModels = providers.gradleProperty("bundleModels").orNull == "true"
    // 日语词库/引擎改为离线语言包导入，APK 始终不带。
    androidResources.ignoreAssetsPatterns.add("<dir>azookey")
    packaging.jniLibs.excludes.add("**/libCyAzooKey.so")
    // 生僻字：bundleModels 时随 handwriting assets 内置。
    if (!bundleModels) {
        listOf("hanzi_rare_och.bin", "hanzi_rare_och.json").forEach {
            androidResources.ignoreAssetsPatterns.add(it)
        }
    }
    // The elder package carries no Japanese dictionaries and no letter-language (Spanish, German…) schemas (elder-pack-spec.md).
    if (providers.gradleProperty("elderEdition").orNull == "true") {
        listOf("<dir>rime_japanese", "<dir>azookey", "<dir>rime_letters").forEach { androidResources.ignoreAssetsPatterns.add(it) }
        packaging.jniLibs.excludes.add("**/libCyAzooKey.so")
    }
    ndkVersion = "29.0.14206865"

    // F-Droid 一致性验证：不在 APK 中写入依赖元数据（Dependency metadata 签名块）。
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    // 测试 classpath 包含 main assets，使 T9Decoder() 无参构造可加载 pinyin_lm.bin
    sourceSets {
        getByName("test") {
            resources.srcDirs("src/main/assets")
        }
    }
    lint {
        checkReleaseBuilds = false
        checkGeneratedSources = false
        abortOnError = false
        checkDependencies = true
    }

    // 分架构打包
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a")
            isUniversalApk = false
        }
    }
}

android.applicationVariants.all {
    val appName = "HyPy"
    outputs.all {
        val abi = filters.find { it.filterType.toString() == "ABI" }?.identifier ?: "universal"
        val buildLabel = if (buildType.name == "debug") "-debug" else ""
        val edition = when {
            providers.gradleProperty("bundleModels").orNull == "true" -> "-full"
            else -> ""
        }
        (this as BaseVariantOutputImpl).outputFileName = "$appName-$versionName$edition$buildLabel-$abi.apk"
    }
}

// Nightly 构建通过 androidComponents API 覆盖 versionCode/versionName
androidComponents {
    onVariants { variant ->
        val vc = project.findProperty("versionCode")?.toString()?.toIntOrNull()
        val vn = project.findProperty("versionName")?.toString()
        if (vc != null && vn != null) {
            variant.outputs.forEach { output ->
                output.versionCode.set(vc)
                output.versionName.set(vn)
            }
        }
    }
}
dependencies {
    implementation(project(":plugin-core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)

    // Kotlin stdlib - CRITICAL for plugin compatibility
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.4.20")
    implementation(libs.kotlinx.coroutines.core)

    // Jetpack Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.activity.compose)

    // Material Icons
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.material.icons.extended)

    // Navigation
    implementation(libs.androidx.navigation.compose)

    // Lifecycle
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // SavedState
    implementation(libs.androidx.savedstate)

    // Coil (Image Loading)
    implementation(libs.coil)

    // OkHttp for WebSocket and model download
    implementation("com.squareup.okhttp3:okhttp:5.4.0")
    // okhttp-sse for SSE stream parsing (plugin streaming API)
    implementation("com.squareup.okhttp3:okhttp-sse:5.4.0")
    // Apache Commons Compress for tar.bz2 extraction
    implementation("org.apache.commons:commons-compress:1.28.0")

    // Kaml for YAML parsing
    implementation(libs.kaml)

    // Autofill inline suggestions (API 30+)
    implementation(libs.androidx.autofill)
    // 折叠屏：分体两半居中在折痕两边、半折时键盘铺满下半屏（KeyboardFoldWatcher）。
    implementation(libs.androidx.window)

    // exp4j for calculator expression evaluation
    implementation(libs.exp4j)

    // ZXing for QR code generation
    implementation("com.google.zxing:core:3.5.4")
    // 手写 ONNX（Java ORT）；C++ Rime/T9 另走 tasks-native 的 so。
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.28.0")

    implementation(libs.kotlinx.serialization.json)

    // Room 3.0 (SQLite)
    implementation(libs.androidx.room3.runtime)
    ksp(libs.androidx.room3.compiler)

    // Sora Code Editor for YAML viewing/editing
    implementation(platform("io.github.rosemoe:editor-bom:0.24.6"))
    implementation("io.github.rosemoe:editor")
    implementation("io.github.rosemoe:language-textmate")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")

    debugImplementation(libs.androidx.compose.ui.tooling)
    // Compose 仪器测试需要一个独立宿主 Activity，仅加入 debug 变体。
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.core)
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("org.mockito:mockito-core:5.25.0")
    testImplementation("org.mockito.kotlin:mockito-kotlin:6.3.0")
    // JVM 单测使用真实 org.json 实现（android.jar 内为抛异常的 stub）
    testImplementation("org.json:json:20240303")
    // 在电脑上用真实 Compose 代码渲染界面截图（Robolectric 原生绘制），不用模拟器。
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation(libs.androidx.junit)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.concurrent:concurrent-futures:1.2.0")
}

// Align concurrent-futures version: espresso 3.7.0 requires 1.2.0
dependencies {
    constraints {
        implementation("androidx.concurrent:concurrent-futures:1.2.0") {
            because("test dependencies (espresso 3.7.0) require 1.2.0")
        }
    }
}
