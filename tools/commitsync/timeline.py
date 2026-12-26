"""Decrypt and merge records_*.json.enc payloads (v1 + v2 compact)."""
from __future__ import annotations

import json
import time
from dataclasses import dataclass
from datetime import datetime
from typing import Dict, Iterable, List, Mapping, Any

from crypto import decrypt

RETENTION_MS = 7 * 24 * 60 * 60 * 1000
# 查看端展示再合并（已落盘记录）；输入法写盘前合并是 2s，勿对齐成同一数。
DISPLAY_COALESCE_GAP_MS = 320
COALESCE_GAP_MS = DISPLAY_COALESCE_GAP_MS  # 兼容旧调用

TYPE_COMMIT = "commit"
TYPE_PASTE = "paste"

_TYPE_FROM = {"c": TYPE_COMMIT, "p": TYPE_PASTE, TYPE_COMMIT: TYPE_COMMIT, TYPE_PASTE: TYPE_PASTE}
_SEAL_FROM = {
    "s": "send",
    "e": "empty",
    "t": "timeout",
    "f": "finish",
    "send": "send",
    "empty": "empty",
    "timeout": "timeout",
    "finish": "finish",
}


@dataclass
class TimelineItem:
    device_id: str
    nickname: str
    ts: int
    type: str
    text: str
    pkg: str = ""
    seal: str = ""


def _type_from(code: Any) -> str:
    return _TYPE_FROM.get(str(code or "c"), TYPE_COMMIT)


def _seal_from(code: Any) -> str:
    return _SEAL_FROM.get(str(code or ""), "")


def _parse_record(item: Any, prev_ts: int) -> tuple[dict, int] | tuple[None, int]:
    if isinstance(item, dict):
        ts = int(item.get("t", item.get("ts", 0)) or 0)
        rec = {
            "ts": ts,
            "type": _type_from(item.get("y", item.get("type", "c"))),
            "text": str(item.get("x", item.get("text", "")) or ""),
            "pkg": str(item.get("p", item.get("pkg", "")) or ""),
            "seal": _seal_from(item.get("s", item.get("seal", ""))),
        }
        return (rec if rec["text"] else None), ts

    if isinstance(item, list) and len(item) >= 2:
        raw_t = int(item[0] or 0)
        if prev_ts > 0 and 0 < raw_t < 1_000_000_000_000:
            ts = prev_ts + raw_t
        else:
            ts = raw_t
        text = str(item[1] or "")
        if not text:
            return None, prev_ts
        y = item[2] if len(item) > 2 else "c"
        pkg = str(item[3] or "") if len(item) > 3 else ""
        seal = _seal_from(item[4]) if len(item) > 4 else ""
        return {
            "ts": ts,
            "type": _type_from(y),
            "text": text,
            "pkg": pkg,
            "seal": seal,
        }, ts

    return None, prev_ts


def normalize_payload(data: dict) -> dict:
    """统一成 {deviceId, nickname, records:[{ts,type,text,pkg,seal}]}。"""
    device_id = str(data.get("id") or data.get("deviceId") or "")
    nickname = str(data.get("n") or data.get("nickname") or device_id or "未命名")
    raw = data.get("r") if "r" in data else data.get("records")
    records: list[dict] = []
    prev = 0
    for item in list(raw or []):
        rec, prev = _parse_record(item, prev)
        if rec:
            records.append(rec)
    return {"deviceId": device_id, "nickname": nickname, "records": records}


def prune_records(
    records: list,
    now_ms: int | None = None,
    from_ts: int | None = None,
    to_ts: int | None = None,
) -> list:
    now = now_ms if now_ms is not None else int(time.time() * 1000)
    lo = from_ts if from_ts is not None else now - RETENTION_MS
    hi = to_ts if to_ts is not None else now
    return [r for r in records if lo <= int(r.get("ts", 0)) <= hi]


def payload_from_enc(blob: bytes, key: bytes) -> dict:
    plain = decrypt(blob, key)
    return normalize_payload(json.loads(plain.decode("utf-8")))


