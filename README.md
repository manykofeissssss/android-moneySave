<h1 align="center">小小账本</h1>

<p align="center">记收支、管预算、跨月查账，支持每日简报与自带 API Key 的 AI 总结。基础记账无需注册、离线可用，AI 简报需联网。<br>
Android 8.0+ · Kotlin · Jetpack Compose · Room</p>

<p align="center">
  <a href="https://github.com/manykofeissssss/android-moneySave/releases/latest/download/app-release.apk"><strong>下载最新版 APK</strong></a> ·
  <a href="https://github.com/manykofeissssss/android-moneySave/releases">更新记录</a> ·
  <a href="#使用指南">使用指南</a> ·
  <a href="#运行项目">运行项目</a> ·
  <a href="#源码导读">源码导读</a> ·
  <a href="#测试">测试</a>
</p>

| 月度总览 | 跨月账单搜索 | 收支趋势 |
| :---: | :---: | :---: |
| ![12 月收支、资金余额和三项分类预算](imgForREADME/monthly-summary.png) | ![按日期、分类和金额筛出的七笔餐饮支出](imgForREADME/ledger-search.png) | ![近半年收支折线图和逐月结余](imgForREADME/ledger-trend.png) |

<details>
<summary>查看更多截图 · 记录收支、设置预算与单日查询</summary>

| 记录支出 | 录入收入 | 分类预算 | 单日账单 · 深色模式 |
| :---: | :---: | :---: | :---: |
| ![输入支出金额并查看分类分布](imgForREADME/expense-entry.png) | ![录入工资并查看收入来源](imgForREADME/income-entry.png) | ![为餐饮设置每月预算](imgForREADME/category-budget.png) | ![深色模式下的当日结余与收支明细](imgForREADME/daily-ledger.png) |

</details>

<details>
<summary>查看更多截图 · 更多功能、周期计划与偏好设置</summary>

| 更多功能 | 周期记账 | 记账提醒 | 外观设置 |
| :---: | :---: | :---: | :---: |
| ![更多功能，含每日简报与版本更新入口](imgForREADME/more-features.png) | ![每周交通费和每月房租、工资计划](imgForREADME/recurring-entry.png) | ![启用晚间提醒和发送测试通知](imgForREADME/reminder-settings.png) | ![选择主题色、背景色或自定义图片](imgForREADME/appearance-settings.png) |

</details>

以上截图均来自 Android 模拟器，账单为虚构示例。

## 使用指南

**v2.50 新增分类默认备注、手动检查更新和改进建议**。可为支出分类和收入来源设置默认备注，在版本更新页面主动检查新版，也可以在更多功能中提交建议。

### 安装与更新

