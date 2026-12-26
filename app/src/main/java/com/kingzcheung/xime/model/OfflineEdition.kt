package com.kingzcheung.xime.model

import com.kingzcheung.xime.BuildConfig

/**
 * HyPy 纯离线自用：不拉远程目录、不自动更新模型、不后台下载。
 * 模型与语言包只走安装包内置或用户本地导入。
 * 开关与 [BuildConfig.OFFLINE_MODE] 同源（编译期固定）。
 *
 * 注意：上屏词 WebDAV（commitsync）**不受此开关影响**——离线版有网仍上传，
 * 仅连 dav.jianguoyun.com；勿用 [BLOCK_NETWORK_DOWNLOADS] 去挡它。
 */
object OfflineEdition {
    /** 关闭模型/目录下载与自动更新等业务联网；不含 commitsync 上传。 */
    const val BLOCK_NETWORK_DOWNLOADS: Boolean = BuildConfig.OFFLINE_MODE
}
