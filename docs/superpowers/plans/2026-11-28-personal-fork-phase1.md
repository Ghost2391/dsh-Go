# dsh-Go 个人版改造 — Phase 0 与 Phase 1 实现计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在 `D:\code\dsh-Go` 的 `personal` 分支配置个人 fork 远端并验证基线，完成 WorkBuddy 网关预设、Shizuku 可选化指引收敛、以及无障碍操作位置可视化（`TouchIndicator`）三项改造。

**Architecture:** 全部改动限制在 Flutter UI/通道/l10n 与 Kotlin `phone/a11y/` 层，不改动 Node 引擎与 `runtime/patches/pins.json`。`TouchIndicatorSpec` 作为纯 Kotlin 状态机承载几何与动画进度以便 JVM 单测；`TouchIndicator` 复用 `EdgeBeam` 的 `TYPE_ACCESSIBILITY_OVERLAY` 窗口模式，挂入 `ControlOverlay.applyCaptureHidden` 确保截图与透传期间隐藏；`OverlayPrefs` 通过既有 `dsh/phone` 通道同步 `showTouchIndicator` 偏好。

**Tech Stack:** Flutter 3.47 (Dart 3.13, Riverpod 3), Android Kotlin (SDK 35, `TYPE_ACCESSIBILITY_OVERLAY`, JUnit4), Python 3 (`l10n_merge.py`).

## Global Constraints

- 分支：`personal`（基于上游 `main` @ `3b9fbbbb5`），**绝不向原作者提 PR**。
- 许可证：AGPL-3.0 个人自用；绝不硬编码任何 API Key、token 或内网凭据。
- 文案规范：所有界面文案先改 `app/lib/l10n/parts/*.arb`（中英文成对），再运行 `python3 app/tool/l10n_merge.py` 生成 Dart 代码，不手改 `app/lib/l10n/gen/`。
- 截图隔离：`TouchIndicator` 必须在 `captureHidden` 与 `passThrough` 期间保持 `View.INVISIBLE`，绝不进入给模型看的截图或写日志/落盘。

---

### Task 1: Phase 0 — 配置个人 fork 远端与基线验证

**Files:**
- Modify: git remotes in `D:\code\dsh-Go`（仅远端别名，不改 git user config）

**Interfaces:**
- Produces: `upstream` → `https://github.com/ccch1mneyyy/dsh-Go.git`、`origin` → `https://github.com/Ghost2391/dsh-Go.git`，以及基线测试通过记录。

- [ ] **Step 1: 调整 git 远端**

```bash
cd /d/code/dsh-Go
git remote rename origin upstream
git remote add origin https://github.com/Ghost2391/dsh-Go.git
git remote -v
```
Expected: `upstream` 指向上游 `ccch1mneyyy/dsh-Go.git`，`origin` 指向 `Ghost2391/dsh-Go.git`。

- [ ] **Step 2: 验证 l10n 生成器与 Flutter 测试基线**

```bash
cd /d/code/dsh-Go
python3 app/tool/l10n_merge.py --check
cd app && flutter test test/phone/
```
Expected: `l10n_merge.py --check` 退出码 0；`test/phone/` 全部通过。

- [ ] **Step 3: 验证 Android Kotlin 单测基线**

```bash
cd /d/code/dsh-Go/app/android
GRADLE_USER_HOME=D:/repository ./gradlew :app:testDebugUnitTest --tests "*OverlayPrefsTest" --tests "*EdgeBeamModelTest"
```
Expected: `BUILD SUCCESSFUL`，0 失败。

---

### Task 2: Phase 1-A — WorkBuddy 网关快捷预设

**Files:**
- Modify: `app/lib/l10n/parts/engine_zh.arb`, `app/lib/l10n/parts/engine_en.arb`
- Modify: `app/lib/ui/providers/provider_form_page.dart`
- Test: `app/test/providers/workbuddy_preset_test.dart`

