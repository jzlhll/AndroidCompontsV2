# AndroidCompontsV2 彻底单 Activity 化方案

## 1. 目标与范围

每个 app 使用一个继承 `AbsNav2Activity` 的主业务宿主，在 Manifest 中配置 `android:launchMode="singleTask"`。桌面启动、外部分享、通知和闹钟等已有入口由主宿主接收。宿主内的 ViewBinding 和 Compose 业务页面通过同一个 Fragment Navigation 2 图导航。独立 SDK/RN Activity 可按其原有方式启动和退出。

范围覆盖 `settings.gradle` 中的十个应用模块，包括已有单 Activity 或 Navigation 3 的应用。对这些应用，“统一 AbsNav2”也包括迁移页面宿主和返回状态。系统相册、权限授权、设置页等系统或其他 app 提供的界面继续按其 Activity Result 契约调用。

沿用 `21557a14` 对 `app`、`jobstudy`、`mydroid` 的启动调整，由主 Activity 使用现有主题并在 `super.onCreate()` 前调用 `installSplashScreen()`。分享导入进度属于业务 UI，直接显示在主宿主内。

## 2. 架构模块与对外操作

### 无 Binding 的 Nav2 宿主

目标继承链为 `MyDroidActivity → AbsNav2Activity → AbsActivity → AppCompatActivity`。其他 app 的主 Activity 沿用同一结构。`AbsNav2Activity` 去掉 `VB : ViewBinding` 泛型，直接继承 `AbsActivity`。主宿主只需提供布局和 NavHost 容器的资源 ID，例如：

```kotlin
class MyDroidActivity : AbsNav2Activity(R.layout.activity_my_droid, R.id.myDroidNavHost)
```

- **宿主创建。** 基类在 `super.onCreate()` 后执行 `setContentView(layoutResId)`，通过容器 ID 取得 XML 声明的 `NavHostFragment`，提供实例级只读 `navController`。保留 FragmentManager 默认状态恢复、页面 Insets 和系统栏策略。图由 XML 的 `app:navGraph` 装载，配置变化和进程重建时使用 FragmentManager 恢复的宿主与页面，避免重复创建或重设图。
- **mydroid 迁移。** 保留 `activity_my_droid.xml`、`myDroidNavHost`、`app:defaultNavHost="true"` 和现有导航图。移除 `ActivityMyDroidBinding` 泛型参数、手动查找 NavHost 和重复的 controller getter。应用继续负责 Splash、外部 Intent、常亮等策略。页面级 IME 策略由基类从当前 NavHost 页面读取，保留 `isAutoHideIme()` 行为。
- **页面依赖。** XML 业务页面继续按需使用 `BindingFragment`，Compose 页面继续使用自己的 Screen。宿主指定首页 destination ID 供 `clearToHome()` 使用。`Module-AndroidUi` 通过 `api(libs.androidx.navigation.fragment.ktx)` 暴露公共签名使用的 Nav2 类型。可复用页面由所属 module 提供 destination 或子图，app 主图按需引入。

### 页面导航操作

在 `AbsNav2Activity.kt` 旁增加 `Nav2PageUtil.kt`，用顶层扩展公开下表中的操作。业务 Fragment 从当前宿主调用；Compose 页面通过回调表达取消、完成或打开页面。框架内部处理目标 entry、结果与生命周期。`Module-AndroidCommon` 保持独立，`Globals` 不保存 Activity 列表或 NavController。

| 业务操作 | 语义 | 示例，当前栈为 首页 → A → B → C → D |
|---|---|---|
| `finishPage()` | 关闭当前页；在首页沿用宿主的系统返回行为 | 回到 C |
| `finishPage(closeCaller = true)` | 关闭当前页及直接上一业务页；首页始终保留 | 关闭 D、C，回到 B |
| `clearTo(destinationId, inclusive = false)` | 弹到最近一次入栈的指定页面；inclusive 决定是否连同目标一起关闭 | `clearTo(B)` 回到 B；`clearTo(B, true)` 回到 A |
| `clearToHome()` | 清除首页上方的业务页面；在首页调用时直接成功 | 只剩首页 |
| `completeFlow(result)` | 完成已由发起方声明的流程，一次回到约定接收页；无返回数据时可省略 result | D 完成，直接回到 A |

