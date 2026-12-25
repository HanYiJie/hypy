package com.kingzcheung.xime.model

/** Versioned local catalog: downloads go directly to model publishers, without a market request. */
object BuiltinModelCatalog {
    private const val RELEASE = "https://github.com/Cyletix/CyIME/releases/download/models/"
    /** 手写生僻字模板、日语手写模板（assets/handwriting 里的几份大文件）。轻量版不带，和手写模型、开日语时一起下载（handwriting/HandwritingAssets.kt）。 */
    const val HANDWRITING_RARE = "handwriting-rare"
    const val JAPANESE_HANDWRITING = "japanese-handwriting"
    /** 日语词库（azooKey 词典 zip）和日语转换引擎（libCyAzooKey.so）。轻量版不带，在「语言与方案」打开日语时下载（settings/JapanesePack.kt）。 */
    const val JAPANESE_DICTIONARY = "japanese-dictionary"
    const val JAPANESE_ENGINE = "japanese-engine"

    val models = CandidateModelCatalog.models + listOf(
        ModelInfo("ochwpro", "手写模型", "本地手写识别模型。", ModelCategory.HANDWRITING,
            // v1.1、v1.2：在 v1.0 上用用户贡献的手写样本微调（只改贡献题里常用字的输出层：v1.1 3 人 100 字，v1.2 45 人 180 字），
            // 字表不变。最新的放第一个。
            versions = listOf(ModelVersion(version = "v1.2", size = "6.7 MB",
                files = listOf(
                    ModelFile("ochwpro.onnx", "https://www.modelscope.cn/models/Cyletix/cyime-model/resolve/master/ochwpro-v1.2-ochwpro.onnx", "8a6095f9ccd222fa391d4e98e2795f478d3d88daaa62d4844677fac18c7acb02", 7001270L, mirrors = listOf(RELEASE + "ochwpro-v1.2-ochwpro.onnx")),
                    ModelFile("char_index.json", "https://www.modelscope.cn/models/bikeand/ochwpro/resolve/master/char_index.json", "171cf2ac23731428ac9dd28f64be82dece5f66a0ca3d674ffb3b567b51532176", 51317L, mirrors = listOf(RELEASE + "ochwpro-v1.0-char_index.json")),
                )),
                ModelVersion(version = "v1.1", size = "6.7 MB",
                files = listOf(
                    ModelFile("ochwpro.onnx", "https://www.modelscope.cn/models/Cyletix/cyime-model/resolve/master/ochwpro-v1.1-ochwpro.onnx", "d625e6b6fa0dc39499bc15a8ac960249fcea9e71e34334522d32524557d1136d", 7001270L, mirrors = listOf(RELEASE + "ochwpro-v1.1-ochwpro.onnx")),
                    ModelFile("char_index.json", "https://www.modelscope.cn/models/bikeand/ochwpro/resolve/master/char_index.json", "171cf2ac23731428ac9dd28f64be82dece5f66a0ca3d674ffb3b567b51532176", 51317L, mirrors = listOf(RELEASE + "ochwpro-v1.0-char_index.json")),
                )),
                ModelVersion(version = "v1.0", size = "6.7 MB",
                files = listOf(
                    ModelFile("ochwpro.onnx", "https://www.modelscope.cn/models/bikeand/ochwpro/resolve/master/ochwpro.onnx", "eb04d62a314c7d7bac4e34d6ce0c24137474d30ff94b929115a621385420ce13", 7001270L, mirrors = listOf(RELEASE + "ochwpro-v1.0-ochwpro.onnx")),
                    ModelFile("char_index.json", "https://www.modelscope.cn/models/bikeand/ochwpro/resolve/master/char_index.json", "171cf2ac23731428ac9dd28f64be82dece5f66a0ca3d674ffb3b567b51532176", 51317L, mirrors = listOf(RELEASE + "ochwpro-v1.0-char_index.json")),
                )))),
        // 手写生僻字模板、日语手写模板：app/src/main/assets/handwriting 里的原文件（scripts/packs/make_packs.py 打包，
        // 换了文件重跑它并改这里，HandwritingPackCatalogTest 对得上才过）。轻量版不带，完整版、离线包仍在安装包里。
        // 手写生僻字：纯离线随 assets/handwriting 内置（bundleModels 时不 ignore）。
        ModelInfo(HANDWRITING_RARE, "手写生僻字", "手写认生僻字用。本离线版已内置。", ModelCategory.OTHER,
            versions = listOf(ModelVersion(version = "c2f28f4e", size = "3.8 MB",
                archiveUrl = RELEASE + "handwriting-rare-c2f28f4e.tar.bz2", sha256 = "c2f28f4eefede9b70f844d2db84083b26ddbd76e9ec3f85525d559e98826438d",
                archiveMirrors = listOf(DownloadMirrors.CYIME_MODELSCOPE + "handwriting-rare-c2f28f4e.tar.bz2"),
                files = listOf(
                    ModelFile("hanzi_rare_och.bin", "", "b901f5d89eedcd6614adb606a08926af2c035281e384964376e79595ac6dc26c", 4797590L),
                    ModelFile("hanzi_rare_och.json", "", "f31e0a2396092aea18d0440f5911d8cce2e64cdbbb13f44c94dd74e221f2356b", 60370L),
                )))),
        // 日语词库目录项保留：纯离线从 assets/azookey 解包，不再提供下载。
        ModelInfo(JAPANESE_DICTIONARY, "日语词库", "日语转换用的 azooKey 词库。本离线版已内置。", ModelCategory.LANGUAGE,
            versions = listOf(ModelVersion(version = "7776faa0", size = "18.3 MB",
                files = listOf(
                    ModelFile("dictionary.zip", RELEASE + "japanese-dictionary-7776faa0.zip", "0fd3bb8689ee4fde6519d0d12ad4fbc7e000d112be566ddae80499c6cbc7c486", 19213569L,
                        mirrors = listOf(DownloadMirrors.CYIME_MODELSCOPE + "japanese-dictionary-7776faa0.zip")),
                )))),
        // 外语补全：tools/wordlists 随包（prepare-bundled-models 本地拷贝）。
        ModelInfo("words-es", "西班牙语补全词表", "西班牙语键盘的单词补全。本离线版已内置。", ModelCategory.LANGUAGE,
            versions = listOf(ModelVersion(version = "v1", size = "0.37 MB",
                files = listOf(ModelFile("cyime-words-es-v1.txt", RELEASE + "cyime-words-es-v1.txt", "96db99f0fe1653457b43985807cbbfd17edfa4c02ae597f73eabc7d83edb04c9", 389369L,
                    mirrors = listOf(DownloadMirrors.CYIME_MODELSCOPE + "cyime-words-es-v1.txt")))))),
        ModelInfo("words-de", "德语补全词表", "德语键盘的单词补全。本离线版已内置。", ModelCategory.LANGUAGE,
            versions = listOf(ModelVersion(version = "v1", size = "0.38 MB",
                files = listOf(ModelFile("cyime-words-de-v1.txt", RELEASE + "cyime-words-de-v1.txt", "f4906829200ecf7fcf287eb7fe3466da02f9b8d927e13e86ce7763823180ed2a", 402419L,
                    mirrors = listOf(DownloadMirrors.CYIME_MODELSCOPE + "cyime-words-de-v1.txt")))))),
        ModelInfo("words-fr", "法语补全词表", "法语键盘的单词补全。本离线版已内置。", ModelCategory.LANGUAGE,
            versions = listOf(ModelVersion(version = "v1", size = "0.36 MB",
                files = listOf(ModelFile("cyime-words-fr-v1.txt", RELEASE + "cyime-words-fr-v1.txt", "a8120dfb987743a6103ec5b12177256959c0b989683939615319027df0c01628", 377223L,
                    mirrors = listOf(DownloadMirrors.CYIME_MODELSCOPE + "cyime-words-fr-v1.txt")))))),
        ModelInfo("words-it", "意大利语补全词表", "意大利语键盘的单词补全。本离线版已内置。", ModelCategory.LANGUAGE,
            versions = listOf(ModelVersion(version = "v1", size = "0.38 MB",
                files = listOf(ModelFile("cyime-words-it-v1.txt", RELEASE + "cyime-words-it-v1.txt", "395623ce9584243848a8c0900ff03db6815787d99d37626c8eba472d94897e7d", 394350L,
                    mirrors = listOf(DownloadMirrors.CYIME_MODELSCOPE + "cyime-words-it-v1.txt")))))),
        ModelInfo("words-ru", "俄语补全词表", "俄语键盘的单词补全。本离线版已内置。", ModelCategory.LANGUAGE,
            versions = listOf(ModelVersion(version = "v1", size = "0.66 MB",
                files = listOf(ModelFile("cyime-words-ru-v1.txt", RELEASE + "cyime-words-ru-v1.txt", "15c605c6218f42e42a3f9a1f61d433d2bc90de33dd888840dbba99f49f5267f3", 694612L,
                    mirrors = listOf(DownloadMirrors.CYIME_MODELSCOPE + "cyime-words-ru-v1.txt")))))),
        ModelInfo("words-ko", "韩语补全词表", "韩语键盘的单词补全。本离线版已内置。", ModelCategory.LANGUAGE,
            versions = listOf(ModelVersion(version = "v1", size = "0.44 MB",
                files = listOf(ModelFile("cyime-words-ko-v1.txt", RELEASE + "cyime-words-ko-v1.txt", "11858e94d3c5a6b30c90627c9b9c858940688874e07faf291b1706e5bd53b235", 465080L,
                    mirrors = listOf(DownloadMirrors.CYIME_MODELSCOPE + "cyime-words-ko-v1.txt")))))),
        ModelInfo("words-vi", "越南语补全词表", "越南语键盘的音节补全。本离线版已内置。", ModelCategory.LANGUAGE,
            versions = listOf(ModelVersion(version = "v1", size = "0.04 MB",
                files = listOf(ModelFile("cyime-words-vi-v1.txt", RELEASE + "cyime-words-vi-v1.txt", "d6a9cde58f17d4293282390b489d4ecdcd604dad70329ef4b8a29a62fe6aa34d", 40826L,
                    mirrors = listOf(DownloadMirrors.CYIME_MODELSCOPE + "cyime-words-vi-v1.txt")))))),
        ModelInfo("words-ms", "马来语补全词表", "马来语键盘的单词补全。本离线版已内置。", ModelCategory.LANGUAGE,
            versions = listOf(ModelVersion(version = "v1", size = "0.21 MB",
                files = listOf(ModelFile("cyime-words-ms-v1.txt", RELEASE + "cyime-words-ms-v1.txt", "ca5dc2fc13db51f778c8c15d075b86cfd78bea337fd5dbad7d1d49f16666bfa9", 222155L,
                    mirrors = listOf(DownloadMirrors.CYIME_MODELSCOPE + "cyime-words-ms-v1.txt")))))),
        // 日语引擎：纯离线随 libCyAzooKey.so 内置；目录项仅用于识别，不提供下载。
    ) + listOfNotNull(if (NativeAbi.current == "x86") null else
        ModelInfo(JAPANESE_ENGINE, "日语转换引擎", "把假名转换成汉字（azooKey）。本离线版已内置。", ModelCategory.LANGUAGE,
            versions = listOf(when (NativeAbi.current) {
                "armeabi-v7a" -> ModelVersion(version = "01f5b76a", size = "5.8 MB",
                    archiveUrl = RELEASE + "japanese-engine-azookey-01f5b76a-armeabi-v7a.tar.bz2", sha256 = "67508e978a5f5344fd2df0f729342aa0b364b06ab765052a38ebcf55a53af4c7",
                    archiveMirrors = listOf(DownloadMirrors.CYIME_MODELSCOPE + "japanese-engine-azookey-01f5b76a-armeabi-v7a.tar.bz2"),
                    files = listOf(ModelFile("libCyAzooKey.so", "", "01f5b76a443b22993de965aa3c4d0eeca67afb1b087451ca9b7bc585cd318f19", 15919728L)))
                "x86_64" -> ModelVersion(version = "6589da41", size = "5.6 MB",
                    archiveUrl = RELEASE + "japanese-engine-azookey-6589da41-x86_64.tar.bz2", sha256 = "ca4dce56918c5b9dfaa289b7a21c8bc71adefc642e7f3b5323a9993ad4b46b6d",
                    archiveMirrors = listOf(DownloadMirrors.CYIME_MODELSCOPE + "japanese-engine-azookey-6589da41-x86_64.tar.bz2"),
                    files = listOf(ModelFile("libCyAzooKey.so", "", "6589da4104294f49b430b1a65000b6e6a064841298bad6ef9303ebc3518287dc", 17043248L)))
                else -> ModelVersion(version = "16907c1a", size = "5.3 MB",
                    archiveUrl = RELEASE + "japanese-engine-azookey-16907c1a-arm64-v8a.tar.bz2", sha256 = "344037fa37a2cd65cc3005201bcf7e2ca23a51c039f3c7cfc1232590c16180d0",
                    archiveMirrors = listOf(DownloadMirrors.CYIME_MODELSCOPE + "japanese-engine-azookey-16907c1a-arm64-v8a.tar.bz2"),
                    files = listOf(ModelFile("libCyAzooKey.so", "", "16907c1acf748d8b0b731106fcc65c07d70f72eb04d6a5430718b39604b53b50", 15978288L)))
            })),
    )
}