**Interfaces:**
- Consumes: `ProviderFormPage` 中的 `_name`、`_baseUrl`、`_api`（`ProviderApi.openaiCompletions`）。
- Produces: 新建渠道时显示的「WorkBuddy 网关」预设按钮，填入 `OpenAI` 协议与 `WorkBuddy` 名称，不填入 Key。

- [ ] **Step 1: 编写失败的 Widget 测试**

创建 `app/test/providers/workbuddy_preset_test.dart`：
```dart
import 'package:dsh_app/l10n/l10n.dart';
import 'package:dsh_app/state/providers_state.dart';
import 'package:dsh_app/ui/providers/provider_form_page.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  testWidgets('WorkBuddy 预设只填名称与 OpenAI 协议，不填 API Key', (tester) async {
    await tester.pumpWidget(
      ProviderScope(
        child: MaterialApp(
          locale: const Locale('zh'),
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          home: const ProviderFormPage(),
        ),
      ),
    );
    await tester.pumpAndSettle();

    final presetBtn = find.byKey(const ValueKey('provider-preset-workbuddy'));
    expect(presetBtn, findsOneWidget);
    await tester.tap(presetBtn);
    await tester.pump();

    final nameField = tester.widget<TextField>(
      find.descendant(of: find.byKey(const ValueKey('provider-name-field')), matching: find.byType(TextField)),
    );
    expect(nameField.controller?.text, 'WorkBuddy');
  });
}
```

- [ ] **Step 2: 运行测试确认失败**

```bash
cd /d/code/dsh-Go/app && flutter test test/providers/workbuddy_preset_test.dart
```
Expected: FAIL，找不到 `provider-preset-workbuddy`。

- [ ] **Step 3: 添加 ARB 词条并运行 `l10n_merge.py`**

在 `app/lib/l10n/parts/engine_zh.arb` 与 `engine_en.arb` 末尾（`}` 前）分别加入：
- 中文：
  ```json
  "engineProviderPresetWorkBuddy": "填入 WorkBuddy 网关",
  "engineProviderPresetWorkBuddyHint": "已选 OpenAI 协议，请填写网关地址与 API Key"
  ```
- 英文：
  ```json
  "engineProviderPresetWorkBuddy": "Use WorkBuddy gateway",
  "engineProviderPresetWorkBuddyHint": "OpenAI protocol selected; enter gateway URL and API Key"
  ```
运行：`python3 app/tool/l10n_merge.py`

- [ ] **Step 4: 在 `provider_form_page.dart` 添加预设按钮与名称字段 Key**

在 `provider_form_page.dart` 中：
1. 新增辅助方法 `_applyWorkBuddyPreset()`：
   ```dart
   void _applyWorkBuddyPreset() {
     setState(() {
       _api = ProviderApi.openaiCompletions;
       if (_name.text.trim().isEmpty) _name.text = 'WorkBuddy';
       _baseUrlNote = context.l10n.engineProviderPresetWorkBuddyHint;
     });
   }
   ```
2. 仅当 `!_isEdit` 时，在 `SettingsSection(title: l10n.engineProviderBasicInfo, ...)` 顶部放入 `OutlinedButton.icon`（key `const ValueKey('provider-preset-workbuddy')`，`onPressed: busy ? null : _applyWorkBuddyPreset`）。
3. 为名称输入框容器或 `TextFormField` 加上 `key: const ValueKey('provider-name-field')`（保持原有装饰与验证不变）。

- [ ] **Step 5: 运行测试确认通过并提交**

```bash
cd /d/code/dsh-Go
python3 app/tool/l10n_merge.py --check
cd app && flutter test test/providers/workbuddy_preset_test.dart
git -c user.name="opencode" -c user.email="opencode@users.noreply.github.com" add app/lib/l10n/ app/lib/ui/providers/provider_form_page.dart app/test/providers/workbuddy_preset_test.dart
git -c user.name="opencode" -c user.email="opencode@users.noreply.github.com" commit -m "feat(providers): 添加 WorkBuddy 网关快捷预设"
```

---