**正在使用 v2.00 或更早的正式版？** 请先[下载最新版 APK](https://github.com/manykofeissssss/android-moneySave/releases/latest/download/app-release.apk)，在手机上打开安装包，按系统提示覆盖安装。无需卸载原应用。

从 v2.10 开始，小小账本支持在首页检查 GitHub 最新正式版。发现新版后，弹窗会显示版本号、更新内容和安装包大小。

- 点「下载新版」，系统会直接下载 APK。下载完成后，从系统下载列表中打开安装包，确认安装。
- 点「稍后再说」即可继续记账。提醒间隔从弹窗实际显示时开始计算。

从 **v2.20** 开始，打开「更多功能 → 偏好设置 → 版本更新」可选择提示频率，选中后自动保存。

| 提示频率 | 何时提醒 |
| --- | --- |
| 不接收更新提示 | 不再自动检查更新或弹窗。仍可从本页下载最新版。 |
| 同一版本每周一次 | 同一版本 7 天内最多提示一次。期间检测到更高版本时可提前提示，并从新弹窗显示时重新计算 7 天。 |
| 严格每周一次（默认） | 两次提示至少间隔 7 天，即使期间发布了新版本。 |

版本检查只请求公开的发行信息，不上传账单。网络不可用时，仍可正常记账。

从 **v2.50** 开始，可在「版本更新」底部点「检查更新」。即使关闭自动提示也能手动检查，手动查看不会重置自动提醒间隔。发现新版时可直接下载，检查失败时可重试。

### 改进建议

从「更多功能 → 改进建议」或手动检查后的「暂无新版本」弹窗进入。选择改进类型和期望程度，填写 1 至 500 字的建议。两个入口共用本机草稿，退出应用后可以继续填写。

点「提交建议」会将三个填写项、应用版本和手机型号发送到反馈服务。本机每天最多成功提交 2 次，按手机当地时间在零点重置。两次提交至少间隔 60 秒，跨过零点也要等满 60 秒。成功后清空草稿，失败不计次数。达到上限后仍可填写和保存草稿。

### 记一笔，看看这个月还剩多少

「记录支出」和「录入收入」下方的明细支持手动翻页，默认每页 20 笔。点击页码、上一页或下一页切换，点击省略号可选择其他页。标题旁可切换每页 10、20、30、50 笔或全部显示，收入和支出共用并记住这一设置。两边分别保留页码，切换月份回到第一页。删除导致末页消失时会自动退到有效页。月度金额、分类分布和预算仍按整月统计。

- **记今天的账**　点击「支出总览」底部的「快速记一笔」，选择支出或收入，填写金额和分类，备注可选。
- **默认备注**　在「更多功能 → 偏好设置 → 默认备注」中，为支出分类和收入来源分别设置备注。「快速记一笔」「记录支出」「录入收入」会用浅色显示预设。直接保存或只点进备注框，都会记下预设。手写可替换，输入后删空会让这一笔留空。切换分类会清掉本次输入，显示新分类的预设。
- **补记或修改**　在「记录支出」或「录入收入」中选择日期补记，也可以编辑、删除已有记录。误删后可在底部提示中撤销。
- **看分类明细**　在首页顶部切换月份，点击「分类汇总」中的某一类，查看该月的支出总额、笔数和逐笔明细。
- **沿用上月预算**　在首页选好月份，点击「分类预算 → 沿用上月预算」。例如，1 月已设餐饮预算，12 月有餐饮和交通两项预算，沿用后只会新增交通预算。

**本月结余**只计算所选月份的收入减去支出。**资金剩余**从「更多功能 → 现有资金」中保存的金额开始，随之后的收支变化更新。

### 跨月查账与看趋势

点击首页右上角的四宫格，打开「更多功能」。

| 入口 | 用法 |
| --- | --- |
| 账单搜索 | 默认查询全部月份。输入备注、分类或收入来源，也可以组合筛选收支类型、分类、起止日期和金额范围。结果按时间倒序排列，分别汇总收入与支出。 |
| 单日账单查询 | 选定日期，或用左右箭头切换前后一天，查看当天的收支、结余和明细。 |
| 收支趋势 | 切换近半年或近一年，点选折线图上的月份或下方明细行查看金额。区间包含当前自然月，没有记录的月份按零计算。 |

上图的搜索示例选了「支出 → 餐饮」，开始日期设为 11 月 1 日，每笔金额限定在 25 至 150 元之间。横跨两个月，共找到 **7 笔，合计 538.70 元**。在搜索框输入“聚餐”，还能从中筛出备注包含这个词的记录。

### 每日简报

在「更多功能 → 偏好设置 → 简报推送」中开启「推送设置」。简报默认关闭，预设时间为每天 **08:00**，点时间可以修改。它和记账提醒可以分别开关。

| 可单独开关的内容 | 简报里会看到什么 |
| --- | --- |
| 昨日总支出 | 按账单日期汇总昨天的支出。 |
| 昨日总收入（默认开启） | 按账单日期汇总昨天的收入，AI 可同时读取收入来源汇总。可单独关闭。 |
| 支出明细 | 本地简报按金额列出最大三笔，未填备注时显示分类。AI 默认只看这三笔的分类和金额。 |
| 分类预算超支 | 仅列出昨天有支出、截至昨天已超过当月预算的分类和超出金额。跨月时按昨天所在月份计算。 |

没有内容的项目会跳过，全部为空时不推送。点击通知可直接阅读对应简报，也可以从「简报推送 → 往日报告」按日期查看。每份简报在本机按日期保存，之后补记、修改账单或调整简报选项，都不会改写已保存的内容。

#### AI 每日简报

从 **v2.30** 开始，在每日简报设置中填写支持 OpenAI Chat Completions 格式的 HTTPS API 地址、模型名称和自己的 API Key，开启「启用 AI 总结」后保存。接口可填写根地址、自定义 API 基础地址或完整的 `/chat/completions` 地址。不同服务商的模型支持情况请通过「测试连接」确认。

AI 用中文整理账单，希望生成两段、约 150 字以内的日常中文简报。**幽默**会结合真实账单聊收支，再挑一个细节打趣。**专业客观**会先分析收支，再给一条贴近实际的建议。模型少空一行时，应用会尝试整理分段，只有一句时也会保留。旧的轻松幽默对应幽默，其他旧选项默认使用专业客观。

- **收入与结余**　昨日总收入默认开启，AI 会收到收入总额及按来源汇总的金额。总收入和总支出都开启时，由本机计算当日结余。只有收入的日子也能生成简报。
- **支出范围**　打开「支出明细」后，可选「向 AI 发送全部支出明细」。默认关闭，开启后会逐笔发送当天的支出分类和金额，便于识别重复的小额开销。本地排行仍只列最大三笔。关闭支出明细会同时关闭全部明细选项。
- **备注**　「允许发送支出备注」默认关闭。开启后只发送所选范围内的支出备注，每条最多 300 字。收入备注始终留在本机。
- **测试与预览**　「测试连接」用模拟收支，「预览今日」和「预览昨日」用真实账单。三者都会保存设置，结果不归档。数据直接发往所配置的服务商，可能产生费用。密钥在本机加密保存，清除密钥会关闭 AI 总结。

定时简报会将选定的输入和生成结果保存在本机，点击通知或打开往日报告即可回看。历史简报保留原文，旧报告缺失的收入不会补为零。每天最多自动请求一次，网络异常、内容过长或生成失败时推送本地简报。生成内容请结合原始账单核对。

每日简报提示词为 `daily-v3`，见 [AiReportInput.kt](app/src/main/java/com/example/billkeeper/domain/report/AiReportInput.kt)。

### 月度报告

进入「更多功能 → 简报推送 → 月度报告」查看按年份排列的历史月份。按设备本地自然月统计，已结束且有正金额收入或支出的月份均可获取，收入与支出相等也可获取。每月首次进入首页时，若上月有收支且尚未生成月报，底部会提示一次。选择稍后查看仍可从列表获取。月报独立于每日推送，无需通知权限。

首次获取时固定本月收支、前一月对比、分类和来源、每日支出趋势与大额收支、预算执行情况。日均支出按自然天数计算，无收入时不计算结余率。未设预算时省略预算板块。之后补记、编辑、删除账单不会改写原报告。

开启并保存 AI 设置后，点「获取月度报告」才会向配置的服务商发送完整月度汇总和达标明细。默认最低金额为 50 元，包含等于门槛的收入和支出，设为 0 表示全部。逐笔明细含日期、收支类型、分类或来源及金额。月报备注开关独立于日报，默认关闭，开启后同时适用于收入和支出。明细筛选不影响完整统计。调用可能产生费用。

超过 32000 字符时会在归档和发送前停止，请调整门槛或关闭备注。网络请求失败时，本地报告仍可查阅，重试使用首次保存的输入和风格，解读成功后删除临时输入。重复查看不会再次调用 AI。未开启 AI 时生成的本地月报不会事后自动补发数据。

### 周期记账、提醒与外观

- **周期记账** 适合房租、工资等固定收支。可以指定每周或每月的执行日和时间。若选择每月 31 日，遇到没有 31 日的月份会按当月最后一天执行。
- **记账提醒** 提供两个独立开关，默认关闭，预设时间为 12:00 和 22:00。开启后可以分别修改时间。系统延迟投递时，已到期的提醒可在当天补发，过了本地零点就跳过前一天的提醒。
- **外观设置** 支持自定义主题色、纯色背景和裁剪背景图片。深色模式跟随系统，使用独立的深色配色。

首次进入「更多功能 → 记账提醒」时，可以选择「查看指南」，也可以随时从页面底部打开「提醒设置指南」。

- **只有通知栏有提醒**　点指南中的「提醒设置」，检查「每日记账提醒」的悬浮通知或横幅开关。
- **清后台后收不到提醒**　按指南检查准点提醒权限、自启动和省电策略。若应用被强行停止，请重新打开一次。
- **验证设置**　「发送测试通知」可以检查通知能否显示。要验证定时提醒，可把时间临时设为两分钟后，划掉应用并在桌面等待。

## 运行项目

最低运行版本为 **Android 8.0（API 26）**。开发环境使用 JDK 17 和 Android SDK 36.1，仓库内的 Gradle Wrapper 使用 Gradle 8.13。

```sh
git clone https://github.com/manykofeissssss/android-moneySave.git
cd android-moneySave
```

用 Android Studio 打开项目根目录，完成 Gradle Sync 后，选择模拟器或真机运行 `app`。也可以在根目录用命令行构建调试版。

| 任务 | Windows PowerShell | macOS / Linux |
| --- | --- | --- |
| 构建 Debug APK | `.\gradlew.bat :app:assembleDebug` | `sh ./gradlew :app:assembleDebug` |
| 安装到已连接的设备 | `.\gradlew.bat :app:installDebug` | `sh ./gradlew :app:installDebug` |

构建产物位于 `app/build/outputs/apk/debug/app-debug.apk`。

自行构建时，建议提交功能从环境变量或本地 `local.properties` 读取 `FEEDBACK_SUPABASE_URL` 和 `FEEDBACK_SUPABASE_PUBLISHABLE_KEY`。只使用公开密钥。未配置时仍可保存草稿。反馈表 `public.feedback` 需允许匿名新增 `type`、`importance`、`content`、`app_version`、`device_model`，由数据库生成编号和时间。

## 源码导读

界面使用 Jetpack Compose、Material 3 和 Navigation 3。以首页切换月份为例，[LedgerViewModel](app/src/main/java/com/example/billkeeper/viewmodel/LedgerViewModel.kt) 用 `flatMapLatest` 切换到新月份的 Room 查询，再用 `combine` 汇总笔数和分类统计。明细通过 Room 的 `LIMIT`、`OFFSET` 查询当前页，按日期和 ID 倒序排列。界面订阅这些状态，账单变化后自动刷新。

| 想了解的问题 | 实现与源码 |
| --- | --- |
| 账单搜索如何合并两张表？ | [LedgerQueryDao](app/src/main/java/com/example/billkeeper/data/local/dao/LedgerQueryDao.kt) 用 `UNION ALL` 合并收支，保留两张表中主键相同的记录。金额以整数分存储，筛选上下限都包含在内。 |
| 月份和日期边界如何处理？ | [LedgerInsightsViewModel](app/src/main/java/com/example/billkeeper/viewmodel/LedgerInsightsViewModel.kt) 按设备本地时区划分月份。搜索的结束边界取结束日期的次日零点，不包含该时刻。 |
| 怎样避免重复沿用预算？ | [LedgerRepository](app/src/main/java/com/example/billkeeper/data/repository/LedgerRepository.kt) 在事务内读取上月预算，[MonthlyBudgetDao](app/src/main/java/com/example/billkeeper/data/local/dao/MonthlyBudgetDao.kt) 插入时忽略年月和分类相同的记录。 |
| 如何检查和下载新版本？ | [版本检查](app/src/main/java/com/example/billkeeper/data/repository/AppUpdateRepository.kt) 按数字分段比较发布标签和本地版本，筛选本仓库的 APK。[更新提示](app/src/main/java/com/example/billkeeper/viewmodel/AppUpdateViewModel.kt) 根据用户选择、上次弹窗时间和版本号判断是否提醒，[下载逻辑](app/src/main/java/com/example/billkeeper/data/repository/UpdateDownload.kt) 将安装包交给系统下载管理器。 |
| 每日简报如何归档？ | [DailyReportWorker](app/src/main/java/com/example/billkeeper/notification/DailyReportWorker.kt) 确定报告日期，[DailyReportBuilder](app/src/main/java/com/example/billkeeper/domain/report/DailyReportBuilder.kt) 汇总昨天的开销和截至昨天的月预算使用情况。[LedgerRepository](app/src/main/java/com/example/billkeeper/data/repository/LedgerRepository.kt) 在事务中按日期查找或保存报告，重试时复用原文。 |
| AI 简报如何生成与保护描述？ | [输入与提示词](app/src/main/java/com/example/billkeeper/domain/report/AiReportInput.kt) 按栏目筛选数据，备注需单独授权。[AI 客户端](app/src/main/java/com/example/billkeeper/data/repository/AiSummaryClient.kt) 加密保存 Key 并请求 HTTPS 接口。[独立报告表](app/src/main/java/com/example/billkeeper/data/local/entity/AiDailyReport.kt) 保存输入快照、生成结果和请求时间，每日报告最多自动尝试一次。 |
| 后台任务如何执行？ | [周期任务](app/src/main/java/com/example/billkeeper/background/RecurringEntryWorker.kt) 通过 WorkManager 检查到期计划。[提醒调度](app/src/main/java/com/example/billkeeper/notification/ReminderScheduler.kt) 使用 AlarmManager 安排通知，并用 WorkManager 做延迟检查。 |
| 新页面从哪里接入？ | [AppDestination](app/src/main/java/com/example/billkeeper/ui/navigation/AppDestination.kt) 定义导航目的地，[BillKeeperNavigation](app/src/main/java/com/example/billkeeper/ui/navigation/BillKeeperNavigation.kt) 管理返回栈和页面入口。[AppTheme](app/src/main/java/com/example/billkeeper/ui/theme/AppTheme.kt) 统一配色、字体与形状。 |
| 数据存在哪里？ | 账单保存在本地 [Room 数据库](app/src/main/java/com/example/billkeeper/data/local/db/AppDatabase.kt) 中，版本升级使用显式迁移。[外观设置](app/src/main/java/com/example/billkeeper/background/BackgroundPreferences.kt) 使用 DataStore 保存主题和背景偏好，背景图片单独保存在本地。 |

## 测试

| 测试 | 覆盖内容 | 运行命令（PowerShell） |
| --- | --- | --- |
| [JVM 单元测试](app/src/test/java/com/example/billkeeper) | 金额精度、分页边界与页码选择、性能指标、筛选校验、跨年趋势、本地日期与夏令时边界、周期规则、提醒补发、简报汇总与预算超支、AI 输入隐私过滤、接口地址和响应解析、版本比较、更新提示频率和安装包筛选 | `.\gradlew.bat :app:testDebugUnitTest` |
| [Android 仪器测试](app/src/androidTest/java/com/example/billkeeper) | Room 数据库迁移、手动分页与删除后的页码修正、每页数量保存、简报归档与原文保留、AI 快照与重复请求控制、Key 加密读写、跨表查询、收支统计、预算并发沿用和周期记账事务 | `.\gradlew.bat :app:connectedDebugAndroidTest` |

仪器测试需要连接模拟器或真机。macOS 和 Linux 下将命令中的 `.\gradlew.bat` 换成 `sh ./gradlew`。

## 后续计划

- 将 `LedgerRepository` 拆分为接口、Room 实现和测试用的 `FakeLedgerRepository`。
