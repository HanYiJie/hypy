"""Self-test: encrypt/decrypt roundtrip matching Android Crypto.kt."""
from __future__ import annotations

import json
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent
sys.path.insert(0, str(ROOT))

from crypto import decrypt, encrypt, key_from_hex
from timeline import format_line, merge_payloads, payload_from_enc

# 仅测试用假密钥，与线上 FILE_KEY 无关
_TEST_KEY = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"


def main() -> int:
    key = key_from_hex(_TEST_KEY)
    now = int(time.time() * 1000)
    payload = {
        "id": "abcd1234",
        "n": "测试",
        "r": [{"t": now, "y": "c", "x": "你好世界"}],
    }
    plain = json.dumps(payload, ensure_ascii=False).encode("utf-8")
    blob = encrypt(plain, key)
    assert len(blob) > 12
    assert json.loads(decrypt(blob, key).decode("utf-8"))["r"][0]["x"] == "你好世界"
    got = payload_from_enc(blob, key)
    items = merge_payloads([got])
    assert items and "你好世界" in format_line(items[0])
    print("ROUNDTRIP_OK", "blob_len=", len(blob))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