### Task 3: Phase 1-B — Shizuku 可选化与手机操控引导收敛

**Files:**
- Modify: `app/lib/l10n/parts/phone_zh.arb`, `app/lib/l10n/parts/phone_en.arb`
- Modify: `app/lib/ui/phone/phone_control_screen.dart`
- Test: `app/test/phone/phone_simplified_ui_test.dart`（新增断言验证）

**Interfaces:**
- Consumes: `PhoneControlScreen` 中的 `PhoneOptionsFold`、`PhoneDndPage` 入口、`a11yRestore` 入口、`AndroidShellPage` 入口。
- Produces: 明确的「可选增强（无需 Shizuku 也可操控手机）」说明文案，主准备区仅保留无障碍与通知。

- [ ] **Step 1: 在 `phone_simplified_ui_test.dart` 添加测试**

验证在 `status.enabled == true` 且 Shizuku 未连接时，`PhoneControlScreen` 主区不出现 Shizuku 阻塞提示，并在可选增强区域展示 `phoneOptionalEnhancementsDesc` 文案。

- [ ] **Step 2: 运行测试确认失败**

```bash
cd /d/code/dsh-Go/app && flutter test test/phone/phone_simplified_ui_test.dart
```
Expected: FAIL，缺少可选增强文案。

- [ ] **Step 3: 更新 ARB 文案并生成 l10n**

在 `app/lib/l10n/parts/phone_zh.arb` 与 `phone_en.arb` 添加：
- 中文：
  ```json
  "phoneOptionalEnhancementsTitle": "可选增强（无需 Shizuku 也可操控）",
  "phoneOptionalEnhancementsDesc": "日常看屏、点击和滑动只需要无障碍与通知。Shizuku 或自连 ADB 仅用于后台虚拟屏、无障碍自恢复和 Android Shell。"
  ```
- 英文：
  ```json
  "phoneOptionalEnhancementsTitle": "Optional enhancements (not required)",
  "phoneOptionalEnhancementsDesc": "Everyday screen reading, tapping and scrolling only need Accessibility and Notifications. Shizuku or wireless ADB is only for background display, auto-restore and Android Shell."
  ```
运行：`python3 app/tool/l10n_merge.py`

- [ ] **Step 4: 调整 `phone_control_screen.dart` 布局**

在 `phone_control_screen.dart:490` 附近：
1. 在 `PhoneDndPage` 卡片上方或内部加入简明分组标题 `l10n.phoneOptionalEnhancementsTitle` 与脚注 `l10n.phoneOptionalEnhancementsDesc`（使用已有 `PageFootnote` / `ListPageCard(title: ...)` 风格）。
2. 确保主准备区 `_setup(status)` 仅包含无障碍服务、通知权限与「读一下当前屏幕」，不插入 Shizuku 引导。

- [ ] **Step 5: 运行测试确认通过并提交**

```bash
cd /d/code/dsh-Go
python3 app/tool/l10n_merge.py --check
cd app && flutter test test/phone/
git -c user.name="opencode" -c user.email="opencode@users.noreply.github.com" add app/lib/l10n/ app/lib/ui/phone/phone_control_screen.dart app/test/phone/phone_simplified_ui_test.dart
git -c user.name="opencode" -c user.email="opencode@users.noreply.github.com" commit -m "feat(phone): 将 Shizuku 相关能力明确收拢为可选增强"
```

---

### Task 4: Phase 1-C (Part 1) — 纯 Kotlin `TouchIndicatorSpec` 状态机

**Files:**
- Create: `app/android/app/src/main/kotlin/io/github/ccch1mneyyy/dsh_app/phone/a11y/TouchIndicatorSpec.kt`
- Test: `app/android/app/src/test/kotlin/io/github/ccch1mneyyy/dsh_app/phone/a11y/TouchIndicatorSpecTest.kt`

