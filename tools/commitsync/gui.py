#!/usr/bin/env python3
"""上帝之眼 PC 端（Edge WebView2，无控制台）。"""
from __future__ import annotations

import json
import sys
import traceback
from pathlib import Path

import webview


def _app_root() -> Path:
    if getattr(sys, "frozen", False):
        return Path(sys.executable).resolve().parent
    return Path(__file__).resolve().parent


ROOT = _app_root()
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))
if getattr(sys, "frozen", False) and hasattr(sys, "_MEIPASS"):
    meipass = str(sys._MEIPASS)  # type: ignore[attr-defined]
    if meipass not in sys.path:
        sys.path.insert(0, meipass)

from crypto import key_from_hex  # noqa: E402
from timeline import (  # noqa: E402
    TimelineItem,
    default_range_ms,
    load_aliases,
    merge_payloads,
    payload_from_enc,
    resolve_label,
    save_aliases,
)
import webdav  # noqa: E402

ALIASES_PATH = ROOT / "aliases.json"
PULL_META_PATH = ROOT / "pull_meta.json"


HTML = """<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8"/>
<title>上帝之眼</title>
<style>
  :root { color-scheme: light; }
  * { box-sizing: border-box; }
  body {
    margin: 0; font-family: "Segoe UI", "Microsoft YaHei", sans-serif;
    background: #fff; color: #1f2328; height: 100vh; display: flex; flex-direction: column;
  }
  .bar {
    display: flex; gap: 6px; align-items: center; flex-wrap: wrap;
    padding: 8px 12px; border-bottom: 1px solid #e8eaed; background: #fff;
  }
  .bar.tight { padding: 6px 12px; gap: 5px; }
  button, .chip {
    border: 1px solid #d0d7de; background: #f6f8fa; border-radius: 6px;
    padding: 5px 10px; cursor: pointer; font-size: 12px; color: #1f2328;
    font-family: inherit;
  }
  button:hover:not(:disabled), .chip:hover { background: #eef1f4; }
  button.primary { background: #1f6feb; color: #fff; border-color: #1f6feb; }
  button.primary:hover:not(:disabled) { background: #1158c7; }
  button:disabled { opacity: 0.45; cursor: default; }
  button.linkish, .preset {
    border: none; background: transparent; color: #1f6feb; padding: 4px 6px; font-size: 12px;
  }
  button.linkish:hover:not(:disabled), .preset:hover { background: #f0f4fa; border-radius: 4px; }
  input[type="datetime-local"], input[type="text"], select {
    border: 1px solid #d0d7de; border-radius: 6px; padding: 4px 8px; font-size: 12px;
    background: #f6f8fa; height: 28px;
  }
  #status { margin-left: auto; color: #656d76; font-size: 12px; white-space: nowrap; }
  #list {
    flex: 1; overflow: auto; padding: 4px 0 20px;
  }
  .day {
    position: sticky; top: 0; z-index: 1;
    padding: 8px 16px 4px; font-size: 11px; font-weight: 600; color: #656d76;
    background: #fff; border-bottom: 1px solid #f0f2f4;
  }
  .row {
    padding: 10px 16px; border-bottom: 1px solid #f0f2f4;
  }
  .row:hover { background: #fafbfc; }
  .row .txt { font-size: 15px; line-height: 1.45; color: #1f2328; word-break: break-word; }
  .row .meta {
    margin-top: 4px; font-size: 11px; color: #656d76;
    display: flex; justify-content: space-between; gap: 12px;
  }
  .row .meta .left { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .empty {
    color: #656d76; font-size: 13px; text-align: center; padding: 48px 16px;
  }
  #aliasRow { display: none; width: 100%; }
  #aliasRow.on { display: flex; align-items: center; gap: 6px; }
</style>
</head>
<body>
  <div class="bar">
    <button class="primary" id="btnPull" onclick="doPull()">拉取</button>
    <button id="btnOpen" onclick="doOpen()">打开本地</button>
    <button id="btnSave" onclick="doSave()" disabled>导出</button>
    <span id="status">就绪</span>
  </div>
  <div class="bar tight">
    <input type="datetime-local" id="fromTs" step="1" title="从" onchange="doApply()"/>
    <span style="color:#656d76;font-size:12px">–</span>
    <input type="datetime-local" id="toTs" step="1" title="到" onchange="doApply()"/>
    <button type="button" class="preset" onclick="setPreset(1)">1d</button>
    <button type="button" class="preset" onclick="setPreset(3)">3d</button>
    <button type="button" class="preset" onclick="setPreset(7)">7d</button>
    <select id="filterDevice" style="min-width:120px;max-width:180px" onchange="onFilterDevice()"></select>
    <select id="filterPkg" style="min-width:100px;max-width:140px" onchange="doApply()"></select>
    <button type="button" class="linkish" id="btnAlias" onclick="toggleAlias()">改名</button>
    <div id="aliasRow">
      <input type="text" id="aliasName" placeholder="显示为，例如：王" style="width:120px"/>
      <button type="button" class="primary" onclick="saveAlias()">保存</button>
    </div>
  </div>
  <div id="list"><div class="empty">拉取或打开本地文件后显示记录</div></div>
<script>
  let exportRows = [];
  let hasData = false;
  let aliasOpen = false;
  let deviceCache = [];

  function pad(n){ return String(n).padStart(2,'0'); }
  function toLocalInput(ms) {
    const d = new Date(ms);
    return d.getFullYear()+'-'+pad(d.getMonth()+1)+'-'+pad(d.getDate())+'T'+pad(d.getHours())+':'+pad(d.getMinutes())+':'+pad(d.getSeconds());
  }
  function fromLocalInput(v) {
    if (!v) return null;
    const t = Date.parse(v);
    return Number.isFinite(t) ? t : null;
  }
  function fmtTime(ms) {
    const d = new Date(ms);
    return pad(d.getHours())+':'+pad(d.getMinutes());
  }
  function dayKey(ms) {
    const d = new Date(ms);
    return d.getFullYear()+'-'+pad(d.getMonth()+1)+'-'+pad(d.getDate());
  }
  function dayLabel(ms) {
    const d = new Date(ms);
    const today = dayKey(Date.now());
    const yest = dayKey(Date.now() - 86400000);
    const k = dayKey(ms);
    if (k === today) return '今天';
    if (k === yest) return '昨天';
    return (d.getMonth()+1)+'月'+d.getDate()+'日';
  }
  function setPreset(days) {
    const to = Date.now();
    fromTs.value = toLocalInput(to - days * 86400000);
    toTs.value = toLocalInput(to);
    doApply();
  }
  function setBusy(busy) {
    btnPull.disabled = busy;
    btnOpen.disabled = busy;
    btnSave.disabled = busy || !exportRows.length;
  }
  function rangeArgs() {
    return {
      from_ts: fromLocalInput(fromTs.value),
      to_ts: fromLocalInput(toTs.value),
      device_id: filterDevice.value || '',
      pkg: filterPkg.value || '',
    };
  }
  function deviceLabel(d) {
    return (d.alias ? d.alias + ' — ' : '') + (d.label || d.id);
  }
  function refreshPackages(packages) {
    const cur = filterPkg.value;
    filterPkg.innerHTML = '';
    const all = document.createElement('option');
    all.value = '';
    all.textContent = '全部应用';
    filterPkg.appendChild(all);
    (packages || []).forEach(p => {
      const o = document.createElement('option');
      o.value = p.id;
      o.textContent = p.label || p.id;
      filterPkg.appendChild(o);
    });
    if ([...filterPkg.options].some(o => o.value === cur)) filterPkg.value = cur;
  }
  function refreshDevices(devices) {
    deviceCache = devices || [];
    const cur = filterDevice.value;
    filterDevice.innerHTML = '';
    const all = document.createElement('option');
    all.value = '';
    all.textContent = '全部设备';
    filterDevice.appendChild(all);
    deviceCache.forEach(d => {
      const f = document.createElement('option');
      f.value = d.id;
      f.textContent = deviceLabel(d);
      filterDevice.appendChild(f);
    });
    if ([...filterDevice.options].some(o => o.value === cur)) filterDevice.value = cur;
    syncAliasDraft();
  }
  function syncAliasDraft() {
    const id = filterDevice.value;
    const d = deviceCache.find(x => x.id === id);
    aliasName.value = d && d.alias ? d.alias : '';
  }
  function onFilterDevice() {
    syncAliasDraft();
    if (!filterDevice.value) {
      aliasOpen = false;
      aliasRow.classList.remove('on');
      btnAlias.textContent = '改名';
    }
    doApply();
  }
  function toggleAlias() {
    if (!hasData) return;
    if (!filterDevice.value) {
      alert('先在设备里选中一台，再改名');
      return;
    }
    aliasOpen = !aliasOpen;
    aliasRow.classList.toggle('on', aliasOpen);
    btnAlias.textContent = aliasOpen ? '收起' : '改名';
    if (aliasOpen) syncAliasDraft();
  }
  function escapeHtml(s) {
    return String(s || '').replace(/[&<>"']/g, c => ({
      '&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'
    }[c]));
  }
  function renderList(rows, showWho) {
    const el = document.getElementById('list');
    if (!rows || !rows.length) {
      el.innerHTML = '<div class="empty">该范围内没有记录</div>';
      return;
    }
    let html = '';
    let lastDay = '';
    rows.forEach(r => {
      const dk = dayKey(r.ts);
      if (dk !== lastDay) {
        lastDay = dk;
        html += '<div class="day">' + escapeHtml(dayLabel(r.ts)) + '</div>';
      }
      const bits = [];
      if (showWho && r.who) bits.push(r.who);
      if (r.pkg_label) bits.push(r.pkg_label);
      if (r.type === 'paste') bits.push('粘贴');
      if (r.seal === 'send') bits.push('发送');
      else if (r.seal === 'empty') bits.push('清空');
      else if (r.seal === 'timeout') bits.push('停顿落盘');
      else if (r.seal === 'finish') bits.push('离框');
      html += '<div class="row"><div class="txt">' + escapeHtml(r.text) + '</div>'
        + '<div class="meta"><span class="left">' + escapeHtml(bits.join(' · ') || ' ')
        + '</span><span>' + fmtTime(r.ts) + '</span></div></div>';
    });
    el.innerHTML = html;
  }
  function applyMeta(r) {
    exportRows = r.export || [];
    hasData = true;
    document.getElementById('status').textContent = r.status || '就绪';
    refreshDevices(r.devices);
    refreshPackages(r.packages);
    renderList(r.rows || [], !filterDevice.value);
    setBusy(false);
  }
  async function doPull() {
    setBusy(true);
    document.getElementById('status').textContent = '拉取中…';
    try {
      const r = await window.pywebview.api.pull(rangeArgs());
      if (r.error) { document.getElementById('list').innerHTML = '<div class="empty">失败</div>'; alert(r.error); setBusy(false); return; }
      applyMeta(r);
    } catch (e) {
      alert(String(e)); setBusy(false);
    }
  }
  async function doOpen() {
    setBusy(true);
    document.getElementById('status').textContent = '选择文件…';
    try {
      const r = await window.pywebview.api.open_local(rangeArgs());
      if (r.cancelled) { setBusy(false); document.getElementById('status').textContent = '就绪'; return; }
      if (r.error) { alert(r.error); setBusy(false); return; }
      applyMeta(r);
    } catch (e) {
      alert(String(e)); setBusy(false);
    }
  }
  async function doApply() {
    if (!hasData) return;
    setBusy(true);
    try {
      const r = await window.pywebview.api.apply_filter(rangeArgs());
      if (r.error) { alert(r.error); setBusy(false); return; }
      applyMeta(r);
    } catch (e) {
      alert(String(e)); setBusy(false);
    }
  }
  async function doSave() {
    try {
      const r = await window.pywebview.api.save_jsonl(exportRows);
      if (r.cancelled) return;
      if (r.error) { alert(r.error); return; }
      document.getElementById('status').textContent = r.status;
    } catch (e) {
      alert(String(e));
    }
  }
  async function saveAlias() {
    const id = filterDevice.value;
    const name = aliasName.value.trim();
    if (!id) { alert('先选一台设备'); return; }
    if (!name) { alert('请填写显示名'); return; }
    try {
      const r = await window.pywebview.api.set_alias(id, name);
      if (r.error) { alert(r.error); return; }
      const f = await window.pywebview.api.apply_filter(rangeArgs());
      if (f.error) { alert(f.error); return; }
      f.status = '已保存别名：' + name + ' · ' + (f.status || '');
      applyMeta(f);
      aliasOpen = false;
      aliasRow.classList.remove('on');
      btnAlias.textContent = '改名';
    } catch (e) {
      alert(String(e));
    }
  }
  (async function init() {
    filterDevice.innerHTML = '<option value="">全部设备</option>';
    filterPkg.innerHTML = '<option value="">全部应用</option>';
    setPreset(7);
    try {
      const r = await window.pywebview.api.get_meta();
      if (r.from_ts) fromTs.value = toLocalInput(r.from_ts);
      if (r.to_ts) toTs.value = toLocalInput(r.to_ts);
      refreshDevices(r.devices || []);
      refreshPackages(r.packages || []);
      if (r.status) document.getElementById('status').textContent = r.status;
    } catch (e) {}
  })();
</script>
</body>
</html>
"""


