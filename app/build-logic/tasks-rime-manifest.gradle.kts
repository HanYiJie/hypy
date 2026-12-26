import java.security.MessageDigest

val manifestOutput = layout.buildDirectory.dir("generated/rime-manifest")
// HyPy 纯离线：不把仓颉/笔画生成目录写进清单（APK 已 ignore 这些文件；写进清单会导致首次准备反复 FileNotFound）。
val roots = listOf(
    "rime_ice" to layout.buildDirectory.dir("generated/chinese-assets/rime_ice").get().asFile,
    "rime_chinese" to file("src/main/assets/rime_chinese"),
    "rime_japanese" to file("src/main/assets/rime_japanese"),
    "rime_letters" to file("src/main/assets/rime_letters"),
)
// 与 app/build.gradle.kts androidResources.ignoreAssetsPatterns 对齐：清单不得列出装不进包的文件。
val ignoredNames = setOf(
    "t9_sentence.onnx",
    "cyime_cangjie.schema.yaml", "cyime_cangjie.dict.yaml",
    "cyime_quick.schema.yaml", "cyime_quick.dict.yaml",
    "cyime_zhuyin.schema.yaml", "cyime_zhuyin_phrase.dict.yaml",
    "stroke.schema.yaml", "stroke.dict.yaml", "stroke_phrase.dict.yaml", "stroke_phrase.schema.yaml",
)
// 长辈包 / HyPy 纯离线：不带日语与字母外语资源，清单也不列；不依赖会联网的 prepareJapaneseDictionaries。
val elder = providers.gradleProperty("elderEdition").orNull == "true"
val skipForeignAssets = true // HyPy 自用裁剪：与 OFFLINE_MODE 一致，始终跳过日语/字母外语资产
val prepareRimeManifest by tasks.registering {
    dependsOn("prepareChineseDictionaries")
    inputs.property("elder", elder)
    inputs.property("skipForeignAssets", skipForeignAssets)
    inputs.files(roots.map { it.second })
    outputs.dir(manifestOutput)
    doLast {
        val entries = sortedMapOf<String, String>()
        val skipForeign = skipForeignAssets || elder
        for ((assetRoot, root) in roots) if (!(skipForeign && assetRoot in setOf("rime_japanese", "rime_letters"))) root.walkTopDown().filter { it.isFile }.forEach { source ->
            val relative = source.relativeTo(root).invariantSeparatorsPath
            val baseName = relative.substringAfterLast('/')
            if (baseName in ignoredNames) return@forEach
            if (relative.endsWith(".md") || relative.startsWith("LICENSE") || relative.endsWith(".custom.yaml")) return@forEach
            // Optional layouts are installed only when missing; a user's edited schema stays theirs.
            if (assetRoot == "rime_ice" && relative in setOf("pinyin_qwjrtk.schema.yaml", "pinyin_cyletix10.schema.yaml", "pinyin_colemak.schema.yaml", "pinyin_typewise.schema.yaml")) return@forEach
            val target = if (assetRoot == "rime_japanese" && relative.endsWith(".lua")) "lua/$relative" else relative
            val digest = MessageDigest.getInstance("SHA-256")
            source.inputStream().use { input ->
                val buffer = ByteArray(65536)
                while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            entries[target] = "$hash\t${source.length()}\t$assetRoot/$relative\t$target"
        }
        val output = manifestOutput.get().asFile.apply { mkdirs() }
        File(output, "rime-bundled-manifest.tsv").writeText(entries.values.joinToString("\n", postfix = "\n"))
    }
}
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(prepareRimeManifest) }