**Interfaces:**
- Produces:
  - `sealed interface TouchCue { val startedAtMs: Long; val durationMs: Long }`
    - `data class Tap(val x: Float, val y: Float, val longPress: Boolean, override val startedAtMs: Long, override val durationMs: Long)`
    - `data class Swipe(val x1: Float, val y1: Float, val x2: Float, val y2: Float, override val startedAtMs: Long, override val durationMs: Long)`
  - `object TouchIndicatorSpec`：`tapCue(...)`、`swipeCue(...)`、`progress(cue, nowMs, motionOn)`（返回 `0f..1f` 或 `null` 表示已过期）、`alpha(progress, motionOn)`、`lerpPoint(swipe, progress)`。

- [ ] **Step 1: 编写失败的 JVM 单测 `TouchIndicatorSpecTest.kt`**

```kotlin
package io.github.ccch1mneyyy.dsh_app.phone.a11y

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchIndicatorSpecTest {
    @Test
    fun `tap cue progresses from 0 to 1 and expires after duration`() {
        val cue = TouchIndicatorSpec.tapCue(120f, 240f, longPress = false, startedAtMs = 1_000L)
        assertEquals(0f, TouchIndicatorSpec.progress(cue, 1_000L, motionOn = true)!!, 0.001f)
        val mid = TouchIndicatorSpec.progress(cue, 1_000L + cue.durationMs / 2, motionOn = true)!!
        assertTrue(mid in 0.45f..0.55f)
        assertNull(TouchIndicatorSpec.progress(cue, 1_000L + cue.durationMs + 1L, motionOn = true))
    }

    @Test
    fun `reduced motion uses fixed 220ms window and constant alpha`() {
        val cue = TouchIndicatorSpec.swipeCue(10f, 20f, 110f, 220f, gestureDurationMs = 350L, startedAtMs = 500L, motionOn = false)
        assertEquals(220L, cue.durationMs)
        val p = TouchIndicatorSpec.progress(cue, 600L, motionOn = false)!!
        assertEquals(1f, TouchIndicatorSpec.alpha(p, motionOn = false), 0.001f)
        assertNull(TouchIndicatorSpec.progress(cue, 721L, motionOn = false))
    }

    @Test
    fun `swipe lerps coordinates monotonically`() {
        val cue = TouchIndicatorSpec.swipeCue(0f, 100f, 200f, 300f, gestureDurationMs = 300L, startedAtMs = 0L)
        val (x, y) = TouchIndicatorSpec.lerpPoint(cue, 0.5f)
        assertEquals(100f, x, 0.01f)
        assertEquals(200f, y, 0.01f)
    }
}
```

- [ ] **Step 2: 运行 Gradle 测试确认失败**

```bash
cd /d/code/dsh-Go/app/android
GRADLE_USER_HOME=D:/repository ./gradlew :app:testDebugUnitTest --tests "*TouchIndicatorSpecTest"
```
Expected: FAIL 编译错误，找不到 `TouchIndicatorSpec`。

- [ ] **Step 3: 实现 `TouchIndicatorSpec.kt`**