**边界约定。** `clearTo` 的目标已在栈顶且需保留时返回成功；目标不在当前活动栈时返回失败，保留原页；要求连同首页弹出时按保留首页处理。已退出流程的异步回调不得影响新页面。导航在主线程、宿主可提交 Fragment 事务时执行。重复点击完成只处理一次。框架复用当前导航记录和请求状态，无需另建页面栈。任意多页连退都发生在当前页退出时；无需实现“保持 D 显示，同时从中间摘掉 B”。

### 独立 SDK/RN Activity 的返回

独立 Activity 由 Android 任务栈管理。公共导航层只操作当前宿主的 Nav2 返回栈，`clearToHome()` 只清理宿主内的页面。外部 Intent 再次启动已有的 `singleTask` 主宿主时，系统会结束同一任务中位于宿主上方的 Activity，再将 Intent 交给 `onNewIntent()`。系统结束这些 Activity 本身不代表业务成功。

以 `首页 → A → B` 中 B 打开独立 SDK/RN Activity 为例，普通返回后停在 B。仅当该业务要求成功后连带退出时，由 B 根据 Activity Result、SDK 回调或本次业务可核实的完成状态作决定。确认成功且 B 仍是本次请求的当前页时，调用一次 `finishPage()` 回到 A。取消、结果未知或旧请求回调均不触发连退。框架无需为此增加跨 Activity 的关闭协议或栈顶追踪。

### 宿主内的流程结果与连带返回

以 A 发起选择流程 `B → C → D` 为例：

1. **入口声明。** A 在进入 B 时声明完成后的接收页和可选的结果键。有多个中间页的可复用流程使用命名的嵌套导航图。框架按本次流程图实例保存返回约定，可用该实例的 `SavedStateHandle` 承载。回调在接收页按生命周期重新绑定，跨重建保存的是结果和约定。
2. **普通前进。** B 打开 C、C 打开 D 均使用普通 `navigate`。中间页面无需传递 A 的 ID、结果回调或返回层数。D 无需特殊启动，也无需预先弹出 C。
3. **取消与完成。** D 取消执行 `finishPage()`，回到 C。D 完成执行 `completeFlow(result)`；框架验证当前页仍属于该流程，将小型可保存结果定向交给 A，再弹出流程图及其内容。A 恢复到可交互状态后消费并移除结果。文件、Bitmap 等由仓库保存，只回传 URI 或记录 ID。若仅需连带直接调用页，可直接使用 `finishPage(closeCaller = true)`。
4. **重复目的地。** `clearTo(id)` 明确匹配最近的同 ID 目的地；流程完成按本次流程边界定位。实现 `closeCaller` 时按当前和直接上一业务页的实际记录计算，跳过图节点；对于同 ID 页面连续入栈的情形，按这两个实际页面执行受控弹出。覆盖同页打开同页、流程嵌套和返回根页的情况，避免仅按类名或固定层数匹配。

### 系统返回与页面拦截