def coalesce_items(
    items: List[TimelineItem], gap_ms: int = DISPLAY_COALESCE_GAP_MS
) -> List[TimelineItem]:
    if not items:
        return []
    chrono = sorted(items, key=lambda x: (x.ts, x.device_id, x.text))
    out: List[TimelineItem] = []
    for it in chrono:
        if (
            out
            and out[-1].device_id == it.device_id
            and out[-1].type == it.type == TYPE_COMMIT
            and 0 <= it.ts - out[-1].ts <= gap_ms
            and "\n" not in out[-1].text
            and "\n" not in it.text
        ):
            prev = out[-1]
            out[-1] = TimelineItem(
                device_id=prev.device_id,
                nickname=prev.nickname,
                ts=it.ts,
                type=prev.type,
                text=prev.text + it.text,
                pkg=it.pkg or prev.pkg,
                seal=it.seal or prev.seal,
            )
        else:
            out.append(it)
    out.sort(key=lambda x: x.ts, reverse=True)
    return out


def merge_payloads(
    payloads: Iterable[dict],
    now_ms: int | None = None,
    from_ts: int | None = None,
    to_ts: int | None = None,
) -> List[TimelineItem]:
    items: List[TimelineItem] = []
    for p in payloads:
        norm = p if "deviceId" in p and "records" in p else normalize_payload(p)
        device_id = str(norm.get("deviceId") or "")
        nickname = str(norm.get("nickname") or device_id or "未命名")
        for r in prune_records(list(norm.get("records") or []), now_ms, from_ts, to_ts):
            items.append(
                TimelineItem(
                    device_id=device_id,
                    nickname=nickname,
                    ts=int(r.get("ts", 0)),
                    type=str(r.get("type") or TYPE_COMMIT),
                    text=str(r.get("text") or ""),
                    pkg=str(r.get("pkg") or ""),
                    seal=str(r.get("seal") or ""),
                )
            )
    return coalesce_items(items)


def resolve_label(item: TimelineItem, aliases: Mapping[str, str] | None = None) -> str:
    aliases = aliases or {}
    for key in (item.nickname, item.device_id):
        if key and key in aliases and str(aliases[key]).strip():
            return str(aliases[key]).strip()
    if item.nickname:
        return item.nickname
    return item.device_id or "未命名"


def format_line(item: TimelineItem, aliases: Mapping[str, str] | None = None) -> str:
    from pkgmap import pkg_label

    stamp = datetime.fromtimestamp(item.ts / 1000.0).strftime("%Y-%m-%d %H:%M:%S")
    who = resolve_label(item, aliases)
    tags = []
    if item.type == TYPE_PASTE:
        tags.append("粘贴")
    seal_zh = {
        "send": "发送",
        "empty": "清空",
        "timeout": "停顿落盘",
        "finish": "离框",
    }.get(item.seal or "")
    if seal_zh:
        tags.append(seal_zh)
    pkg = pkg_label(item.pkg)
    if pkg:
        tags.append(pkg)
    tag = f" 〔{' · '.join(tags)}〕" if tags else ""
    return f"[{stamp}] {who}: {item.text}{tag}"


def export_row(
    item: TimelineItem,
    *,
    include_device: bool = False,
) -> dict:
    """导出用字典。身份在文件名 / 设备筛选里已有，默认不逐条写 label/nickname/deviceId。"""
    row: dict = {"ts": item.ts, "type": item.type, "text": item.text}
    if item.pkg:
        row["pkg"] = item.pkg
    if item.seal:
        row["seal"] = item.seal
    if include_device and item.device_id:
        row["id"] = item.device_id
    return row


def to_jsonl(
    item: TimelineItem,
    aliases: Mapping[str, str] | None = None,
    *,
    include_device: bool = False,
) -> str:
    del aliases  # 导出不再展开别名；文本时间线仍用 resolve_label
    return json.dumps(export_row(item, include_device=include_device), ensure_ascii=False)


def load_aliases(path) -> Dict[str, str]:
    from pathlib import Path

    path = Path(path)
    if not path.is_file():
        return {}
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except Exception:
        return {}
    if isinstance(data, dict) and isinstance(data.get("aliases"), dict):
        data = data["aliases"]
    if not isinstance(data, dict):
        return {}
    return {str(k): str(v) for k, v in data.items() if str(v).strip()}


def save_aliases(path, aliases: Mapping[str, str]) -> None:
    from pathlib import Path

    path = Path(path)
    cleaned = {str(k): str(v).strip() for k, v in aliases.items() if str(k).strip() and str(v).strip()}
    path.write_text(json.dumps(cleaned, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def default_range_ms(now_ms: int | None = None) -> tuple[int, int]:
    now = now_ms if now_ms is not None else int(time.time() * 1000)
    return now - RETENTION_MS, now