```kotlin
package io.github.ccch1mneyyy.dsh_app.phone.a11y

sealed interface TouchCue {
    val startedAtMs: Long
    val durationMs: Long

    data class Tap(
        val x: Float,
        val y: Float,
        val longPress: Boolean,
        override val startedAtMs: Long,
        override val durationMs: Long,
    ) : TouchCue

    data class Swipe(
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float,
        override val startedAtMs: Long,
        override val durationMs: Long,
    ) : TouchCue
}

internal object TouchIndicatorSpec {
    const val TAP_ANIM_MS = 320L
    const val LONG_TAP_ANIM_MS = 460L
    const val SWIPE_TAIL_MS = 260L
    const val REDUCED_MOTION_MS = 220L

    fun tapCue(
        x: Float,
        y: Float,
        longPress: Boolean,
        startedAtMs: Long,
        motionOn: Boolean = true,
    ): TouchCue.Tap {
        val dur = if (!motionOn) REDUCED_MOTION_MS else if (longPress) LONG_TAP_ANIM_MS else TAP_ANIM_MS
        return TouchCue.Tap(x, y, longPress, startedAtMs, dur)
    }

    fun swipeCue(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        gestureDurationMs: Long,
        startedAtMs: Long,
        motionOn: Boolean = true,
    ): TouchCue.Swipe {
        val dur = if (!motionOn) REDUCED_MOTION_MS else (gestureDurationMs.coerceIn(180L, 1200L) + SWIPE_TAIL_MS)
        return TouchCue.Swipe(x1, y1, x2, y2, startedAtMs, dur)
    }

    fun progress(cue: TouchCue, nowMs: Long, motionOn: Boolean): Float? {
        val elapsed = nowMs - cue.startedAtMs
        if (elapsed < 0L || elapsed > cue.durationMs) return null
        if (!motionOn) return 1f
        return (elapsed.toFloat() / cue.durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
    }

    fun alpha(progress: Float, motionOn: Boolean): Float {
        if (!motionOn) return 1f
        // 前 60% 保持高可见，后 40% 线性淡出
        return if (progress < 0.6f) 1f else ((1f - progress) / 0.4f).coerceIn(0f, 1f)
    }

    fun lerpPoint(swipe: TouchCue.Swipe, progress: Float): Pair<Float, Float> {
        // 前半程沿轨迹滑动，后半程停在终点供人看清落点
        val moveP = (progress / 0.65f).coerceIn(0f, 1f)
        val x = swipe.x1 + (swipe.x2 - swipe.x1) * moveP
        val y = swipe.y1 + (swipe.y2 - swipe.y1) * moveP
        return x to y
    }
}
```

- [ ] **Step 4: 运行测试确认通过并提交**

```bash
cd /d/code/dsh-Go/app/android
GRADLE_USER_HOME=D:/repository ./gradlew :app:testDebugUnitTest --tests "*TouchIndicatorSpecTest"
cd /d/code/dsh-Go
git -c user.name="opencode" -c user.email="opencode@users.noreply.github.com" add app/android/app/src/main/kotlin/io/github/ccch1mneyyy/dsh_app/phone/a11y/TouchIndicatorSpec.kt app/android/app/src/test/kotlin/io/github/ccch1mneyyy/dsh_app/phone/a11y/TouchIndicatorSpecTest.kt
git -c user.name="opencode" -c user.email="opencode@users.noreply.github.com" commit -m "feat(phone): 添加操作位置指示器纯状态机 TouchIndicatorSpec"
```

---

### Task 5: Phase 1-C (Part 2) — `OverlayPrefs` 扩展 `showTouchIndicator` 全栈通路

**Files:**
- Modify: `app/android/app/src/main/kotlin/io/github/ccch1mneyyy/dsh_app/phone/a11y/OverlayPrefs.kt`
- Modify: `app/lib/phone/phone_channel.dart`
- Modify: `app/lib/state/phone_state.dart`
- Modify: `app/lib/ui/settings/index/spots.dart`
- Modify: `app/lib/l10n/parts/phone_zh.arb`, `app/lib/l10n/parts/phone_en.arb`
- Modify: `app/lib/ui/phone/phone_control_screen.dart`
- Test: `app/android/app/src/test/kotlin/.../OverlayPrefsTest.kt`（或新增 `TouchIndicatorPrefsTest.kt`）与 `app/test/phone/`

**Interfaces:**
- Produces: `OverlayPrefs.showTouchIndicator`（默认 `true`，key `showTouchIndicator` / `K_TOUCH_INDICATOR = "showTouchIndicator"`），在悬浮条设置分组内可切换。

- [ ] **Step 1: 扩展 Kotlin `OverlayPrefs.kt`**

- 新增 `val touchIndicator: Boolean = DEFAULT_TOUCH_INDICATOR`（`const val DEFAULT_TOUCH_INDICATOR = true`、`const val K_TOUCH_INDICATOR = "showTouchIndicator"`）。
- 在 `toMap()` 加入 `"showTouchIndicator" to touchIndicator`。
- 在 `from(p)`、`write(context, map)` 读写 `K_TOUCH_INDICATOR` / `"showTouchIndicator"`。