- **普通返回。** 删除 `AbsFragment.onCreate()` 中为每个 Fragment 注册的默认回调（现位于 `AbsFragment.kt` 第 31 行附近）。普通页面由 NavHost 处理系统返回，根页面沿用系统的任务返回行为。`AbsNav2Activity` 不注册常驻的兜底回调。`AbsActivity.finish()` 当前仅处理旧 Activity 的退出动画，待旧壳及其动画调用方迁完后清理。
- **页面拦截。** 只有需要消费返回的页面才注册回调。View 页面在 `onViewCreated` 中使用 `OnBackPressedDispatcher.addCallback(viewLifecycleOwner, callback)`，随当前页面及局部状态切换 `isEnabled`。Compose 页面按同一条件启用 `BackHandler`。页面嵌在 ViewPager 等容器中时，只有正在交互的子页可消费返回。已有的 `SendMediaPreview` 仅在预览打开时启用回调，可直接沿用。
- **确认退出。** 业务页面自己的返回按钮若表示用户请求返回，就调用宿主的 `onBackPressedDispatcher.onBackPressed()`，使手势与按钮经过相同的拦截。退出已经确认、裁剪结果已提交或流程已经完成时，直接执行一次 `finishPage()` 或 `completeFlow(result)`；再次分发返回请求会重复触发确认。弹窗取消只关闭弹窗。
- **现有调用方。** `ConnectToHostFragment` 在设置面板打开时先收起面板，有活动传输时先确认，确认后按现有逻辑等待必要的停止操作再退一页。面板正在关闭或页面正在离开时防止重复退出。`AutoStartFragment` 仅在有定时任务时保留五秒内再次返回的判断。两处迁移后，删除 `customBackAction`、`customBackActionEnable` 及各页为规避默认回调而设置的 `false`。旧壳普通页面的默认返回由 Android 关闭其宿主。

### 工具栏由页面自行实现

每个业务页面决定是否显示工具栏，并在自己的 XML 或 Composable 中实现标题、菜单、返回按钮、样式和事件。架构 module 只提供页面导航能力。宿主及页面基类直接使用页面根 View，不预留工具栏位置。公共选择页、日志页若需要标题或操作按钮，也在其具体页面内部实现。已有 app 内业务组件可继续使用，例如 child-monitor 的 `MonitorToolbar`。

| 清理范围 | 实施要求 |
|---|---|
| 组件和管理类 | 删除 `YourToolbar`、`CustomToolbar`、`ToolbarManager`、`ToolbarMenuManager`、`TitleAndMenuManager`。各页按原需求接管菜单项、动态显隐、点击和返回。工具栏仅随所属页面展示，不向公共 module 提供新的管理器、基类或 Compose 工具栏封装。 |
| 基类和绑定 | `BindingFragment` 改为继承已有的 `ViewFragment`，保持 `binding`、页面根 View 和 `onBindingCreated` 的时序。迁移期若旧 Activity 仍依赖 `BindingActivity`，暂时让它直接继承 `ViewActivity`。主宿主统一改继承 `AbsNav2Activity` 后，核对剩余调用并删除无调用的旧 Activity 基类。移除 `ViewToolbarActivity`、`ViewToolbarFragment`、`IHasToolbar`、`YourToolbarInfo` 及 `ToolbarUtil.kt` 中的布局包装和绑定扩展。迁完所有对 `toolbarInfo()`、`realRoot` 和框架 `toolbar` 属性的访问。 |
| 布局和资源 | 迁移 `toolbar_normal.xml`、`toolbar_activity_layout.xml`、`YourToolbar` 专属 attrs，以及 `Module-AndroidColor` 中 `toolbar_style.xml` 的调用方后删除这些公共资源。原 XML 引用 `CustomToolbar` 的页面改用业务布局中的标准控件。`Module-Nested` 从 `nested_indicator_layout.xml` 移除 `myToolbar`，调整内容区和进度指示器的顶部约束；删除 `AbsNestedIndicatorFragment.hasToolbar()` 及 `CropEntryFragment` 的对应实现，保留原有下拉刷新行为。 |
| 页面迁移 | 覆盖 `Module-AndroidUi` 选择列表、`Module-AndroidLogSystem` 日志页，以及 app、jobstudy、autoClickFloat、appMultiMedia、mydroid 中的 Kotlin 与 XML 调用点。仅需要菜单的页面直接绑定自己的菜单；原先无工具栏的页面保持内容布局。 |

## 3. mydroid 分享直接进入 MyDroidActivity

