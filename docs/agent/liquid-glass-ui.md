# 液态玻璃、高刷性能与 UI 交互专题规范

> 仅在修改悬浮底栏、液态玻璃材质/物理动效、高刷性能、Vico 3 图表、日历组件或软键盘焦点时阅读。

## 1. 液态玻璃实例预算与材质统一

- **实例预算**：液态玻璃仅用于悬浮底栏（左侧 4-Tab 胶囊 + `tabsBackdrop` 组合折射滑块 + 右侧圆形 `+` 按钮）及关键悬浮控件；**严禁**在 `LazyColumn` / `LazyVerticalGrid` 列表项内部使用 `drawBackdrop` 或模糊。
- **左右同源材质**：左侧 4-Tab 胶囊与右侧 `+` 按钮共享 `DockGlassMaterialSpec`（`4.dp` 轻雾化模糊、`lens(20.dp, 24.dp)`、中性玻璃底色）；CTA 层级通过前景 `+` 强调色体现，禁止给右侧玻璃另加彩雾。
- **API 26–33+ 三级降级**：所有 `RuntimeShader`（API 33+）与 `RenderEffect`（API 31+）特效必须走 `resolveEffectiveGlassTier`，保留 `LIGHT_BLUR` 与 `SOLID` 降级路径。

## 2. 悬浮底栏三层结构与手势防坑

`SplitLiquidGlassDock.kt` 中 `LiquidGlassTabBar` 内部结构必须保持以下不变量：

1. **公共手势父容器**：`wholeBarDragModifier`（`PointerEventPass.Initial` + `touchSlop` 门限）与 `interactiveHighlight.gestureModifier` 必须挂在包裹 Layer A / B / C 的共同父 `Box` 上，确保 `FULL_LIQUID`、`LIGHT_BLUR`、`SOLID` 三档拖拽行为完全一致。
2. **Layer B 严禁可交互**：隐形 `alpha(0f)` 折射采样副本（`tabsBackdrop`）只用于光学采样，必须传 `interactive = false` 且加 `.clearAndSetSemantics {}`，绝不能附带 `.clickable`。
3. **同步拖拽锚点与惯性不被打断**：
   - `DampedDragAnimation` 使用同步 `dragValue` 累加指针增量（禁止在 120/144Hz 回调里读取异步 `valueAnimation.targetValue` 导致丢帧增量）。
   - `onDragStopped` 直接调用 `animateToValue(targetIndex, initialVelocity = releaseVel)`；禁止另起 `snapshotFlow { currentIndex }` 再次调用无初速度的 `animateToValue` 冲掉甩动惯性。
4. **左右对称果冻物理**：
   - 位置在拖拽期走高响应跟踪弹簧，松手/点按期走欠阻尼惯性弹簧（`dampingRatio = 0.68f`）并配合 `projectFlingTargetTab` 做甩动目标预测。
   - 独立形变弹簧 `stretchAnimation`（`dampingRatio = 0.42f`、`visibilityThreshold = 0.002f`）由无符号速率 `abs(velocity)` 驱动，通过 `computeSymmetricJellyScale` 保证左右完全对称的滑行拉长与急停压扁回弹。
5. **被动高亮不消费事件**：`InteractiveHighlight` 的 `inspectDragGestures` 仅作被动视觉观察，**严禁 `change.consume()`**，且遇到已被 `wholeBarDragModifier` 消费的拖动事件时不得取消高光。

## 3. 120Hz / 144Hz 性能、触感与焦点规范

- **零重组动效**：高频位移、缩放、透明度、形变一律在 Layout / Draw 阶段（`graphicsLayer { }`、`offset { }`）读取状态；`UiState` 与列表模型标记 `@Immutable`；`LazyColumn` 必设稳定 `key` 与 `contentType`。
- **双通道独立触感与边缘轻震**：`DreamAppShell` 分别提供 `LocalHapticFeedback`（「底栏与控件触感」）与 `LocalScrollEndHapticsEnabled` + `LocalSystemHapticFeedback`（「列表触顶/触底轻震」）；底栏 `remember` 闭包内必须用 `rememberUpdatedState(LocalHapticFeedback.current)` 读取以实时响应开关变化；主列表统一挂 `.dreamScrollEndHaptic()`（因 `MiuixTheme` 已全局提供 `MiuixOverscrollFactory`，切勿再叠加 `.overScrollVertical()`）。
- **软键盘防压扁与焦点协同**：含 `TextField` 的 `OverlayDialog` 统一采用「`weight(1f, fill = false).verticalScroll(...)` 表单区 + 固定 `heightIn(min = 46.dp)` 底部按钮行」避免键盘压扁按钮；`RecordEditorSheet` 备注框须配置 `ImeAction.Done` 并在点击自定义键盘/控件或收起键盘时立即 `focusManager.clearFocus(force = true)`。
- **Vico 3 防闪退**：月度 `LineCartesianLayer` ↔ 年度 `ColumnCartesianLayer` 切换必须用 `key(period)` 隔离 `CartesianChartHost`，`StatsViewModel` 用单个 `flatMapLatest` 原子发射查询参数与快照。
- **KernelSU 柔光顶卡、Monet 引擎与资产循环弧线翻卡堆**：
  - `DreamTheme` 统一驱动 Miuix `ThemeController`（6 档 `ColorSchemeMode` × 强调色 `keyColor` × 9 种 `ThemePaletteStyle` × `Spec2021`/`Spec2025`），并将 `MiuixTheme.colorScheme.primary` 动态注入 `DreamSemanticColors.accentBlue`。
  - `HeroStatusCard` 基于 `MiuixTheme.colorScheme` 派生低饱和 Tonal 容器色并使用 `PressFeedbackType.Tilt`；主卡点击进统计、右上角预算胶囊专门设预算。
  - `WalletCardDeck` 采用原创「循环弧线翻卡堆」（`WalletDeckPhysics`，最多 3 层卡背微边，上/下滑沿顶部正弦弧无限循环翻卡，顶点 `t = 0.5` 交接层级零闪跳），卡片舞台独占垂直手势，下方常驻联动显示焦点账户快捷操作与最近 3 笔流水。
- **聚光灯引导与原生 `miuix-nav` (`NavDisplay`) 导航栈**：
  - `OnboardingAnchorRegistry` 仅在 `isCapturing == true` 时递增 `revision`；跨 Tab 切换保留 `lastValidCutout`，第 6 步自动滚动设置列表且高亮框封顶 44% 视口防重叠。
  - 二级页面栈统一由 `top.yukonga.miuix.kmp:miuix-nav-android:0.9.4` 的 `NavDisplay` + `rememberNavSystemCornerRadius()` 驱动（临界阻尼弹簧 + 整像素对齐 + `-25%` 视差 + 零跳闪 1:1 预测性返回）；`DreamRoute.Main` 内严格保持 `Layer 1`（`layerBackdrop`）与 `Layer 2`（`SplitLiquidGlassDock`）为兄弟节点，支持「整页滑出揭开 / 缩放悬浮预览 / 关闭预测性动画」三档可选。
- **高刷验收工具**：保留 `HighRefreshRateController` 与设置页可选 `FpsOverlayHud`。
