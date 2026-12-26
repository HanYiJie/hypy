# 上帝之眼 · PC 端

从坚果云拉取加密记录并解密查看。须与 Android「上帝之眼」、输入法上传端使用同一 `file_key`。

## 新电脑要准备

1. **Python 3.10+**，以及：`pip install -r requirements.txt`
2. **Edge WebView2**（图形界面；多数 Win10/11 已自带）
3. **`secrets.json`**（从 `secrets.example.json` 复制）：
   - `user` / `pass`：坚果云账号 + **应用密码**（非登录密码）
   - `file_key`：64 hex，与输入法 / Android `FILE_KEY` 一致  
   本文件不进 Git，需从旧电脑拷贝或手工填写。
4. （可选）`aliases.json`：设备显示名；没有也能用。

## 运行

```bash
python gui.py
```

打包：

```powershell
powershell -ExecutionPolicy Bypass -File build_exe.ps1
# → dist\GodsEye.exe
```

命令行：

```bash
python cli.py pull
python cli.py pull -o timeline.jsonl
python cli.py decrypt path/to/records_….json.enc
```

## 远程与密文

按天：`records_<机型>_<deviceId>_yyyy-MM-dd.json.enc`（旧无日期单文件仍可拉）。  
GUI 默认只下载近 7 天的按天文件。

AES-256-GCM：`12 字节 IV + ciphertext||tag`；明文优先 gzip。与 Android `Crypto` 对齐。