| 时机 | MyDroidActivity 的行为 |
|---|---|
| 桌面启动 | 打开或恢复原导航图，默认首页为 `myDroidAllFragment` |
| 外部分享冷启动 | 主宿主建立或恢复导航图，同时接收分享并开始导入；首页作为业务栈底 |
| 运行中再次分享 | 已有主宿主从 `onNewIntent` 接收新批次，先保留当前业务页面 |
| 最新批次成功且宿主可导航 | 打开 `sendListSelectorFragment`，同一次导航 `popUpTo(myDroidAllFragment, inclusive = false)`，传入 `KEY_AUTO_ENTER_SEND_VIEW` |
| 空输入、非法 URI、自身分享或导入失败 | 保留现有提示和已提交数据，结束本次进度；热启动留在原页，冷启动留在首页 |

- **系统入口。** 将 `ShareImportActivity` 的 `SEND`、`SEND_MULTIPLE`、`DEFAULT` 和现有 MIME 过滤移到已导出的 `MyDroidActivity`。`MyDroidActivity` 沿用主宿主统一的 `singleTask` 配置。首次启动与 `onNewIntent` 共用解析函数，每份新投递独立处理；Activity 重建时恢复已有任务或完成状态，避免重放旧 Intent。
- **文件导入。** 优先读 `EXTRA_STREAM`，为空时回退到 `ClipData`。沿用 `content` scheme 校验、批内去重、自身来源检查。在临时授权有效时立即调用 `GlobalShareInRepoObj.addShareInUris(..., FROM_SHARE_IN)`，由既有仓库复制、提交和回收文件。宿主级 ViewModel 持有导入 Job；保留旧逻辑的串行等待和“最后一个任务决定跳转”，新分享不能取消已经接收的上一批文件。
- **状态恢复。** 存储提交和页面跳转分开。旋转后新视图接续进度；处于后台或 Fragment 状态已保存时延后导航。进程重建后以仓库已提交记录核对完成状态，已提交批次不重复导入。未完成且已失去临时授权时清理未提交副本，提示重新分享。落地时用现有导入批次标识关联提交与待导航状态。
- **收尾。** 在 mydroid 内复用同一个 `openSendSelector` 导航入口，覆盖外部分享和 `ReceiveFromH5FileListFragment` 的导入操作。删除 `ShareImportActivity`、其 Manifest 声明和仅供中转的 `ACTION_OPEN_SEND_SELECTOR`，同步更新 `mydroid/README.md`。导入错误分支直接结束本次请求，不能沿用旧入口的 `finish()` 关闭主宿主。

## 4. 逐应用落点

| 应用模块 | 现有入口 | 迁移落点 |
|---|---|---|
| `mydroid` | `MyDroidActivity` 已继承 `AbsNav2Activity` | 首个落地。复用现有图，合并分享入口，统一返回、发送列表和窗口策略 |
| `app` | `EntryActivity` 按 Fragment 类打开演示页 | 将演示菜单作为首页，注册演示 destination；将动态类或 Koin 启动映射到已注册目的地 |
| `jobstudy` | `MainActivity` 承载 ViewPager2 和底部栏 | 将现有三个 tab 放入首页 destination，保留 tab 状态；迁移 `CheckWithFragment` 的结果及完成后返回 |
| `autoClickFloat` | `AllPermissionActivity`、`AlarmReceiver` | 保留权限入口，让闹钟统一请求主宿主打开 `AutoFsScreenOnFragment`；冷启动仍先满足已有权限条件，再消费请求；弹窗取得本页宿主 |
| `appMultiMedia` | `MediaGalleryActivity`、导出的 `ScreenEffectActivity` | 首页和相机、录音、透明效果页纳入图；分别迁移窗口透明度、方向和返回后恢复。原组件名通过指向唯一宿主的 activity-alias 分发，透明演示以全屏 DialogFragment 透出应用内上一页 |
| `frameplayer` | `FramePlayerActivity` 已直接接收视频分享及 `VIEW` | 保留系统入口、MIME、现有视频来源解析和单任务语义；将首页、导入及播放的页面跳转接入宿主。进度和失败仍属于导入状态 |
| `appcompose` | `MainActivity` 单页 Compose | 注册一个首页 destination，复用原有 Composable，避免引入额外页面层级 |
| `agit` | `MainActivity`、`AGitNavHost` 使用 Nav3 | 将 Nav3 页面与参数逐项映射为 Fragment Nav2 destination，复用各 Screen，保留原状态归属 |
| `picnote`（目录 `PicNote`） | `MainActivity`、`PicNoteApp` 使用 Nav3 | 迁移编辑、详情等实际路由及页面状态恢复，保留宿主窗口行为和 `CrashActivity` 的独立主题 |
| `child-monitor` | `childmonitor.ui.MainActivity`、`MonitorNavigation` 使用 Nav3 | 映射现有导航键、结果和 ViewModel 生命周期；验证首页返回、多级导航及恢复 |

