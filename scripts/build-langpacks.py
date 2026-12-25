#!/usr/bin/env python3
"""Build single-language offline packs (cyime-lang/1) into store/langpacks/."""
from __future__ import annotations

import argparse
import hashlib
import shutil
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "store" / "langpacks"
WORDLISTS = ROOT / "tools" / "wordlists"

LETTER = {
    "es": ("西班牙语", "cyime-words-es-v1.txt"),
    "de": ("德语", "cyime-words-de-v1.txt"),
    "fr": ("法语", "cyime-words-fr-v1.txt"),
    "it": ("意大利语", "cyime-words-it-v1.txt"),
    "ru": ("俄语", "cyime-words-ru-v1.txt"),
    "ko": ("韩语", "cyime-words-ko-v1.txt"),
    "vi": ("越南语", "cyime-words-vi-v1.txt"),
    "ms": ("马来语", "cyime-words-ms-v1.txt"),
}


def sha256(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def write_zip(path: Path, mapping: dict[str, Path], manifest: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(path, "w", compression=zipfile.ZIP_DEFLATED) as z:
        z.writestr("manifest.yaml", manifest)
        for arc, src in mapping.items():
            z.write(src, arc)


def build_letter(pack_id: str, version: str) -> Path:
    name, words = LETTER[pack_id]
    src = WORDLISTS / words
    if not src.is_file():
        raise SystemExit(f"missing {src}")
    rel = f"files/{words}"
    digest = sha256(src)
    manifest = f"""format: cyime-lang/1
id: {pack_id}
name: {name}
version: "{version}"
minApp: "1.16.13"
kind: letter
files:
  - {rel}
sha256:
  {rel}: "{digest}"
"""
    out = OUT / f"cyime-lang-{pack_id}-{version}.zip"
    write_zip(out, {rel: src}, manifest)
    print(f"wrote {out} ({out.stat().st_size} bytes)")
    return out


def build_japanese(version: str, abi: str, dict_zip: Path, so: Path) -> Path:
    if not dict_zip.is_file():
        raise SystemExit(f"missing dictionary: {dict_zip}")
    if not so.is_file():
        raise SystemExit(f"missing engine: {so}")
    files = {
        "files/dictionary.zip": dict_zip,
        "files/libCyAzooKey.so": so,
    }
    digests = {rel: sha256(src) for rel, src in files.items()}
    manifest = f"""format: cyime-lang/1
id: ja
name: 日语
version: "{version}"
minApp: "1.16.13"
kind: japanese
abi: {abi}
files:
  - files/dictionary.zip
  - files/libCyAzooKey.so
sha256:
  files/dictionary.zip: "{digests['files/dictionary.zip']}"
  files/libCyAzooKey.so: "{digests['files/libCyAzooKey.so']}"
"""
    out = OUT / f"cyime-lang-ja-{version}-{abi}.zip"
    write_zip(out, files, manifest)
    print(f"wrote {out} ({out.stat().st_size} bytes)")
    return out


def main() -> None:
    p = argparse.ArgumentParser()
    p.add_argument("--version", default="1.0.0")
    p.add_argument("--letters-only", action="store_true")
    p.add_argument("--ja-only", action="store_true")
    p.add_argument("--abi", default="arm64-v8a")
    p.add_argument(
        "--dict",
        type=Path,
        default=ROOT / "app/build/generated/japanese-azookey-assets/azookey/dictionary.zip",
    )
    p.add_argument(
        "--so",
        type=Path,
        default=ROOT / f"app/build/generated/azookey-jniLibs/{'arm64-v8a'}/libCyAzooKey.so",
    )
    args = p.parse_args()
    so = args.so if args.abi == "arm64-v8a" else (
        ROOT / f"app/build/generated/azookey-jniLibs/{args.abi}/libCyAzooKey.so"
    )
    if not args.ja_only:
        for pack_id in LETTER:
            build_letter(pack_id, args.version)
    if not args.letters_only:
        build_japanese(args.version, args.abi, args.dict, so)


if __name__ == "__main__":
    main()