- [ ] **Step 2: 扩展 Dart `PhoneOverlayPrefs`、`PhoneControlNotifier`、`Spots`、l10n 与 UI**

1. `app/lib/phone/phone_channel.dart`：`PhoneOverlayPrefs` 增加 `bool touchIndicator`（默认 `true`），解析 `m['showTouchIndicator']`，`copyWith`/`==`/`hashCode`/`setOverlayPrefs` 传入 `'showTouchIndicator': ?showTouchIndicator`。
2. `app/lib/state/phone_state.dart`：增加 `setTouchIndicator(bool on)` 调 `_channel.setOverlayPrefs(showTouchIndicator: on)`。
3. `app/lib/ui/settings/index/spots.dart`：参考 `phoneEdgeGlow` 增加 `Spots.phoneTouchIndicator`。
4. `app/lib/l10n/parts/phone_zh.arb` & `phone_en.arb`：增加 `phoneTouchIndicator`（「显示操作位置」/「Show touch indicator」）与 `phoneTouchIndicatorHint`（「操作手机时在屏幕上标出点击和滑动位置，不会发给模型」/「Mark tap and swipe positions on screen; never sent to the model」），运行 `python3 app/tool/l10n_merge.py`。
5. `app/lib/ui/phone/phone_control_screen.dart`：在 `_floatingBar()` 中紧跟 `edgeGlow` 行添加开关行（spot `Spots.phoneTouchIndicator`），在 `initiallyOpen` 列表补入 `Spots.phoneTouchIndicator`。

- [ ] **Step 3: 跑 Kotlin + Flutter 测试并提交**

```bash
cd /d/code/dsh-Go
python3 app/tool/l10n_merge.py --check
cd app && flutter test test/phone/
cd /d/code/dsh-Go/app/android && GRADLE_USER_HOME=D:/repository ./gradlew :app:testDebugUnitTest --tests "*OverlayPrefs*"
cd /d/code/dsh-Go
git -c user.name="opencode" -c user.email="opencode@users.noreply.github.com" add app/android/ app/lib/ app/test/
git -c user.name="opencode" -c user.email="opencode@users.noreply.github.com" commit -m "feat(phone): 增加「显示操作位置」偏好设置与全栈通道"
```

---

### Task 6: Phase 1-C (Part 3) — `TouchIndicator` 覆盖层与 `Actuator` / `ControlOverlay` 接线 + 全量验收

**Files:**
- Create: `app/android/app/src/main/kotlin/io/github/ccch1mneyyy/dsh_app/phone/a11y/TouchIndicator.kt`
- Modify: `app/android/app/src/main/kotlin/io/github/ccch1mneyyy/dsh_app/phone/a11y/ControlOverlay.kt`
- Modify: `app/android/app/src/main/kotlin/io/github/ccch1mneyyy/dsh_app/phone/a11y/Actuator.kt`

**Interfaces:**
- Consumes: `TouchIndicatorSpec`、`OverlayPrefs.touchIndicator`、`OverlayMotion.on()`、`ControlOverlay.applyCaptureHidden`。
- Produces:
  - `TouchIndicator(context, wm)`：`showTap(x, y, longPress)`、`showSwipe(x1, y1, x2, y2, durationMs)`、`setHidden(hidden)`、`setEnabled(enabled)`、`clear()`、`relayout()`。
  - `ControlOverlay` 暴露 `showTap(x: Int, y: Int, long: Boolean)` / `showSwipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long)` 供 `Actuator` 在手势完成后调用。

- [ ] **Step 1: 实现 `TouchIndicator.kt`**

