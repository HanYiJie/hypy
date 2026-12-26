# 打包 GodsEye.exe（WebView2，无控制台）
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
python -m pip install -q -r requirements.txt pyinstaller -i https://pypi.tuna.tsinghua.edu.cn/simple
$ico = Join-Path $PSScriptRoot "gods_eye.ico"
if (-not (Test-Path $ico)) {
  $ico = Join-Path $PSScriptRoot "..\..\commitsync-viewer\art\gods_eye.ico"
}
python -m PyInstaller --noconfirm --clean --onefile --windowed --name GodsEye `
  --icon $ico `
  --paths . `
  --hidden-import crypto `
  --hidden-import webdav `
  --hidden-import timeline `
  --hidden-import pkgmap `
  --hidden-import webview `
  --hidden-import webview.platforms.edgechromium `
  --collect-submodules webview `
  gui.py
$dist = Join-Path $PSScriptRoot "dist"
Copy-Item -Force (Join-Path $PSScriptRoot "secrets.json") (Join-Path $dist "secrets.json") -ErrorAction SilentlyContinue
Copy-Item -Force (Join-Path $PSScriptRoot "secrets.example.json") (Join-Path $dist "secrets.example.json")
Copy-Item -Force (Join-Path $PSScriptRoot "aliases.json") (Join-Path $dist "aliases.json") -ErrorAction SilentlyContinue
Copy-Item -Force (Join-Path $PSScriptRoot "aliases.example.json") (Join-Path $dist "aliases.example.json")
$exe = Join-Path $dist "GodsEye.exe"
$mb = [math]::Round((Get-Item $exe).Length / 1MB, 1)
Write-Host "OK: $exe ($mb MB)"
