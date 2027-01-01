# AI 议事厅 v2.0（纯原生 Android）

纯 Java 原生 View 开发（无 WebView、无网页套壳、无第三方 App 框架），minSdk 24（Android 7.0）～ targetSdk 34（Android 14）。

## 核心能力
1. **多模型议会 + 自定义模型**：13 家预设接口 + 自定义 OpenAI / Anthropic 兼容接口（Key、模型 ID、温度、自定义 Header、自动拉取 `/models` 列表、连接测试）。多个 AI 围绕议题多轮互相讨论，主持人汇总方案，分工用 `@@file` 产出大量文件。
2. **原生 APK 工厂（让 AI 直接造原生 App）**：
   - 启用「原生 APK 工厂」插件后，议员编写 `apk.json` + 纯 Java Activity 源码（`src/包路径/*.java`）。
   - App 在手机本机进程内完成编译打包：**ECJ 4.6.1 编译 `.java` -> `.class` → D8 转 `classes.dex`（`D8.run` 不杀进程）→ 纯 Java 生成二进制 AXML 清单 → 4 字节对齐 ZIP 打包（dex STORED）→ APK Signature Scheme v2 签名**。
   - 编译报错会自动回喂编码议员修复源码并重试（最多 3 轮编译），也可以手动点「重新编译源码生成 APK」。产出的 `.apk` 可一键调起系统安装器安装或分享。
   - 预置签名密钥仅用于内部测试分发（CN=AI Council Generated App）。
3. **插件系统**（模型与设置 → 插件中心）：
   - 内置：原生 APK 工厂（默认开）、PDF 报告导出（默认开，系统 `PdfDocument` 原生绘制）、工程级代码交付、深度调研报告。
   - 支持新建/编辑自定义提示词规则插件、开关启停、JSON 导入（粘贴文本或手机文件选择）、JSON 导出/分享/复制剪贴板。
   - 议事页可按本次议题单独勾选启用插件。
4. **兼容性与 Bug 修复**：
   - 修复设置页添加自定义模型弹窗、服务商配置弹窗的重复 `addView` 闪退。
   - SSE 跨行数据/无空行断包/BOM/多段 content 数组/reasoning 字段兼容；HTTP 429/5xx 指数退避重试；`temperature` / `max_tokens` 参数不被模型支持时自动降级重试；非流式回退。
   - 旋转屏幕/深色模式切换不再中断后台议事与 APK 编译；返回键支持后台继续运行；`.apk` 正确 MIME 与图标预览；ZIP/目录导出排除内部 `meta.json`；安全 FileProvider URI 授权；Android 8+ 未知来源安装权限引导。
5. **安全提示**：本地生成的原生 APK 使用内置通用测试证书签名，仅适合个人使用与内部分享测试。

## 本地构建（电脑端）
- 需要 Android SDK（platforms;android-34，build-tools;34.0.0）与 JDK 17。
- 执行 `./build.sh`（自动从 SDK 取 `d8.jar` 与 `aapt2/zipalign/apksigner`，缺少 `libs/ecj.jar` 时自动从 Maven 下载）。
- `assets/android_tool.dat` 为剥离了 `Code` 属性并 gzip 压缩的 `android.jar`，用于手机端 ECJ/D8 的类路径解析，必须保留在 `assets/` 下。

## v2.1 界面与主题更新
- **灵动按键**：所有主按钮、次级按钮、胶囊按钮与标签圆点均带按压缩放（0.92 倍回弹）与 Overshoot 弹性插值回弹动画、涟漪波纹、按压缩影与微阴影抬升。
- **颜色跟随系统**：支持「跟随系统 / 深色 / 浅色」三种外观模式，切换系统深色浅色会自动即时换肤且不中断正在进行的议会（引擎静态保活）。
- **Material You 动态取色**：Android 12+（API 31+）自动读取系统 `system_accent1_*` 与 `system_neutral*` 颜色，界面主色调、背景与按键颜色随用户手机壁纸自动变化；也可在「模型与设置 → 外观与灵动配色」关闭系统取色并自选 7 种强调色。
- **GitHub 开源工作流**：`.github/workflows/build-apk.yml` 已配置 GitHub Actions 云端自动构建 APK（不会提交本地签名密钥，使用构建时自动生成的临时密钥）。