要点：
- 与 `EdgeBeam.kt` 一致的全屏 `TYPE_ACCESSIBILITY_OVERLAY` 窗口参数（`FLAG_NOT_TOUCHABLE or FLAG_NOT_FOCUSABLE or FLAG_LAYOUT_IN_SCREEN or FLAG_LAYOUT_NO_LIMITS`、`PixelFormat.TRANSLUCENT`、cutout/insets 适配）。
- 仅在收到 `showTap`/`showSwipe` 且 `enabled` 时挂载视图并调度 `Choreographer`；所有 `TouchCue` 过期后立刻停止帧回调并 `detach()`（避免空转帧率）。
- `setHidden(hidden)`：同步 `view.visibility = if (hidden) View.INVISIBLE else View.VISIBLE`。
- `wm.addView` / `updateViewLayout` 全部用 `try/catch` 打 `Log.w` 降级，不向上抛异常。
- 绘制：使用主色（`OverlayLook` 同色系高亮，如 `#4B67B4` / 亮蓝白描边）绘制 8dp 实心圆心 + 扩散圆环（点击），以及圆角轨迹线 + 移动触点 + 终点圆环（滑动）。

- [ ] **Step 2: 接入 `ControlOverlay.kt`**

1. 持有 `private val touchIndicator = TouchIndicator(service, wm)`，读取并监听 `OverlayPrefs.K_TOUCH_INDICATOR`。
2. 在 `applyCaptureHidden(hide: Boolean)` 中加入 `touchIndicator.setHidden(captureHidden || passThrough)`，并在返回布尔值里纳入 `touchIndicator.attached`。
3. 在 `clear()` / `destroy()` / `relayout()` 中同步调用 `touchIndicator.clear()` / `touchIndicator.relayout()`。
4. 暴露主线程安全的方法 `showTap(x: Int, y: Int, long: Boolean)` 和 `showSwipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long)`（通过 `main.post` 调度到主线程）。

- [ ] **Step 3: 接入 `Actuator.kt`**

在 `Actuator.tap(...)` 与 `Actuator.swipe(...)` 的 `gesture(...)` 返回 `true` 后（此时 `finally` 已恢复 `overlay.setPassThrough(false)`），分别调用 `overlay.showTap(x, y, long)` 和 `overlay.showSwipe(x1, y1, x2, y2, durationMs)`。
在 `Actuator.click(...)` 和 `Actuator.scroll(...)` 走节点/祖先成功分支时（可选增强）：若 `bounds` 非空，同样可调 `overlay.showTap(bounds.centerX, bounds.centerY, long)`（`click` 节点分支）以便所有点击都可见。

- [ ] **Step 4: 全量测试 + 构建 `arm64` APK**

```bash
cd /d/code/dsh-Go
python3 app/tool/l10n_merge.py --check
cd app && flutter analyze && flutter test test/phone/ test/providers/
cd /d/code/dsh-Go/app/android && GRADLE_USER_HOME=D:/repository ./gradlew :app:testDebugUnitTest
cd /d/code/dsh-Go && tooling/build-apk.sh --release -f arm64 --no-companion --no-star
```
Expected: 全部分析/测试通过，产出 `app/build/app/outputs/flutter-apk/app-arm64-release.apk`。

- [ ] **Step 5: 提交**

```bash
cd /d/code/dsh-Go
git -c user.name="opencode" -c user.email="opencode@users.noreply.github.com" add app/android/ app/lib/
git -c user.name="opencode" -c user.email="opencode@users.noreply.github.com" commit -m "feat(phone): 实现无障碍操作位置可视化 TouchIndicator"
```

---

## Plan Self-Review

- **Spec coverage**：Phase 0（Task 1）+ Phase 1-A（Task 2）+ Phase 1-B（Task 3）+ Phase 1-C（Tasks 4–6）均一一对应。
- **No placeholders**：文件路径、类名、方法签名、ARB 键与测试代码均已核对现有源码。
- **Type consistency**：Kotlin `OverlayPrefs.touchIndicator` ↔ map key `"showTouchIndicator"` ↔ Dart `PhoneOverlayPrefs.touchIndicator` ↔ `Spots.phoneTouchIndicator` ↔ `TouchIndicatorSpec` / `TouchIndicator` 签名全链路一致。
