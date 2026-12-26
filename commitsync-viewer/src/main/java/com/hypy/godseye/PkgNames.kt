package com.hypy.godseye

/** 包名 → 软件名（仅查看展示；云端仍存原始 pkg）。 */
object PkgNames {
    private val MAP = mapOf(
        "com.tencent.mm" to "微信",
        "com.tencent.wework" to "企业微信",
        "com.tencent.mobileqq" to "QQ",
        "com.tencent.tim" to "TIM",
        "com.alibaba.android.rimet" to "钉钉",
        "com.ss.android.lark" to "飞书",
        "com.sina.weibo" to "微博",
        "com.xingin.xhs" to "小红书",
        "org.telegram.messenger" to "Telegram",
        "org.telegram.messenger.web" to "Telegram",
        "com.whatsapp" to "WhatsApp",
        "com.instagram.android" to "Instagram",
        "com.twitter.android" to "X",
        "com.facebook.katana" to "Facebook",
        "com.discord" to "Discord",
        "jp.naver.line.android" to "LINE",
        "com.ss.android.ugc.aweme" to "抖音",
        "com.ss.android.ugc.aweme.lite" to "抖音极速版",
        "com.ss.android.ugc.live" to "抖音火山版",
        "com.smile.gifmaker" to "快手",
        "com.kuaishou.nebula" to "快手极速版",
        "com.ss.android.article.video" to "西瓜视频",
        "com.eg.android.AlipayGphone" to "支付宝",
        "com.taobao.taobao" to "淘宝",
        "com.tmall.wireless" to "天猫",
        "com.taobao.idlefish" to "闲鱼",
        "com.jingdong.app.mall" to "京东",
        "com.achievo.vipshop" to "唯品会",
        "com.xunmeng.pinduoduo" to "拼多多",
        "com.sankuai.meituan" to "美团",
        "com.sankuai.meituan.takeoutnew" to "美团外卖",
        "me.ele" to "饿了么",
        "com.dianping.v1" to "大众点评",
        "tv.danmaku.bili" to "哔哩哔哩",
        "com.bilibili.app.in" to "哔哩哔哩",
        "tv.danmaku.bilibilihd" to "哔哩哔哩",
        "com.zhihu.android" to "知乎",
        "com.ss.android.article.news" to "今日头条",
        "com.ss.android.article.lite" to "头条极速版",
        "com.tencent.news" to "腾讯新闻",
        "com.netease.newsreader.activity" to "网易新闻",
        "com.dragon.read" to "番茄小说",
        "com.tencent.weread" to "微信读书",
        "com.tencent.qqmusic" to "QQ音乐",
        "com.netease.cloudmusic" to "网易云音乐",
        "com.kugou.android" to "酷狗音乐",
        "cn.kuwo.player" to "酷我音乐",
        "com.tencent.qqlive" to "腾讯视频",
        "com.qiyi.video" to "爱奇艺",
        "com.youku.phone" to "优酷",
        "com.hunantv.imgo.activity" to "芒果TV",
        "com.lemon.lv" to "剪映",
        "com.autonavi.minimap" to "高德地图",
        "com.baidu.BaiduMap" to "百度地图",
        "com.tencent.map" to "腾讯地图",
        "ctrip.android.view" to "携程",
        "com.Qunar" to "去哪儿",
        "com.sdu.didi.psnger" to "滴滴出行",
        "com.android.mms" to "短信",
        "com.android.messaging" to "短信",
        "com.google.android.apps.messaging" to "信息",
        "com.android.chrome" to "Chrome",
        "com.android.browser" to "浏览器",
        "com.mi.globalbrowser" to "浏览器",
        "com.huawei.browser" to "浏览器",
        "mark.via" to "Via",
        "com.baidu.searchbox" to "百度",
        "com.coolapk.market" to "酷安",
        "cn.wps.moffice_eng" to "WPS",
        "cn.wps.moffice" to "WPS",
        "com.tencent.androidqqmail" to "QQ邮箱",
        "com.netease.mail" to "网易邮箱",
        "com.google.android.gm" to "Gmail",
        "com.android.settings" to "设置",
        "com.miui.notes" to "便签",
        "com.google.android.keep" to "Keep",
        "com.tencent.docs" to "腾讯文档",
        "com.larus.nova" to "豆包",
        "com.openai.chatgpt" to "ChatGPT",
        "com.deepseek.chat" to "DeepSeek",
        "com.tencent.hunyuan.app.chat" to "腾讯元宝",
        "com.baidu.newapp" to "文心一言",
        "com.tencent.tmgp.sgame" to "王者荣耀",
        "com.tencent.tmgp.pubgmhd" to "和平精英",
    )

    fun label(pkg: String): String {
        val p = pkg.trim()
        if (p.isEmpty()) return ""
        return MAP[p] ?: p.substringAfterLast('.')
    }

    data class Entry(val id: String, val label: String)

    fun fromPayloads(payloads: List<DevicePayload>): List<Entry> {
        val seen = LinkedHashMap<String, String>()
        for (p in payloads) {
            for (r in p.records) {
                val pkg = r.pkg.trim()
                if (pkg.isNotEmpty()) seen.putIfAbsent(pkg, label(pkg))
            }
        }
        return seen.entries
            .map { Entry(it.key, it.value) }
            .sortedBy { it.label.lowercase(java.util.Locale.ROOT) }
    }
}