def load_secrets() -> dict:
    path = ROOT / "secrets.json"
    if not path.is_file():
        raise FileNotFoundError(f"找不到 {path}\n请把 secrets.json 放在程序同目录。")
    data = json.loads(path.read_text(encoding="utf-8"))
    for k in ("user", "pass", "file_key"):
        if not data.get(k):
            raise ValueError(f"secrets.json 缺少 '{k}'")
    return data


def load_pull_meta() -> dict:
    """与 Android PullStore / 输入法 CommitSyncStatus 对齐的上次拉取摘要。"""
    if not PULL_META_PATH.is_file():
        return {}
    return run_catching_json(PULL_META_PATH)


def save_pull_meta(*, ok: bool, detail: str, devices: int = 0, items: int = 0, files: int = 0, skipped: int = 0) -> None:
    import time

    data = {
        "ms": int(time.time() * 1000),
        "ok": ok,
        "detail": detail,
        "devices": devices,
        "items": items,
        "files": files,
        "skipped": skipped,
    }
    PULL_META_PATH.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")


def run_catching_json(path: Path) -> dict:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except Exception:
        return {}


def pull_meta_status_line() -> str:
    m = load_pull_meta()
    if not m.get("ms"):
        return "就绪"
    from datetime import datetime

    when = datetime.fromtimestamp(int(m["ms"]) / 1000).strftime("%m-%d %H:%M")
    if m.get("ok"):
        skip = f"，跳过 {m['skipped']}" if int(m.get("skipped") or 0) else ""
        return f"上次 {when} · 成功 · {m.get('devices', 0)} 台 · {m.get('items', 0)} 条{skip}"
    return f"上次 {when} · 失败 · {m.get('detail') or '拉取失败'}"


