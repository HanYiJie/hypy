// 永久精简：默认可只带手写（-PbundledModelIds=ochwpro）；不设则跳过模型下载任务。
val bundleModels = providers.gradleProperty("bundleModels").orNull == "true" ||
    !providers.gradleProperty("bundledModelIds").orNull.isNullOrBlank()
if (bundleModels) {
    val prepare = tasks.register<Exec>("prepareBundledModels") {
        val python = providers.gradleProperty("pythonExecutable").orNull ?: "python"
        val selected = providers.gradleProperty("bundledModelIds").orNull ?: "ochwpro"
        commandLine(python, rootProject.file("scripts/prepare-bundled-models.py").absolutePath, "--models", selected)
        inputs.property("bundledModelIds", selected)
        inputs.files(rootProject.file("scripts/prepare-bundled-models.py"),
            file("src/main/java/com/kingzcheung/xime/model/BuiltinModelCatalog.kt"))
        outputs.dir(layout.buildDirectory.dir("generated/bundled-model-assets"))
    }
    tasks.named("preBuild").configure { dependsOn(prepare) }
}
