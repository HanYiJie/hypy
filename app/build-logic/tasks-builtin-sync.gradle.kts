// 剪贴板同步插件已删除；保留空任务以免旧脚本依赖 preBuild 名称时报错。
val prepareBuiltinClipboardSync by tasks.registering {
    val out = layout.buildDirectory.dir("generated/builtin-sync-assets/builtin-plugins")
    outputs.dir(out)
    doLast {
        val dir = out.get().asFile
        dir.mkdirs()
        // 不生成 windows-clipboard.xipk
    }
}
tasks.named("preBuild").configure { dependsOn(prepareBuiltinClipboardSync) }
