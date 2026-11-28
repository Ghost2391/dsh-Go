# dsh-Go 个人版改造 — Phase 0 与 Phase 1 设计规格

日期：2026-11-28  
基线：`main` @ `3b9fbbbb5`（`1.4.1+1`）  
工作分支：`personal`  
适用范围：个人自用 Android APK 侧载（不向原作者提 PR）

---

## 1. 背景与分期边界

本改造在 `D:\code\dsh-Go` 上建立个人维护分支，目标是在保留 dsh-Go 现有无障碍手机操控与聊天底座的前提下，逐步适配 WorkBuddy 网关生态并补齐交互细节。

整个工作按风险与依赖拆成三个独立阶段，各自单独出 spec 与实现计划：

- **Phase 0 + Phase 1（本文档）**：个人分支基线构建、WorkBuddy OpenAI 网关接入、Shizuku 可选化收敛、手机操作位置可视化。特点是**不修改 Node 引擎和 `runtime/patches/pins.json`**，只触及文档/配置/Flutter UI/Kotlin `phone/a11y/`。
- **Phase 2（后续单独 spec）**：在 Dart 层接入 `workbuddy2api-panel` 的 `/panel/api/*` 接口，增加账号列表、单号/全量签到、积分余额与历史页。
- **Phase 3（后续单独 spec）**：混合移植上下文与技能管理——技能库移植到原生层并通过 `dsh/phone` 暴露；按任务边界分组的上下文压缩与 `search_history` 以独立 Node 补丁方式接入并登记 `pins.json`；上下文用量与步骤时间线在 Dart 侧展示。

### 许可证与上游同步边界

- `dsh-Go` 采用 **AGPL-3.0**。个人自用不触发分发义务；若将来把修改后的 APK 分发给他人，必须按 AGPL-3.0 一并公开修改后的完整源码并保留许可证与版权声明。
- 上游 `github.com/ccch1mneyyy/dsh-Go` 明确不接受外部 PR（见 `AGENTS.md`）。本分支不向上游提 PR；后续如需跟进上游发布，在 `personal` 分支上合并上游 `main`。

---

## 2. Phase 0：分支、远端与基线构建

### 2.1 Git 远端与分支约定

- 若配置个人 fork 远端，保留 `upstream` 指向上游 `ccch1mneyyy/dsh-Go`，`origin` 指向个人 fork；所有本地改动只提交在 `personal` 分支，`main` 保持与上游同步的干净镜像。
- 若涉及界面文案改动，严格修改 `app/lib/l10n/parts/*.arb`（中英文成对）并运行 `python3 app/tool/l10n_merge.py` 生成产物，不手改生成的 `app_localizations*.dart`。

### 2.2 基线构建验证

在开始任何代码修改前，用本地工具链验证基线可直接产出 APK：

```bash
cd /d/code/dsh-Go
tooling/build-apk.sh --release -f arm64 --no-companion --no-star
```

若本机需要调试安装且不覆盖已安装的正式包，可加 `--side` 或 `--debug`。验收标准是产出可安装的 `arm64` APK 且原仓库 Dart/Kotlin 单测无失败。

---

## 3. Phase 1-A：WorkBuddy 网关接入

### 3.1 设计决策

`dsh-Go` 在 `app/lib/ui/providers/`（`providers_page.dart`、`provider_form_page.dart`、`provider_model_page.dart`）已原生支持「自定义 OpenAI 兼容渠道」：支持填 Base URL、API Key、点击「获取模型」拉取 `/v1/models`，并为每个模型独立设置上下文长度（32K–1M）、最大输出、图片输入与思考档位。

因此网关接入**以零代码配置为主，代码层面只做可选的轻量预设**，不修改请求协议、不另造客户端。

### 3.2 轻量预设（可选但推荐）

在 `provider_form_page.dart` 的新建渠道表单中提供一个「WorkBuddy 网关」快捷填入入口（按钮或预设项）：

- 预填项：
  - 兼容协议：`OpenAI`
  - 名称：`WorkBuddy`
  - Base URL 占位提示：`http://<主机>:8080/v1`（可编辑，不硬编码内网 IP 或端口）
- **绝不预填或硬编码任何 API Key**，Key 仍由用户手填并走原有安全存储。
- 不改变渠道数据结构与主机持久化格式，保证与上游引擎配置完全兼容。

---

## 4. Phase 1-B：Shizuku 可选化与指引收敛

### 4.1 现状核实

