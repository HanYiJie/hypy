"""包名 → 软件名（仅查看端展示；云端仍存原始 pkg）。"""
from __future__ import annotations

PKG_NAMES: dict[str, str] = {
    # 社交 / 通讯
    "com.tencent.mm": "微信",
    "com.tencent.wework": "企业微信",
    "com.tencent.mobileqq": "QQ",
    "com.tencent.tim": "TIM",
    "com.alibaba.android.rimet": "钉钉",
    "com.ss.android.lark": "飞书",
    "com.sina.weibo": "微博",
    "com.xingin.xhs": "小红书",
    "org.telegram.messenger": "Telegram",
    "org.telegram.messenger.web": "Telegram",
    "com.whatsapp": "WhatsApp",
    "com.instagram.android": "Instagram",
    "com.twitter.android": "X",
    "com.facebook.katana": "Facebook",
    "com.discord": "Discord",
    "jp.naver.line.android": "LINE",
    # 短视频 / 直播
    "com.ss.android.ugc.aweme": "抖音",
    "com.ss.android.ugc.aweme.lite": "抖音极速版",
    "com.ss.android.ugc.live": "抖音火山版",
    "com.smile.gifmaker": "快手",
    "com.kuaishou.nebula": "快手极速版",
    "com.ss.android.article.video": "西瓜视频",
    # 支付 / 电商
    "com.eg.android.AlipayGphone": "支付宝",
    "com.taobao.taobao": "淘宝",
    "com.tmall.wireless": "天猫",
    "com.taobao.idlefish": "闲鱼",
    "com.jingdong.app.mall": "京东",
    "com.achievo.vipshop": "唯品会",
    "com.xunmeng.pinduoduo": "拼多多",
    "com.sankuai.meituan": "美团",
    "com.sankuai.meituan.takeoutnew": "美团外卖",
    "me.ele": "饿了么",
    "com.dianping.v1": "大众点评",
    # 内容 / 资讯
    "tv.danmaku.bili": "哔哩哔哩",
    "com.bilibili.app.in": "哔哩哔哩",
    "tv.danmaku.bilibilihd": "哔哩哔哩",
    "com.zhihu.android": "知乎",
    "com.ss.android.article.news": "今日头条",
    "com.ss.android.article.lite": "头条极速版",
    "com.tencent.news": "腾讯新闻",
    "com.netease.newsreader.activity": "网易新闻",
    "com.dragon.read": "番茄小说",
    "com.tencent.weread": "微信读书",
    "com.tencent.qqmusic": "QQ音乐",
    "com.netease.cloudmusic": "网易云音乐",
    "com.kugou.android": "酷狗音乐",
    "cn.kuwo.player": "酷我音乐",
    "com.tencent.qqlive": "腾讯视频",
    "com.qiyi.video": "爱奇艺",
    "com.youku.phone": "优酷",
    "com.hunantv.imgo.activity": "芒果TV",
    "com.lemon.lv": "剪映",
    # 出行 / 地图
    "com.autonavi.minimap": "高德地图",
    "com.baidu.BaiduMap": "百度地图",
    "com.tencent.map": "腾讯地图",
    "ctrip.android.view": "携程",
    "com.Qunar": "去哪儿",
    "com.sdu.didi.psnger": "滴滴出行",
    # 工具 / 系统
    "com.android.mms": "短信",
    "com.android.messaging": "短信",
    "com.google.android.apps.messaging": "信息",
    "com.android.chrome": "Chrome",
    "com.android.browser": "浏览器",
    "com.mi.globalbrowser": "浏览器",
    "com.huawei.browser": "浏览器",
    "mark.via": "Via",
    "com.baidu.searchbox": "百度",
    "com.coolapk.market": "酷安",
    "cn.wps.moffice_eng": "WPS",
    "cn.wps.moffice": "WPS",
    "com.tencent.androidqqmail": "QQ邮箱",
    "com.netease.mail": "网易邮箱",
    "com.google.android.gm": "Gmail",
    "com.android.settings": "设置",
    "com.miui.notes": "便签",
    "com.google.android.keep": "Keep",
    "com.tencent.docs": "腾讯文档",
    "com.ss.android.lark.docs": "飞书文档",
    # AI
    "com.larus.nova": "豆包",
    "com.openai.chatgpt": "ChatGPT",
    "com.deepseek.chat": "DeepSeek",
    "com.tencent.hunyuan.app.chat": "腾讯元宝",
    "com.baidu.newapp": "文心一言",
    # 游戏（常见）
    "com.tencent.tmgp.sgame": "王者荣耀",
    "com.tencent.tmgp.pubgmhd": "和平精英",
}


def pkg_label(pkg: str) -> str:
    """展示用软件名；未知则退回末段。"""
    pkg = (pkg or "").strip()
    if not pkg:
        return ""
    name = PKG_NAMES.get(pkg)
    if name:
        return name
    return pkg.rsplit(".", 1)[-1]


def packages_from_payloads(payloads) -> list[dict]:
    """去重包名列表，供筛选下拉：[{id, label}, …] 按显示名排序。"""
    seen: dict[str, str] = {}
    for p in payloads or []:
        if not isinstance(p, dict):
            continue
        for r in p.get("records") or []:
            if not isinstance(r, dict):
                continue
            pkg = str(r.get("pkg") or "").strip()
            if pkg and pkg not in seen:
                seen[pkg] = pkg_label(pkg)
    return sorted(
        [{"id": k, "label": v} for k, v in seen.items()],
        key=lambda x: (x["label"].lower(), x["id"]),
    )