def _ms(v) -> int | None:
    if v is None or v == "":
        return None
    try:
        return int(v)
    except (TypeError, ValueError):
        return None


class Api:
    def __init__(self) -> None:
        self._payloads: list[dict] = []
        self._aliases = load_aliases(ALIASES_PATH)

    def get_meta(self) -> dict:
        lo, hi = default_range_ms()
        return {
            "from_ts": lo,
            "to_ts": hi,
            "devices": self._device_list(),
            "packages": self._pkg_list(),
            "aliases": dict(self._aliases),
            "status": pull_meta_status_line(),
            "pull_meta": load_pull_meta(),
        }

    def _device_list(self) -> list[dict]:
        """按短 deviceId 去重：一台机只一项。"""
        # id -> best nickname (longest)
        by_id: dict[str, str] = {}
        for p in self._payloads:
            did = str(p.get("deviceId") or "").strip()
            nick = str(p.get("nickname") or "").strip()
            if not did and not nick:
                continue
            id_key = did or self._short_id(nick) or nick
            prev = by_id.get(id_key, "")
            if len(nick) > len(prev):
                by_id[id_key] = nick
            elif id_key not in by_id:
                by_id[id_key] = nick or id_key

        # aliases-only devices（尚未有载荷时也能改名）
        for k, _name in self._aliases.items():
            k = str(k).strip()
            if not k:
                continue
            sid = self._short_id(k) if ("-" in k or "_" in k) else k
            # 完整名别名：挂到短 id
            if sid and sid != k and sid in by_id:
                if len(k) > len(by_id[sid]):
                    by_id[sid] = k
                continue
            if k in by_id:
                continue
            # 短 id 已被某台机覆盖
            if any(self._same_device(k, did, nick) for did, nick in by_id.items()):
                continue
            by_id.setdefault(sid or k, k if len(k) > len(sid or "") else (sid or k))

        out = []
        for did, nick in sorted(by_id.items(), key=lambda x: (self._alias_for(x[0], x[1]), x[1], x[0])):
            out.append(
                {
                    "id": did,
                    "label": nick or did,
                    "alias": self._alias_for(did, nick),
                }
            )
        return out

    @staticmethod
    def _short_id(name: str) -> str:
        name = (name or "").strip()
        if not name:
            return ""
        if "-" in name:
            return name.rsplit("-", 1)[-1]
        if "_" in name:
            return name.rsplit("_", 1)[-1]
        return name

    @staticmethod
    def _same_device(key: str, did: str, nick: str) -> bool:
        key = key.strip()
        if not key:
            return False
        if key == did or key == nick:
            return True
        if did and (nick.endswith("-" + did) or nick.endswith("_" + did)):
            if key == did or key.endswith("-" + did) or key.endswith("_" + did):
                return True
        return did in key or key in nick

    def _alias_for(self, did: str, nick: str) -> str:
        for k in (nick, did):
            if k and self._aliases.get(k):
                return str(self._aliases[k]).strip()
        return ""

    def _match_device(self, item: TimelineItem, device_id: str) -> bool:
        if not device_id:
            return True
        return self._same_device(device_id, item.device_id, item.nickname)

    def _pkg_list(self) -> list:
        from pkgmap import packages_from_payloads

        return packages_from_payloads(self._payloads)

    def _render(
        self,
        from_ts: int | None,
        to_ts: int | None,
        status_prefix: str = "",
        device_id: str | None = None,
        pkg: str | None = None,
    ) -> dict:
        from pkgmap import pkg_label
        from timeline import export_row

        device_id = (device_id or "").strip()
        pkg = (pkg or "").strip()
        items = merge_payloads(self._payloads, from_ts=from_ts, to_ts=to_ts)
        if device_id:
            items = [i for i in items if self._match_device(i, device_id)]
        if pkg:
            items = [i for i in items if i.pkg == pkg]
        multi = len({i.device_id for i in items if i.device_id}) > 1
        export = [export_row(i, include_device=multi and not device_id) for i in items]
        rows = [
            {
                "ts": i.ts,
                "text": i.text,
                "who": resolve_label(i, self._aliases),
                "pkg_label": pkg_label(i.pkg) if i.pkg else "",
                "type": i.type,
                "seal": i.seal,
            }
            for i in items
        ]
        suffix = ""
        if device_id:
            alias = self._alias_for(device_id, device_id)
            suffix += f"（{alias or device_id}）"
        if pkg:
            suffix += f" · {pkg_label(pkg)}"
        return {
            "rows": rows,
            "status": status_prefix + f"{len(items)} 条" + suffix,
            "export": export,
            "devices": self._device_list(),
            "packages": self._pkg_list(),
        }

    def _range(self, range_args: dict | None) -> tuple[int | None, int | None, str, str]:
        range_args = range_args or {}
        return (
            _ms(range_args.get("from_ts")),
            _ms(range_args.get("to_ts")),
            str(range_args.get("device_id") or "").strip(),
            str(range_args.get("pkg") or "").strip(),
        )

    def pull(self, range_args: dict | None = None) -> dict:
        try:
            from_ts, to_ts, device_id, pkg = self._range(range_args)
            sec = load_secrets()
            key = key_from_hex(sec["file_key"])
            user, password = sec["user"], sec["pass"]
            code = webdav.mkcol(user, password)
            prefix = ""
            if code not in (201, 200, 405, 409):
                prefix = f"MKCOL 警告 HTTP {code}; "
            from datetime import datetime, timedelta

            min_day = (datetime.now() - timedelta(days=7)).strftime("%Y-%m-%d")
            urls = webdav.propfind(user, password, min_day=min_day)
            payloads = []
            errors = 0
            for url in urls:
                try:
                    payloads.append(payload_from_enc(webdav.get(url, user, password), key))
                except Exception:
                    errors += 1
            self._payloads = payloads
            self._aliases = load_aliases(ALIASES_PATH)
            if not urls:
                msg = prefix + "云端暂无 records_*.json.enc"
                save_pull_meta(ok=True, detail=msg, devices=0, items=0, files=0, skipped=0)
                return {
                    "rows": [],
                    "status": msg,
                    "export": [],
                    "devices": self._device_list(),
                    "packages": [],
                }
            if errors:
                prefix += f"跳过 {errors} 个文件；"
            rendered = self._render(from_ts, to_ts, prefix, device_id, pkg)
            save_pull_meta(
                ok=True,
                detail=rendered.get("status") or "",
                devices=len({str(p.get("deviceId") or "") for p in payloads}),
                items=len(rendered.get("rows") or []),
                files=len(urls),
                skipped=errors,
            )
            return rendered
        except Exception:
            err = traceback.format_exc()[-2000:]
            save_pull_meta(ok=False, detail=err.splitlines()[-1] if err else "拉取失败")
            return {"error": err}

    def open_local(self, range_args: dict | None = None) -> dict:
        try:
            from_ts, to_ts, device_id, pkg = self._range(range_args)
            window = webview.active_window()
            paths = window.create_file_dialog(
                webview.OPEN_DIALOG,
                allow_multiple=True,
                file_types=("加密记录 (*.enc)", "所有文件 (*.*)"),
            )
            if not paths:
                return {"cancelled": True}
            sec = load_secrets()
            key = key_from_hex(sec["file_key"])
            self._payloads = [payload_from_enc(Path(p).read_bytes(), key) for p in paths]
            self._aliases = load_aliases(ALIASES_PATH)
            return self._render(from_ts, to_ts, "本地 · ", device_id, pkg)
        except Exception:
            return {"error": traceback.format_exc()[-2000:]}

    def apply_filter(self, range_args: dict | None = None) -> dict:
        try:
            if not self._payloads:
                return {"error": "请先拉取或打开本地文件"}
            from_ts, to_ts, device_id, pkg = self._range(range_args)
            self._aliases = load_aliases(ALIASES_PATH)
            return self._render(from_ts, to_ts, "", device_id, pkg)
        except Exception:
            return {"error": traceback.format_exc()[-2000:]}

    def set_alias(self, key: str, name: str) -> dict:
        try:
            key = (key or "").strip()  # device id
            name = (name or "").strip()
            if not key or not name:
                return {"error": "设备和显示名都不能为空"}
            # 只保留短 id 为权威键，顺带写上完整 nickname，避免下拉重复
            self._aliases[key] = name
            for d in self._device_list():
                if d["id"] == key and d.get("label") and d["label"] != key:
                    self._aliases[d["label"]] = name
            # 清掉无载荷时误加的重复短键以外的脏键？保留 nickname 映射以便 resolve_label
            save_aliases(ALIASES_PATH, self._aliases)
            return {"ok": True}
        except Exception:
            return {"error": traceback.format_exc()[-2000:]}

    def save_jsonl(self, rows: list) -> dict:
        try:
            if not rows:
                return {"error": "没有可导出的内容"}
            window = webview.active_window()
            path = window.create_file_dialog(
                webview.SAVE_DIALOG,
                save_filename="timeline.jsonl",
                file_types=("JSONL (*.jsonl)", "所有文件 (*.*)"),
            )
            if not path:
                return {"cancelled": True}
            out = path if isinstance(path, str) else path[0]
            # rows 已是精简字段（无逐条 label/nickname/deviceId）
            Path(out).write_text(
                "\n".join(json.dumps(d, ensure_ascii=False) for d in rows) + "\n",
                encoding="utf-8",
            )
            return {"status": f"已导出 {out}"}
        except Exception:
            return {"error": traceback.format_exc()[-2000:]}


def main() -> None:
    api = Api()
    webview.create_window(
        "上帝之眼",
        html=HTML,
        js_api=api,
        width=920,
        height=680,
    )
    webview.start()


if __name__ == "__main__":
    main()