Compose 应用优先复用 `Module-AndroidUiEx` 的 `ComposeViewFragment` 和现有 Composable。宿主保持单一业务导航图，每个可独立返回的页面接入该图；局部 tab、选择模式和表单状态仍由所在页持有。迁移原 Nav3 应用时逐项对齐图级和页面级 ViewModel、`rememberSaveable` 及返回行为，再移除原 `NavDisplay` 和仅供旧导航使用的依赖。涉及基类、AppCompat 主题或窗口透明度变化的应用，按自身宿主验证。

## 5. 架构 module 与 ActivityList 下线

### FragmentShellActivity 退出公共架构

迁移期内，未迁移的旧页面仍可通过原壳启动。最终删除 `FragmentShellActivity`、`FragmentShellOrientationActivity`、`FragmentShellTranslucentActivity` 及三个 Manifest 声明。旧壳的 `start`、`startKoin`、`String.namedLaunch` 和动态 Fragment 类名参数一并下线。

| 旧壳承担的职责 | 迁移去向 |
|---|---|
| 按 Fragment 类或 Koin 名称启动页面 | app 或功能 module 的已注册 destination。宿主内直接导航，外部组件向主 Activity 发送明确的业务 Intent |
| 携带参数、回传结果、转场 | 使用 Nav2 参数、流程结果和相应的导航动画。只有系统或独立 SDK/RN Activity 调用继续使用外部结果协议 |
| 指定方向、透明窗口、IME 和 Insets | 需要方向切换的目的地由宿主按当前页应用，离开时恢复。透明演示在宿主内叠加并透出上一页。IME 与 Insets 沿用页面策略 |

### 全局依赖下线

| 位置 | 迁移责任 |
|---|---|
| `Module-AndroidUi`、`Module-ImageCompressed` | 选择列表、圆形/方形裁剪等提供 Nav2 入口；裁剪的成功、失败、取消按原契约回传给调用页。同步替换 `FragmentShellActivity.start`、`startKoin`、内部页面间的 `setResult` 和直接关闭 Activity 的调用 |
| `Module-AndroidLogSystem` | 日志页纳入 module 子图。调试浮钮挂在指定宿主窗口，根据 destination 控制显示；点击后在当前宿主导航。分别处理窗口生命周期与页面可见性 |
| `AbsToastBuilder`、`MyToastUtil`、延迟弹窗 | 优先使用已有的 Activity、Fragment、Dialog 或 ViewGroup 展示入口。需跨页面展示的消息在宿主可见时处理；延迟展示时重新检查目标有效性。移除按 Fragment 类名反查窗口及 `Globals.topActivity` 的调用 |
| `AuUtil.kt`、`UiUtil.kt`、`Globals.kt` | 闹钟、通知和服务通过宿主 Intent 传达目标；页面内导航直接使用当前宿主。迁移完消费者后，删除 `findMyLaunchActivity` 的栈判断、旧查找/关闭工具、`activityList`、`topActivity` 和 `finishActivity` |
| `UncaughtExceptionHandlerObj`、`CrashActivity` | 沿用原有的异常上报和日志写入分支。调试版在 `crashAction()` 中直接启动独立的 `CrashActivity`，由该页写日志，并提供复制和手动重启操作 |
| `CommonInitApplication`、各 Manifest | 移除 `GlobalActivityCallback` 的注册和实现。保留仍承担独立职责的生命周期监听。清理三个 FragmentShell 壳及其声明、app 内旧合并规则和过时的显式组件引用 |

