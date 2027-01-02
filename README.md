# 智创聚核 NexusForge

[![Build Native APK](https://github.com/jdjdhs564646/NexusForge/actions/workflows/build-apk.yml/badge.svg)](https://github.com/jdjdhs564646/NexusForge/actions/workflows/build-apk.yml)
[![Release](https://img.shields.io/github/v/release/jdjdhs564646/NexusForge?label=%E5%AE%89%E8%A3%85%E5%8C%85)](https://github.com/jdjdhs564646/NexusForge/releases)
[![Platform](https://img.shields.io/badge/Android-8.0%2B-brightgreen)](#)
[![AI Co-developed](https://img.shields.io/badge/AI%20Co--Developed-ChatGPT%20%2B%20Doubao-6D5DFB)](AI-AUTHORSHIP.md)
[![Security Review](https://img.shields.io/badge/Security-Review%20Notes-orange)](SECURITY.md)

> **NexusForge (智创聚核)**: A pure-native (non-WebView) Android multi-AI council app that debates, collaborates, writes files and compiles real native APKs locally on-device via a plugin system. AI-assisted development, human-directed.

> 🤖 **AI 协作声明**：本项目由开发者主导，豆包参与 v2.6 主体开发，ChatGPT 从 v2.7 迭代开始参与源码审查与维护优化。开发者负责最终决策、测试和发布。详见 [AI-AUTHORSHIP.md](AI-AUTHORSHIP.md)。

<p align="center">
  <a href="https://github.com/jdjdhs564646/NexusForge/releases/download/v2.9/NexusForge-v2.9.apk">
    <img src="https://img.shields.io/badge/%E2%AC%87%EF%B8%8F%20%E7%82%B9%E5%87%BB%E4%B8%80%E9%94%AE%E4%B8%8B%E8%BD%BD%20APK%EF%BC%88v2.9%20%E6%9C%80%E6%96%B0%E7%89%88%EF%BC%89-059669?style=for-the-badge&logo=android&logoColor=white" alt="一键下载 APK v2.6" height="46">
  </a>
  <br/>
  <a href="https://github.com/jdjdhs564646/NexusForge/releases">查看全部历史版本与源码压缩包（GitHub Releases）</a>
</p>

> 💡 **安卓手机直接装**：点上方绿色按钮即可直接下载 `NexusForge-v2.6.apk`（无需电脑、无需安装 Android Studio）。安装后打开 App 即可开始多 AI 讨论；也支持填写你自己的 OpenAI / Claude / DeepSeek 等模型接口，或连接同一 Wi-Fi 电脑上的 Ollama / LM Studio。

## 📸 界面预览

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/council.png" width="340" alt="议事厅主页与进入会议入口" /></td>
    <td align="center"><img src="docs/screenshots/meeting.png" width="340" alt="进入会议实时群聊" /></td>
  </tr>
  <tr>
    <td align="center"><b>议事厅主页</b>：顶部直达「进入会议」，多模型圆桌讨论</td>
    <td align="center"><b>进入会议群聊</b>：拉模型进群、点名催进度、自动出原生 APK</td>
  </tr>
</table>

---


## ✨ 项目简介

**智创聚核** 是一款纯原生 Java 编写的 Android 多 AI 议事协作工具：**让一群 AI 坐在一起互相讨论，替你分工产出成批文件，甚至当场在手机上编译出一个可安装的原生 APK**。全程不依赖 WebView，不是网页套壳。

---


## 🎨 v2.9 新特性：多媒体与创作插件包（在 ChatGPT 2.8 加密版基础上迭代）

- **🎨 AI 绘画（免密钥）**：主持人给出画面描述（`@@@image:`），手机自动联网把描述画成图存入项目，支持一键查看与分享
- **📰 一页纸网页汇报**：讨论总结自动排版成自包含 HTML 汇报卡片，可直接用浏览器打开或分享
- **🔊 语音播报**：调用系统语音引擎离线朗读总结并合成 WAV 音频
- **✍️ 短视频/小红书文案**：自动产出 30–60 秒口播脚本和带话题标签的种草文案
- **🔐 继承 2.8 安全存储**：配置与 Key 使用 Android Keystore + AES-GCM 加密存入本地
- 议事厅首页新增彩色「插件能力面板」，常用插件一键开关

## 🎨 v2.6 新特性：「石墨仪表台」全新界面

- **视觉重做**：深炭石墨底（#141815）+ 单一磷光酸橙信号色（#B6E018），只给主按钮与状态指示
- **去渐变去胶囊**：蓝紫霓虹渐变横幅全部移除，改为发丝细线卡片、低圆角实体键帽按键（触感回弹）
- **底栏重设计**：顶部 2px 信号刻度 + 发丝分隔线，选中态只亮一根酸橙指针
- **数值仪表风**：轮数步进器、状态徽章用等宽数字字体；所有页面统一同一套色板（含会议页 / 电脑算力 / 设置 / 文件工坊）
- **设置页新增「分享给朋友」**：一键把开源地址与下载链接发给好友

## 🚀 v2.5 新特性：联网素材库 + 原生质感升级

- **🌐 联网素材库（议事厅主页新增入口）**：无需额外 API Key，实时聚合 Bing 网页资料（配色规范、功能实现思路）、GitHub 开源项目参考与 Iconify 免费矢量图标素材库（带镜像与本地关键词联想兜底）。
- **🤖 AI 自动联网查资料**：支持「自动联网」开关（默认开）。开启后，AI 在议事厅圆桌讨论或会议群聊接收需求前会自动联网检索真实外部素材并注入上下文。
- **🎨 矢量图标直接生成纯 Java 绘制代码**：联网搜到的图标自动转成 SVG Path 路径，一键保存素材包即可生成独立可编译的 `src/SvgIconAssets.java`（纯 `android.graphics.Path` 绘制，零 `R.drawable` 资源依赖）。
- **🎯 一键把素材发给 AI**：素材库搜索页支持「存入文件工坊」或一键把检索摘要发给当前会议群里的模型参考，也可直接填入议事厅议题。
- **✨ 原生灵动与图标升级**：底部导航换用 Google Material Symbols 官方矢量图标；「进入会议」横幅新增流光扫光特效；会议群新增「正在打字发言」三点跳动提示；原生 APK 编译成功自动触发全屏撒花庆祝动效。

## 历史版本：v2.4 进入会议（实时群聊模式）

- **拉起群聊，点选模型拉进去**：从议事厅主页顶部渐变横幅进入会议群聊，勾选内置模型、自定义模型或电脑上的本地模型拉进群里一起干活。
- **像微信群一样随时插话催进度**：底部内置「⚡ 催进度」「📦 马上做 APK」「📄 写出文件」「🎯 直接给结论」「🔍 自查一下」快捷按钮，还有「■ 打断」随时叫停 AI 发言。
- **点名回复与主持人机制**：点成员头像只叫点名的人回复，点「全员」叫所有人；长按头像可指定群主持人（默认由主持人承接你的话，省 Token）或移出群聊。
- **一键催做原生 APK，自动打包并弹出安装卡片**：AI 在群里用 `@@file` 写出源码后，自动在手机本地离线编译原生 APK（失败自动让 AI 修一次再编），编译成功在群里弹出可直接点击安装的 APK 卡片，文件卡片一键直达「文件工坊」。
- **退回后台不中断**：切去文件页或回桌面，群里的讨论与编译仍在继续，随时回来接着看。


## v2.3 新特性

- **添加电脑（局域网算力节点）**：一键自动搜索同一 Wi-Fi 下电脑的 Ollama（默认端口 11434）与 LM Studio（默认端口 1234），也可手动填 IP/端口 直连。电脑上模型一键勾选加入议员，直接用电脑显卡跑多 AI 讨论；App 内置 Ollama `OLLAMA_HOST` 与 LM Studio 局域网开启图文教程。
- **页面灵动升级**：页面切换方向性滑入与淡入、底部导航图标回弹、设置与文件列表卡片错落弹入、新发言卡片弹性入场、议事中与发言中状态呼吸灯、完成时轻快回弹；按键按压带轻微下沉回弹。


## ✨ 核心特性

### 1. 多模型圆桌议会 + 自定义模型
- 13 家预置服务商（OpenAI、Anthropic、DeepSeek、通义千问、Kimi、智谱、豆包、Gemini、OpenRouter、Ollama 等）一键填入。
- **独立自定义模型**：支持任意 OpenAI Chat Completions 或 Anthropic Messages 兼容接口，自定义 Base URL、API Key、模型 ID、协议、请求头与温度；支持一键拉取远端 `/models` 列表并多选填入。
- 多议员并行发言（并发数 1–3 可调）、多轮交叉讨论、主持人汇总方案并拆分 `@@file` 文件任务，多 AI 同时写代码与文档。

### 2. 原生 APK 工厂：在手机上直接造原生 APK
启用「原生 APK 工厂」插件后，议员讨论并编写纯 Java Android 源码（`apk.json` + `src/包路径/*.java`），随后**在你手机本地、离线、无 Root 地完成**：

```
Java 源码 ──► ECJ 4.6.1 进程内编译 (.class)
          ──► D8 进程内转换 (classes.dex，使用 D8.run 异常模式不杀进程)
          ──► 纯 Java 生成二进制 AXML 清单 (AndroidManifest.xml)
          ──► 4 字节对齐 ZIP 打包 (dex STORED)
          ──► APK Signature Scheme v2 签名
          ──► 可安装的 <应用名>.apk
```

- 编译失败会把报错和源码摘要自动回喂给编码议员重写并重新编译（最多 3 轮编译、2 次 AI 自动修复）。
- 议事时间线实时显示构建进度卡片，产出后一键 **安装 APK 到手机 / 分享安装包**；也可点「重新编译源码生成 APK」。
- 兼容要求：App 本体支持 Android 7.0+（API 24）；手机本地编译功能需要 Android 8.0+（API 26）。

### 3. 插件系统（可扩展的产出能力）
在「模型与设置 → 插件中心」管理插件，也可在议事页按议题勾选启用：
- **原生 APK 工厂**（内置，默认开启）
- **PDF 报告导出**（内置，默认开启，系统 `android.graphics.pdf.PdfDocument` 原生排版中文 PDF）
- **工程级代码交付 / 深度调研报告**（内置规则插件，默认关闭，可开启）
- **自定义规则插件**：自由编写注入给议员的提示词规则（规定交付格式、文风、附加文件等），支持 JSON 粘贴导入、从手机文件导入、导出分享或复制到剪贴板。

### 4. 灵动 UI 与系统跟随配色
- **灵动按键**：按压缩放（0.92）+ Overshoot 弹性回弹插值 + 涟漪波纹 + 阴影抬升；输入框聚焦高亮主题色边框；底部导航胶囊选中态与图标弹跳。
- **跟随系统颜色**：支持跟随系统深浅色 / 强制深色 / 强制浅色，切换不中断后台正在进行的议会。
- **Material You 动态取色**（Android 12+）：读取系统 `system_accent1_*` 与 `system_neutral*` 调色板，主题与按键色随壁纸变化；也可自选 7 种预设强调色。

### 5. 兼容性设计
- SSE 跨行事件、无空行网关断包、UTF-8 BOM、多段 `content` 数组、思考过程字段（`reasoning_content` / `thinking_delta`）解析。
- 非流式 JSON 回退（接口返回普通 JSON 时不会被误判为 SSE）、429/5xx 退避重试、推理模型不支持 `temperature`/`max_tokens` 参数时自动降级重试。
- 兼容 FileProvider（`content://`）分享与安装授权、Android 8+ 未知来源安装权限引导、Android 11+ `queries` 包可见性、SAF 文件夹导出与 ZIP 分享。

---

## 📂 目录结构

```
aicouncil/
├── AndroidManifest.xml
├── build.sh                      # 手工工具链一键构建脚本（aapt2/javac/d8/zipalign/apksigner）
├── assets/android_tool.dat       # 精简并 gzip 压缩的 android.jar（供手机本地编译类路径解析）
├── libs/ecj.jar                  # Eclipse Java 编译器（首次构建自动下载）
├── src/com/aicouncil/hall/
│   ├── MainActivity.java         # 原生容器、APK 安装与文件打开入口
│   ├── CouncilScreen.java        # 议事页（插件勾选、实时时间线、APK 构建卡片）
│   ├── CouncilEngine.java        # 议事编排、SSE 发言、@@file 解析、APK 自动修复循环
│   ├── AiClient.java             # HttpURLConnection 流式客户端（OpenAI / Anthropic）
│   ├── Ui.java                   # 主题调色板（Material You）、灵动按键与组件工厂
│   ├── SettingsScreen.java       # 自定义模型、服务商配置、外观主题、参数兼容设置
│   ├── PluginUi.java             # 插件中心 UI 与 JSON 导入导出
│   ├── apk/                      # 手机本地原生 APK 编译工具链（纯 Java）
│   │   ├── LocalApkBuilder.java
│   │   ├── AxlWriter.java        # 二进制 AndroidManifest 生成器
│   │   ├── ApkZip.java           # 4 字节对齐 ZIP 打包
│   │   ├── V2Signer.java         # APK v2 签名方案实现
│   │   └── SignerKey.java        # 内置测试签名密钥（正式发布请自行替换）
│   └── plugin/                   # 插件接口、内置插件管理器与原生 PDF 导出
└── res/                          # 图标、字符串与 Adaptive Icon 配置
```

## 🛠 从源码构建

### 方式 A：本地电脑一键脚本（无需 Android Studio）
依赖：JDK 17、Android SDK（`platforms;android-34` 和 `build-tools;34.0.0`）、Python 3。

```bash
export ANDROID_HOME=/path/to/your/android-sdk
./build.sh
# 生成安装包：dist/智创聚核.apk
```

### 方式 B：GitHub Actions 自动构建
本仓库已内置 `.github/workflows/build-apk.yml`。推送到 GitHub 后自动在云端构建，并在 Actions 运行详情页提供 `ZhiChuangJuHe-APK` 安装包下载。

## ⚠️ 安全与免责声明
- 本地编译出的原生 APK 使用项目内置的通用测试证书签名，仅适合个人使用与测试分发；如需正式上架请自行替换签名密钥。
- 本软件包含在本地编译并执行用户输入生成代码的功能，请以测试方式运行生成应用。作者不对模型生成代码的行为承担责任。

## License
MIT License — 见 [LICENSE](LICENSE)。

## v2.8 安全与协作维护说明

- 项目标识更新为「ChatGPT + 豆包共同参与开发」，并明确人类开发者负责最终决策、测试和发布。
- Android 应用关闭系统自动备份，降低配置数据（包括模型 API Key）随设备备份外流的风险。
- 配置文件改为 Android Keystore 保护的 AES-GCM 加密存储；首次读取旧版配置时自动迁移，迁移成功后删除旧明文配置项。此措施主要降低静态数据暴露风险，不能防止已被攻陷设备上的运行时读取。
- 新增 `SECURITY.md`，记录当前源码审查发现、风险等级和发布前检查项。
- 本版本不宣称已完成完整安全认证；请先阅读安全说明，再用于真实密钥或公开分发。
