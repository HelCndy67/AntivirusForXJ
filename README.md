# AntivirusForXJ

针对特定病毒（代号 **XJ**）的专用清除工具。项目背景、技术方案与工作约定见 [instruction.md](instruction.md)。

## 功能

- 🛑 **进程终止**：按病毒特征终止 XJ 进程（含子进程、守护进程），温和终止失败后 `taskkill /F /T` 强杀
- 🗑️ **目录清除**：一键删除病毒落盘目录与残留文件，可选删除前备份到隔离区
- 🔍 **感染检测**：扫描进程与目录，展示感染状态
- 📜 **日志控制台**：界面内嵌实时日志
- 🔐 **UAC 提权**：启动时检测管理员权限，可一键提权重启
- ☀ **双主题**：AtlantaFX PrimerDark / PrimerLight 一键切换

> **按需工具**：不驻留后台、无实时监控与定时查杀，仅在手动操作时执行扫描 / 终止 / 清除，用完即关。

## 技术栈（主方案，`main` 分支）

- Zulu JDK 21 LTS + JavaFX 21 + AtlantaFX
- Maven + javafx-maven-plugin，jpackage 打包（exe / msi）
- JNA（`ShellExecuteW` / `IsUserAnAdmin`）、SLF4J + Logback

> 备用方案（C++ / MSVC）在 [`backup-msvc`](https://github.com/…/tree/backup-msvc) 分支，功能范围相同。

## 病毒特征配置

所有占位符集中在 [`src/main/resources/threat.yaml`](src/main/resources/threat.yaml)，请填入真实的进程名、目录路径（支持 `%ENV%` 环境变量）等。以 `<...>` 包裹的值视为未配置，程序会自动忽略。

## 构建与运行

1. 安装 [Zulu JDK 21](https://www.azul.com/downloads/?version=java-21-lts&os=windows&architecture=x86-64-bit&package=jdk) 和 [Maven](https://maven.apache.org/download.cgi)，并设置 `JAVA_HOME`
2. 构建与运行：

```bash
# 开发运行
mvn javafx:run

# 构建绿色版 fat jar（target/antivirus-for-xj-0.1.0.jar）
mvn clean package

# 本地一键打包绿色版（见下文）
powershell -ExecutionPolicy Bypass -File .\package.ps1

# 打包 MSI 安装包（内置 JRE）
jpackage --type msi --name AntivirusForXJ ^
  --input target --main-jar antivirus-for-xj-0.1.0.jar ^
  --win-dir-chooser --win-per-user-install
```

> 运行 `mvn` 前，如需使用 Zulu JDK：`set JAVA_HOME=C:\Program Files\Zulu\zulu-21`

### 自动发布 Release

推送到 GitHub 后，发布新版本只需：

```bash
git tag v0.1.0
git push origin v0.1.0
```

GitHub Actions（`.github/workflows/release.yml`）会在 Windows Runner 上自动完成：
Maven 构建 → jlink 裁剪运行时 → jpackage 打包 → 上传
`AntivirusForXJ-<版本>-windows-x64.zip` 到该 tag 的 GitHub Release（自动生成发布说明）。
也可在 Actions 页面手动触发（仅构建验证，可在 Artifacts 下载产物，不发 Release）。

### 本地一键打包

## 项目结构

```
src/main/java/com/antivirusforxj/
├── Launcher.java              # Main-Class（规避 JavaFX 模块封装）
├── App.java                   # JavaFX 入口、主题、提权提示
├── config/ThreatDefinition.java   # 病毒特征定义（threat.yaml 加载、占位符过滤）
├── log/                       # LogHub + UiLogAppender（界面日志控制台）
├── service/
│   ├── ProcessKillerService.java  # 进程终止服务
│   ├── DirectoryCleanerService.java # 目录清除服务（含隔离区备份）
│   └── ElevationService.java      # UAC 提权
└── ui/MainController.java     # 主界面（状态卡 / 操作卡片 / 日志控制台）
```

## 里程碑

- [x] M1 项目骨架 + UI 原型
- [x] M2 进程终止 + 目录清除服务
- [x] M3 提权、日志、备份隔离区
- [ ] M4 jpackage 打包 + 图标 + 测试
