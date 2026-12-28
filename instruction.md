# AntivirusForXJ 项目指导文件（AI 阅读用）

> 本文件是项目的指导文档，供 AI 助手在后续会话中阅读，以了解项目背景、技术方案与工作约定。开始任何工作前请先完整阅读本文件。

---

## 0. 工作约定（重要）

1. **Git 分支约定**：新建一个分支，用于备用方案的推送。备用方案是基于 **MSVC 编译器（Visual C++）** 的同功能实现（与主方案功能相同，详见第 2 节与第 4 节）。
   - 建议分支名：`backup-msvc`
   - 主方案在 `main`（或 `master`）分支上开发，备用方案的所有提交推送到 `backup-msvc` 分支，两套实现互不干扰。
   - 具体命令：
     ```bash
     git checkout -b backup-msvc
     git push -u origin backup-msvc
     ```

---

## 1. 项目概述

一款针对特定病毒（代号 **XJ**，具体身份待定 📍）的专用清除工具，提供两大核心能力：

| 功能 | 说明 |
|---|---|
| 🛑 进程终止 | 一键结束 XJ 病毒的进程（含子进程、守护进程） |
| 🗑️ 目录清除 | 一键删除病毒落盘的目录、残留文件、注册表项 |

UI 采用现代化设计，主方案使用 **Zulu JDK** 构建与分发。

## 2. 技术选型

### 2.1 主方案（Java）

| 项 | 选择 | 理由 |
|---|---|---|
| JDK | **Zulu JDK 21 LTS** | 免费商用、LTS、Azul 提供 MSI/安装包 |
| UI 框架 | **JavaFX 21+** + **AtlantaFX** 主题库 | 开箱即得的现代化 Flat / Dark 主题、圆角卡片、Material 风格控件 |
| 构建 | Maven + `javafx-maven-plugin` | 模块化、跨平台 |
| 打包 | `jpackage`（exe / msi） | 可内置 JRE，用户免装 Java |
| 提权 | JNA 调用 `ShellExecuteW` + `runas`，或应用清单 `requireAdministrator` | 结束系统级进程、删除系统目录需要管理员权限 |
| 进程操作 | JDK `ProcessHandle` API + `taskkill /F /T` 兜底 | 强杀进程树 |
| 日志 | SLF4J + Logback | 界面内嵌日志控制台 |

### 2.2 备用方案（C++，推送至 `backup-msvc` 分支）

- 编译器：**MSVC（Visual C++）**，使用 Visual Studio 工程或 CMake 生成
- UI：Win32 / WinUI 或自绘现代化界面（保持与主方案一致的交互设计）
- 进程终止：`OpenProcess` + `TerminateProcess`、`taskkill /F /T`
- 目录清除：`SHFileOperation` / `std::filesystem`
- 提权：应用清单 `requireAdministrator`
- 功能范围与主方案完全一致，仅实现技术栈不同

## 3. 系统架构（主方案）

```
┌─────────────────────────────────────────┐
│  UI 层 (JavaFX + AtlantaFX)             │
│  主面板 · 进程列表 · 目录列表 · 日志控制台 │
├─────────────────────────────────────────┤
│  业务层                                 │
│  ├─ ProcessKillerService  进程终止服务   │
│  ├─ DirectoryCleanerService 目录清除服务 │
│  ├─ ThreatDefinition       病毒特征定义  │  ← 占位符集中在此
│  └─ ElevationService       UAC 提权     │
├─────────────────────────────────────────┤
│  系统交互层                              │
│  ProcessHandle / taskkill / JNA / NIO   │
└─────────────────────────────────────────┘
```

## 4. 病毒特征定义（占位符）

所有病毒具体信息集中在 `ThreatDefinition` 配置中，便于后续填充：

```yaml
threat:
  name: "XJ"                          # 📍 占位：病毒名称
  processes:                          # 📍 占位：进程名列表
    - "<VIRUS_PROCESS_1.exe>"
    - "<VIRUS_PROCESS_2.exe>"
  directories:                        # 📍 占位：病毒目录列表
    - "<C:\\Path\\To\\Virus\\Dir>"
    - "<%APPDATA%\\VirusDir>"
  registryKeys: []                    # 📍 占位：注册表项（可选）
  fileHashes: []                      # 📍 占位：文件哈希（可选，用于精确识别）
  scheduledTasks: []                  # 📍 占位：计划任务/自启动项
```

## 5. 功能设计

### 5.1 进程终止
- 按进程名枚举匹配 📍`<VIRUS_PROCESS_*.exe>`，展示 PID、路径、占用情况
- 先尝试温和终止（`Process.destroy()`），失败后 `taskkill /F /T` 强杀进程树
- 支持配置"守护进程互相拉起"场景：先挂起再统一终止（实现细节待病毒行为确认 📍）

### 5.2 目录一键移除
- 列出 📍`<病毒目录列表>`，检测存在性、占用状态
- 一键删除：解除文件占用 → 递归删除 → 校验结果
- 可选：删除前打包备份到隔离区（默认开启，可关闭）

### 5.3 UI 设计（现代化）
- **主题**：AtlantaFX `PrimeDark` / `PrimeLight` 双主题切换
- **主界面**：顶部状态卡（感染状态检测结果）→ 中部两大操作卡片（进程终止 / 目录清除）→ 底部内嵌日志控制台
- 视觉要素：圆角卡片、大号操作按钮、进度指示器、动画过渡
- 全中文界面

### 5.4 运行模式（已确认）
- **按需工具**：仅在用户手动操作时执行扫描 / 终止 / 清除，操作完成即可退出
- ❌ 不需要：常驻后台、实时监控、定时查杀、开机自启、系统托盘

## 6. 构建与分发（主方案）

```bash
# 构建（使用 Zulu JDK 21）
set JAVA_HOME=C:\Program Files\Zulu\zulu-21
mvn clean package

# 打包 exe（内置 JRE）
mvn javafx:jlink
jpackage --type msi --name AntivirusForXJ ^
  --module-path ... --module app ^
  --win-dir-chooser --win-per-user-install
```

- 提供两种发行方式：**绿色版 exe**（免安装）与 **MSI 安装包**
- 启动时检测管理员权限，不足则触发 UAC 重新提权启动

## 7. 里程碑

| 阶段 | 内容 | 产出 |
|---|---|---|
| M1 | 项目骨架 + UI 原型 | 可运行的主界面 |
| M2 | 进程终止 + 目录清除服务 | 核心功能可用 |
| M3 | 提权、日志、备份隔离区 | 功能完整版 |
| M4 | jpackage 打包 + 图标 + 测试 | 发布版 |

## 8. 待补充的信息（占位符清单）

1. 📍 病毒的进程名（是否有多个/守护进程）
2. 📍 病毒落盘目录完整路径
3. 📍 是否涉及注册表、计划任务、服务
4. 📍 病毒是否有对抗行为（复活、隐藏进程等）

---

*本文件随项目进展持续更新。AI 在修改代码前应确认本文件中的约定（尤其是第 0 节的分支约定）仍然有效。*
