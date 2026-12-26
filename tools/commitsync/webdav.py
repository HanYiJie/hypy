"""Minimal WebDAV client for dav.jianguoyun.com only."""
from __future__ import annotations

import base64
import re
import ssl
import urllib.error
import urllib.request
from typing import List
from urllib.parse import urljoin, urlparse

HOST = "dav.jianguoyun.com"
BASE_URL = "https://dav.jianguoyun.com/dav/"
REMOTE_DIR = "ime_records/"
FILE_PREFIX = "records_"
FILE_SUFFIX = ".json.enc"


def remote_dir_url() -> str:
    return BASE_URL.rstrip("/") + "/" + REMOTE_DIR.strip("/") + "/"


def _auth_header(user: str, password: str) -> str:
    token = base64.b64encode(f"{user}:{password}".encode("utf-8")).decode("ascii")
    return f"Basic {token}"


def _require_host(url: str) -> None:
    host = urlparse(url).hostname
    if not host or host.lower() != HOST:
        raise ValueError(f"host not allowed: {host}")


def _request(
    method: str,
    url: str,
    user: str,
    password: str,
    data: bytes | None = None,
    headers: dict | None = None,
) -> tuple[int, bytes]:
    _require_host(url)
    hdrs = {"Authorization": _auth_header(user, password)}
    if headers:
        hdrs.update(headers)
    req = urllib.request.Request(url, data=data, method=method, headers=hdrs)
    ctx = ssl.create_default_context()
    try:
        with urllib.request.urlopen(req, context=ctx, timeout=60) as resp:
            return resp.status, resp.read()
    except urllib.error.HTTPError as e:
        body = e.read() if e.fp else b""
        return e.code, body


def mkcol(user: str, password: str, url: str | None = None) -> int:
    url = url or remote_dir_url()
    code, _ = _request("MKCOL", url, user, password, data=b"")
    return code


def day_from_filename(name: str) -> str | None:
    """records_*_yyyy-MM-dd.json.enc → yyyy-MM-dd；旧版无日期返回 None。"""
    base = name[: -len(FILE_SUFFIX)] if name.endswith(FILE_SUFFIX) else name
    day = base.rsplit("_", 1)[-1] if "_" in base else ""
    if re.fullmatch(r"\d{4}-\d{2}-\d{2}", day):
        return day
    return None


def propfind(
    user: str,
    password: str,
    url: str | None = None,
    min_day: str | None = None,
) -> List[str]:
    """列出 records_*.json.enc。若给 min_day，跳过更早的按天文件（旧无日期文件仍保留）。"""
    url = url or remote_dir_url()
    body = (
        b'<?xml version="1.0"?>'
        b'<d:propfind xmlns:d="DAV:"><d:prop><d:displayname/></d:prop></d:propfind>'
    )
    code, raw = _request(
        "PROPFIND",
        url,
        user,
        password,
        data=body,
        headers={"Depth": "1", "Content-Type": "application/xml"},
    )
    if code not in (200, 207):
        raise RuntimeError(f"PROPFIND HTTP {code}")
    xml = raw.decode("utf-8", errors="replace")
    hrefs = re.findall(r"<(?:D:|d:)?href>([^<]+)</(?:D:|d:)?href>", xml, flags=re.I)
    out: list[str] = []
    base = url.rstrip("/") + "/"
    for href in hrefs:
        name = href.rstrip("/").split("/")[-1].split("?")[0]
        if not (name.startswith(FILE_PREFIX) and name.endswith(FILE_SUFFIX)):
            continue
        day = day_from_filename(name)
        if min_day and day and day < min_day:
            continue
        if href.startswith("http://") or href.startswith("https://"):
            full = href
        elif href.startswith("/"):
            full = f"https://{HOST}{href}"
        else:
            full = urljoin(base, name)
        _require_host(full)
        if full not in out:
            out.append(full)
    return out


def get(url: str, user: str, password: str) -> bytes:
    code, raw = _request("GET", url, user, password)
    if code != 200:
        raise RuntimeError(f"GET HTTP {code}")
    return raw


def put(url: str, data: bytes, user: str, password: str) -> int:
    code, _ = _request(
        "PUT",
        url,
        user,
        password,
        data=data,
        headers={"Content-Type": "application/octet-stream"},
    )
    return code