## 6. 实施顺序与验收

1. **框架与 mydroid。** 先落实 `AbsNav2Activity`、返回操作和流程结果，迁移特殊页面的返回拦截，并将 mydroid 的工具栏和菜单移入各自页面。用 mydroid 验证分享的冷、热启动、连续批次和配置恢复。迁移期间保留其他 app 仍在使用的旧入口。
2. **共享页面与旧壳应用。** 先为列表、裁剪、日志提供新目的地和结果契约，再迁移 app、jobstudy、autoClickFloat、appMultiMedia。每个调用点连同目标页、返回结果和页面自有工具栏一起切换。所有依赖旧工具栏基类的页面迁完后，完成旧 Binding 基类解耦，删除两个 ViewToolbar 基类、公共工具栏类和专属资源。
3. **现有 Compose 应用。** 先迁 appcompose、frameplayer，再分别迁移 agit、picnote、child-monitor。每个 app 完成时只保留一个业务导航图。
4. **移除全局列表和历史宿主。** 所有调用方迁完，统一删除 Activity 栈推算、旧壳及其声明。检查各变体的合并 Manifest、外部入口以及文档里的旧组件名。

| 验收项 | 通过条件 |
|---|---|
| 宿主与 Manifest | 十个 APK 各有一个配置为 `singleTask` 的主业务宿主。核对 debug/release 合并清单中的 Activity 和 alias，确认旧壳和独立分享页已移除，独立调试页 `CrashActivity` 已注册。SDK/RN Activity 和依赖提供的代理组件可以按原契约保留 |
| 连带返回 | A → B → C → D 中，C 普通打开 D；取消回到 C，关闭调用页回到 B，流程完成回到 A。中间页不需要回调后自行关闭；最终接收页恰好消费一次结果 |
| 导航边界 | 覆盖目标缺失、已在目标页、重复 destination、首页保护、嵌套流程、旋转与进程恢复，以及工具栏、系统返回与返回手势。已关闭页面不被恢复，旧流程的异步回写不弹走新页面 |
| 页面返回 | 普通页面按键、手势和业务返回按钮均退一页；预览或设置面板先收起；传输退出确认、取消和定时页二次返回各按约定处理。确认完成只退一次，非当前页和已销毁视图不消费返回事件。 |
| 宿主继承与恢复 | 主宿主继承无泛型的 `AbsNav2Activity`，由基类定位 XML NavHost。旋转、进程恢复后仅有一个 NavHost，保留当前目的地及返回路径。应用与 module 已移除三个 FragmentShell 壳、对应 Manifest 声明及显式启动调用。 |
| 工具栏下线 | 核对公共 module 的源码、布局、样式、主题引用和页面继承链，确认工具栏组件、管理类、包装布局及菜单绑定 API 均已删除。验证旧页面的标题、菜单、返回行为及内容顶部 Insets，切换页面后无残留菜单。 |
| 分享 | 从系统分享面板选择单文件、多文件、仅 ClipData、自身 URI 和非法输入。分别覆盖冷启动、停留在深层页面时分享、导入中连续分享、后台回前台、导入失败与重建。已成功批次可见，只触发一次最终导航，返回路径为发送流程 → 首页 |
| 既有能力 | 检查系统 Splash、主题、方向、透明效果、Insets、IME、相机/相册结果、裁剪返回、闹钟、调试浮钮和崩溃日志。系统或其他应用提供的 Activity Result 调用保持原协议 |
| 架构清理 | 全仓核对 `Globals.activityList`、`Globals.topActivity`、`GlobalActivityCallback`、旧壳启动和按类关闭页面的调用。页面结果、窗口展示、应用可见性分别有明确持有者 |

导航行为参考 [Navigation 返回栈](https://developer.android.com/guide/navigation/backstack)、[导航结果回传](https://developer.android.com/guide/navigation/use-graph/programmatic) 和 [Android 任务与返回栈](https://developer.android.com/guide/components/activities/tasks-and-back-stack)。
