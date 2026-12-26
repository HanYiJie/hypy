"""Timeline coalesce / compact JSON — aligned with IME CommitRecord + GodsEye Timeline.kt."""
from __future__ import annotations

import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent
sys.path.insert(0, str(ROOT))

from timeline import TimelineItem, coalesce_items, merge_payloads, normalize_payload


def test_coalesce_merges() -> None:
    items = [
        TimelineItem("d1", "n1", 1000, "commit", "你", pkg="com.a", seal=""),
        TimelineItem("d1", "n1", 1200, "commit", "好", pkg="com.a", seal="send"),
    ]
    out = coalesce_items(items, gap_ms=500)
    assert len(out) == 1
    assert out[0].text == "你好"
    assert out[0].seal == "send"


def test_delta_compact() -> None:
    raw = {
        "id": "abcd",
        "n": "测",
        "r": [[1000, "a"], [100, "b", "c", "com.x", "s"]],
    }
    norm = normalize_payload(raw)
    assert norm["records"][0]["ts"] == 1000
    assert norm["records"][1]["ts"] == 1100
    assert norm["records"][1]["seal"] == "send"
    assert norm["records"][1]["pkg"] == "com.x"


def test_merge_range() -> None:
    payloads = [
        {
            "deviceId": "id1",
            "nickname": "n1",
            "records": [
                {"ts": 1000, "type": "commit", "text": "早"},
                {"ts": 9000, "type": "commit", "text": "晚"},
            ],
        }
    ]
    items = merge_payloads(payloads, from_ts=500, to_ts=2000)
    assert len(items) == 1
    assert items[0].text == "早"


def main() -> int:
    test_coalesce_merges()
    test_delta_compact()
    test_merge_range()
    print("TIMELINE_OK")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
