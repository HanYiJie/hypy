#!/usr/bin/env python3
"""上帝之眼 · 命令行拉取/解密。

Usage:
  python cli.py pull
  python cli.py pull -o timeline.jsonl
  python cli.py decrypt path.enc [more.enc]
  python cli.py encrypt in.json out.enc
"""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

def _app_root() -> Path:
    # PyInstaller onefile: secrets next to the .exe; source tree: this folder.
    if getattr(sys, "frozen", False):
        return Path(sys.executable).resolve().parent
    return Path(__file__).resolve().parent


ROOT = _app_root()
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))
# Frozen bundle also needs modules from _MEIPASS
if getattr(sys, "frozen", False) and hasattr(sys, "_MEIPASS"):
    meipass = str(sys._MEIPASS)  # type: ignore[attr-defined]
    if meipass not in sys.path:
        sys.path.insert(0, meipass)

from crypto import decrypt, encrypt, key_from_hex
from timeline import format_line, merge_payloads, payload_from_enc, to_jsonl
import webdav


def load_secrets(path: Path | None = None) -> dict:
    secrets_path = path or (ROOT / "secrets.json")
    if not secrets_path.is_file():
        example = ROOT / "secrets.example.json"
        raise SystemExit(
            f"Missing {secrets_path}. Copy {example.name} to secrets.json and fill USER/PASS/FILE_KEY."
        )
    data = json.loads(secrets_path.read_text(encoding="utf-8"))
    for k in ("user", "pass", "file_key"):
        if not data.get(k):
            raise SystemExit(f"secrets.json missing '{k}'")
    return data


def cmd_pull(args: argparse.Namespace) -> int:
    sec = load_secrets(Path(args.secrets) if args.secrets else None)
    key = key_from_hex(sec["file_key"])
    user, password = sec["user"], sec["pass"]
    code = webdav.mkcol(user, password)
    if code not in (201, 200, 405, 409):
        print(f"MKCOL warning: HTTP {code}", file=sys.stderr)
    from datetime import datetime, timedelta

    # 与 GUI / Android 一致：默认只拉近 7 天的按天文件
    min_day = (datetime.now() - timedelta(days=7)).strftime("%Y-%m-%d")
    urls = webdav.propfind(user, password, min_day=min_day)
    if not urls:
        print("(no records_*.json.enc in last 7 days)")
        return 0
    payloads = []
    for url in urls:
        blob = webdav.get(url, user, password)
        try:
            payloads.append(payload_from_enc(blob, key))
            print(f"ok {url.rsplit('/', 1)[-1]}", file=sys.stderr)
        except Exception as e:
            print(f"skip {url}: {e}", file=sys.stderr)
    items = merge_payloads(payloads)
    lines = [to_jsonl(i) if args.o else format_line(i) for i in items]
    text = "\n".join(lines) + ("\n" if lines else "")
    if args.o:
        Path(args.o).write_text(text, encoding="utf-8")
        print(f"wrote {args.o} ({len(items)} lines)", file=sys.stderr)
    else:
        sys.stdout.write(text)
    return 0


def cmd_decrypt(args: argparse.Namespace) -> int:
    sec = load_secrets(Path(args.secrets) if args.secrets else None)
    key = key_from_hex(sec["file_key"])
    payloads = []
    for p in args.paths:
        blob = Path(p).read_bytes()
        payloads.append(payload_from_enc(blob, key))
    items = merge_payloads(payloads)
    for i in items:
        print(format_line(i) if not args.json else to_jsonl(i))
    return 0


def cmd_encrypt(args: argparse.Namespace) -> int:
    sec = load_secrets(Path(args.secrets) if args.secrets else None)
    key = key_from_hex(sec["file_key"])
    plain = Path(args.infile).read_bytes()
    # validate json
    json.loads(plain.decode("utf-8"))
    Path(args.outfile).write_bytes(encrypt(plain, key))
    print(f"wrote {args.outfile}")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="上帝之眼 · 拉取/解密")
    parser.add_argument("--secrets", help="path to secrets.json")
    sub = parser.add_subparsers(dest="cmd", required=True)

    p_pull = sub.add_parser("pull", help="PROPFIND+GET all enc files and print timeline")
    p_pull.add_argument("-o", help="write JSONL to this path")
    p_pull.set_defaults(func=cmd_pull)

    p_dec = sub.add_parser("decrypt", help="decrypt local .enc file(s)")
    p_dec.add_argument("paths", nargs="+")
    p_dec.add_argument("--json", action="store_true", help="JSONL output")
    p_dec.set_defaults(func=cmd_decrypt)

    p_enc = sub.add_parser("encrypt", help="encrypt a plaintext JSON payload")
    p_enc.add_argument("infile")
    p_enc.add_argument("outfile")
    p_enc.set_defaults(func=cmd_encrypt)

    args = parser.parse_args()
    return args.func(args)


if __name__ == "__main__":
    raise SystemExit(main())
