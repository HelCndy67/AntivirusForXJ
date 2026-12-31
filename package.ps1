# AntivirusForXJ 一键构建绿色版脚本
# 用法：在仓库根目录执行  powershell -ExecutionPolicy Bypass -File .\package.ps1
#
# 依赖：
#   - Zulu JDK（含 jpackage/jlink），默认 E:\ZuluJava，可用 -JdkHome 覆盖
#   - Maven：默认使用 tools\apache-maven-*（自动探测），否则回退 PATH 中的 mvn
param(
    [string]$JdkHome = "E:\ZuluJava"
)

$ErrorActionPreference = "Stop"
$root = $PSScriptRoot
if (-not $root) { $root = (Get-Location).Path }

$mvn = Get-ChildItem "$root\tools" -Directory -Filter "apache-maven-*" |
    Select-Object -First 1 -ExpandProperty FullName
if ($mvn) { $mvn = Join-Path $mvn "bin\mvn.cmd" } else { $mvn = "mvn" }

$mvnArgs = @("-B", "clean", "package")
if (Test-Path "$root\tools\settings.xml") { $mvnArgs += @("-s", "$root\tools\settings.xml") }

$env:JAVA_HOME = $JdkHome
Write-Host "==> [1/3] Maven 构建 fat jar（$mvn）"
& $mvn @mvnArgs
if ($LASTEXITCODE -ne 0) { throw "Maven 构建失败" }

Write-Host "==> [2/3] jlink 裁剪最小运行时"
$modules = "java.base,java.desktop,java.logging,java.xml,java.sql,java.naming,java.management,jdk.unsupported"
& "$JdkHome\bin\jlink.exe" --add-modules $modules --strip-debug `
    --no-header-files --no-man-pages --compress=zip-6 `
    --output "$root\target\runtime-image"
if ($LASTEXITCODE -ne 0) { throw "jlink 失败" }

Write-Host "==> [3/3] jpackage 打包绿色版"
New-Item -ItemType Directory -Path "$root\target\staging" -Force | Out-Null
Copy-Item "$root\target\antivirus-for-xj-0.1.0.jar" "$root\target\staging\antivirus-for-xj.jar" -Force
if (Test-Path "$root\dist\AntivirusForXJ") { Remove-Item -Recurse -Force "$root\dist\AntivirusForXJ" }
$iconArgs = @()
if (Test-Path "$root\assets\icon.ico") { $iconArgs = @("--icon", "$root\assets\icon.ico") }
& "$JdkHome\bin\jpackage.exe" --type app-image --name AntivirusForXJ `
    --app-version 0.1.0 --vendor AntivirusForXJ `
    --input "$root\target\staging" --main-jar antivirus-for-xj.jar `
    --runtime-image "$root\target\runtime-image" `
    --dest "$root\dist" @iconArgs --java-options "-Dfile.encoding=UTF-8"
if ($LASTEXITCODE -ne 0) { throw "jpackage 失败" }

$size = (Get-ChildItem "$root\dist\AntivirusForXJ" -Recurse -File |
    Measure-Object Length -Sum).Sum / 1MB
Write-Host ("✅ 完成：dist\AntivirusForXJ\AntivirusForXJ.exe（{0:N1} MB，内置 JRE，双击即用）" -f $size)