源码核实表明，`dsh-Go` 的主屏操控（读屏、`collect`、点击、输入、滚动、系统按键、基于无障碍截图的 `tap_xy`、`open`、系统 `intent`、剪贴板、日历、通知）**已完全不依赖 Shizuku**。Shizuku（含 Sui / 自连 ADB / root）仅用于四个相互独立的高级能力：

1. Android 14+「不打扰模式」后台虚拟屏（`phone/background/BackgroundPolicy.kt`）
2. 无障碍服务被系统关闭后的自动恢复（`phone/a11y/A11yKeeper.kt`、`SecureSettingsGrant.kt`）
3. `android_shell`（`phone/shell/AndroidShellController.kt`）
4. 特权静默自更新（`update/privileged/PrivilegedSelfUpdater.kt`）

### 4.2 改动范围

本项只调整 Flutter 手机操控设置页（`app/lib/ui/phone/phone_control_screen.dart` 及相关子页）与对应 `app/lib/l10n/parts/*.arb` 文案：

1. **主准备区只保留必选项**：在手机操控主开关下方的准备清单中，主屏操控的必选项只显示「无障碍服务」与「通知权限」；不出现 Shizuku / ADB 必选提示或阻塞门槛。
2. **「可选增强（无需也可操控手机）」分组**：把「不打扰模式」「自动恢复无障碍」「Android Shell」明确收拢在可折叠的增强分组下，每项附带一句收益与前置条件说明（例如：“关闭 Shizuku 不影响日常看屏与点按；仅后台虚拟屏、无障碍自恢复与 Shell 需要”）。
3. **未连接时的降级文案**：当上述三项之一在未连接 Shizuku/ADB 时被打开，只提示“需要 Shizuku 或自连 ADB，不影响主屏操控”，并提供直接返回主屏操控的通道，不阻塞设置流程。

---

## 5. Phase 1-C：操作位置可视化（TouchIndicator）

### 5.1 目标

在现有「屏幕边缘光带（`EdgeBeam`）」和胶囊文字（「点「发送」」）之外，让用户在手机操控执行点击或滑动时，**在屏幕真实坐标处直观看到触点与轨迹**；同时严格保证该视觉层不干扰被操作应用、不响应触摸、不进入给模型的截图。

### 5.2 架构与组件职责

在 `app/android/app/src/main/kotlin/io/github/ccch1mneyyy/dsh_app/phone/a11y/` 新增两个职责单一的小组件：

1. **`TouchIndicatorSpec.kt`（纯 Kotlin 状态与几何，可 JVM 单测）**
   - 定义指示事件：
     - `Tap(x: Float, y: Float, longPress: Boolean, startedAtMs: Long)`
     - `Swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long, startedAtMs: Long)`
   - 计算任意时刻 `nowMs` 的归一化动画进度（点击：0..320ms，长按：0..duration+240ms；滑动：0..duration+260ms），以及是否已过期可移除。
   - 纯函数可独立做边界与时间轴单测，不依赖 Android `View`/`WindowManager`。

2. **`TouchIndicator.kt`（Android 覆盖层窗口）**
   - 复用与 `EdgeBeam.kt` 相同的全屏窗口参数：`TYPE_ACCESSIBILITY_OVERLAY`、`FLAG_NOT_TOUCHABLE or FLAG_NOT_FOCUSABLE or FLAG_LAYOUT_IN_SCREEN or FLAG_LAYOUT_NO_LIMITS`、`PixelFormat.TRANSLUCENT`、Cutout 适配与 `setFitInsetsTypes(0)`。
   - 仅在有活动指示动画时才挂载视图或调度 `Choreographer` 帧回调；动画结束后立刻停止帧调度，任务结束或权限关闭时 `removeView` 清理。
   - **渲染规则**：
     - 点击：在 `(x, y)` 画主色/高对比圆心（约 8dp）与向外扩散并淡出的圆环涟漪（8dp → 28dp）；长按在圆心外多一圈静态蓄力环。
     - 滑动：画起点圆点、带圆角端点的轨迹线、沿轨迹随时间移动的触点圆与终点箭头/光晕，随后整体淡出。
     - 尊重系统「移除动画」（`OverlayMotion.on()`）：关闭动画时改为显示静态圆环/线段 220ms 后直接移除，不做插值帧循环。
   - **安全与截图隔离**：
     - 提供 `setHidden(hidden: Boolean)`，接入 `ControlOverlay.applyCaptureHidden`（与 `beam.setHidden(captureHidden || passThrough)` 同位置）。任何全屏截图或手势透传期间强制设为 `View.INVISIBLE`，确保指示图形绝不会进入给模型看的图片或影响控件命中。
     - **不写日志、不进对话上下文、不落盘**。

