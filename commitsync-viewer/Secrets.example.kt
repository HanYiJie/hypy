package com.hypy.godseye

/**
 * 复制为同目录 Secrets.kt 并填写。
 * Secrets.kt 禁止提交（含坚果云应用密码与 FILE_KEY）。
 *
 * FILE_KEY 须与输入法端 CommitSyncSecrets.FILE_KEY 一致（64 hex）。
 */
object Secrets {
    const val USER = "your@email.com"
    const val PASS = "nutstore-app-password"
    const val FILE_KEY = "0000000000000000000000000000000000000000000000000000000000000000"
}
