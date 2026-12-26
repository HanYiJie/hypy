# 上帝之眼

私密查看端：从坚果云拉取加密上屏记录，本地解密后按时间 / 设备 / 应用筛选。

与 HyPy 输入法分离——**本模块只有查看**；手机加密上传仍在输入法内。

| | |
|---|---|
| 应用名 | 上帝之眼 |
| Android | `com.hypy.godseye` |
| PC | `GodsEye.exe`（窗口标题「上帝之眼」） |

## 功能

- WebDAV 拉取 `ime_records/records_*.json.enc`（默认近 7 天按天文件）
- AES-256-GCM 解密（明文可 gzip；与输入法同一 `FILE_KEY`）
- 时间范围、设备、应用筛选；设备别名；按天粘顶；长按复制
- 拉取摘要（时间 / 成败 / 台数·条数）冷启动可看；与输入法「关于 → 上屏同步」字段对齐

## 目录（嵌在 HyPy 时）

| 路径 | 内容 |
|---|---|
| `commitsync-viewer/` | Android |
| `tools/commitsync/` | PC（`gui.py` / `cli.py` / `build_exe.ps1`） |
| `commitsync-viewer/art/` | 最终图标（`gods_eye_1024.png` / `.ico`） |

独立私有仓：**https://github.com/HanYiJie/godseye**（见 [REPO-PLAN.md](REPO-PLAN.md)）。

---

## 换一台电脑：要准备什么

仓库**不会**带上真实凭据。新机器 clone 后，必须自备下面这些才能跑通。

### 共用凭据（Android / PC 都要）

| 项 | 说明 |
|---|---|
| 坚果云账号 | WebDAV 用户名（通常是邮箱） |
| 坚果云**应用密码** | 账户 → 安全选项 → 第三方应用管理；**不是**登录密码 |
| `FILE_KEY` | 64 位 hex；须与输入法 `CommitSyncSecrets.FILE_KEY` **完全一致** |

没有 `FILE_KEY` 只能拉到密文，解不开。没有应用密码则连不上坚果云。

建议：用 U 盘 / 密码管理器把本机已填好的 `Secrets.kt` 与 `secrets.json` 拷过去（勿提交 Git）。

### Android 查看端

**环境**

- JDK 17
- Android Studio（或已装好的 Android SDK + 命令行）
- 能编 HyPy 工程（本模块挂在根 `settings.gradle.kts` 的 `:commitsync-viewer`）

**步骤**

```bash
# 在 commitsync-viewer/
cp Secrets.example.kt src/main/java/com/hypy/godseye/Secrets.kt
# 编辑 USER / PASS / FILE_KEY

# 在 HyPy 仓库根目录
./gradlew :commitsync-viewer:installDebug
```

手机需联网；首次安装后点「拉取」。

### PC 查看端

**环境**

- Windows + **Microsoft Edge WebView2**（Win10/11 一般已带；缺则装 [WebView2 Runtime](https://developer.microsoft.com/microsoft-edge/webview2/)）
- Python 3.10+（建议 3.12）
- 打包 exe 时再装 PyInstaller（`build_exe.ps1` 会拉）

**步骤**

```bash
cd tools/commitsync
pip install -r requirements.txt
# 慢可加：-i https://pypi.tuna.tsinghua.edu.cn/simple

cp secrets.example.json secrets.json
# 编辑 user / pass / file_key（与 Android、输入法一致）

python gui.py
# 或打包：
powershell -ExecutionPolicy Bypass -File build_exe.ps1
# → dist\GodsEye.exe（会把同目录 secrets.json 拷进 dist，若已有）
```

命令行拉取：`python cli.py pull`

### 输入法端（另一台手机要上传）

查看端不负责上传。新手机装 HyPy 后还须有输入法内的 `CommitSyncSecrets.kt`（同 `FILE_KEY` + 坚果云应用密码；始终上传，无开关）。该文件同样不进 Git，需自行拷贝模板填写。

### 检查清单

- [ ] `FILE_KEY` 三端一致（输入法 / Android 上帝之眼 / PC）
- [ ] 坚果云用的是**应用密码**
- [ ] 云端已有 `ime_records/records_*.json.enc`（至少一端上传过）
- [ ] PC 能开 WebView2；Android 能访问外网

---

## 安全

- 独立仓须为 **private**
- 禁止提交：`Secrets.kt`、`secrets.json`、含密钥产物
- 云端仅密文；丢失 `FILE_KEY` 无法解密