### 5.3 注入点与数据流

所有物理触控最终都经过 `Actuator.kt`：

- `Actuator.tap(x, y, long, ...)`：在 `gesture(...)` 完成派发并解除 `passThrough` 透传后触发 `TouchIndicator.showTap(x, y, long)`。这样设计有两个原因：一是手势注入期间不与目标应用抢触摸，二是紧随手势结束展示约 300ms 涟漪，用户肉眼可见刚刚点击的位置，同时下一次截图前仍会被 `captureHidden` 隐藏。
- `Actuator.swipe(x1, y1, x2, y2, durationMs, ...)`：同样在手势完成并解除透传后触发 `TouchIndicator.showSwipe(x1, y1, x2, y2, durationMs)`，画出刚刚划过的轨迹与终点指示并淡出。
- `Actuator.coordinateStart(...)`：通过显式回调通知（仅用于 `tap_xy` 坐标手势的视觉反馈，不改变 `CoordinateDispatch` 状态机与 `InjectGuard` 语义）。

若 `TouchIndicator` 开关关闭，回调直接 no-op，不创建窗口。

### 5.4 设置项与通道持久化

- `OverlayPrefs.kt`：新增布尔偏好 `showTouchIndicator`（key: `show_touch_indicator`，默认 `true`），纳入 `OverlayPrefs.from` / `write` 与 `SharedPreferences` 监听列表。
- Flutter 通道与状态：
  - `app/lib/phone/phone_channel.dart`：读取/写入 `showTouchIndicator`（沿用现有 `getOverlayPrefs` / `setOverlayPrefs`）。
  - `app/lib/state/phone_state.dart`：暴露字段与 setter。
  - `app/lib/ui/phone/phone_control_screen.dart`（悬浮条/视觉反馈设置区域）：增加「显示操作位置」开关与说明文案（“操作手机时在屏幕上标出点击和滑动位置，不会发给模型”），同步 `app/lib/l10n/parts/*.arb` 中英文词条。

### 5.5 错误处理与边界条件

- `WindowManager.addView` / `updateViewLayout` 异常捕获并打 `Log.w`，降级为静默不显示，**绝不影响 `Actuator` 的动作返回值与任务执行**。
- 熄屏、服务断开、任务停止时由 `ControlOverlay` 一并清理 `TouchIndicator` 的动画与视图，防止残留覆盖层。
- 后台虚拟屏模式（`background: true`）下主屏无 `Actuator` 物理手势注入，不触发主屏 `TouchIndicator`。

---

## 6. 测试与验收标准

### 6.1 自动化测试

- **Kotlin JVM 单测**：
  - `TouchIndicatorSpecTest`：验证点击/长按/滑动进度计算、插值边界（`t < 0`、`t = 0`、`t > end`）、过期清理、关闭动画时的静态时长。
  - `OverlayPrefsTest`（或现有测试扩展）：验证 `show_touch_indicator` 默认为 `true` 及读写往返。
- **Flutter 单测**：
  - `phone_control_screen` / `phone_state` 相关测试：验证「可选增强」分组文案在未授权 Shizuku 时不阻塞主屏开关，以及「显示操作位置」开关读写通道正确调用。
  - 跑通 `python3 app/tool/l10n_merge.py --check`。

### 6.2 真机验收标准（Phase 1 完成口径）

1. **构建安装**：`tooling/build-apk.sh --release -f arm64 --no-companion --no-star` 成功构建并安装到测试机。
2. **网关对话**：在「设置 › 模型 › 添加渠道」选择 WorkBuddy 预设（或手动选 OpenAI），填入网关地址与 Key 后可成功拉取模型列表并完成一次对话。
3. **无 Shizuku 运行**：在未启动/未安装/未授权 Shizuku 的情况下，仅开启无障碍与通知权限，能正常完成「读屏 → 点击 → 滑动」任务；设置页清晰标注 Shizuku 属于可选增强。
4. **操作可视化**：执行点击与滑动时，屏幕上出现清晰的触点圆环与滑动轨迹；触发模型截图时，截图中不包含该指示图形；关闭「显示操作位置」开关后不再绘制。
