package com.kingzcheung.xime.commitsync

/**
 * 占位示例：复制本文件为 [CommitSyncSecrets.kt] 并填入真实值。
 * [CommitSyncSecrets.kt] 已加入 .gitignore，勿提交真实凭据。
 *
 * PASS 必须是坚果云「应用密码」，不是登录密码。
 * 可在坚果云网页端「账户信息 → 安全选项 → 第三方应用管理」撤销并重新生成。
 *
 * FILE_KEY：32 字节的 hex（64 个十六进制字符），两台设备必须相同才能互解时间线。
 */
@Suppress("unused")
object CommitSyncSecretsExample {
    const val USER = "填你的账号"
    const val PASS = "填你的应用密码"
    const val FILE_KEY = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
}
