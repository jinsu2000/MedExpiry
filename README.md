# 药品保质期 · MedExpiry

[![Android CI](https://github.com/jinsu2000/MedExpiry/actions/workflows/android.yml/badge.svg)](https://github.com/jinsu2000/MedExpiry/actions/workflows/android.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

> 拍一张药盒，记下它什么时候过期——以及开封之后，还剩几天能用。

一个完全离线的 Android 应用：Kotlin + Jetpack Compose，minSdk 26（Android 8.0），targetSdk 34。
An offline Android app that scans medicine packaging to track expiry dates — including the beyond-use date after opening.

| 首页 | 药品详情 |
|:---:|:---:|
| ![首页](https://raw.githubusercontent.com/jinsu2000/MedExpiry/main/docs/screenshot-home.png) | ![详情页](https://raw.githubusercontent.com/jinsu2000/MedExpiry/main/docs/screenshot-detail.png) |

## 这个 App 解决什么

家里药箱真正难办的，不是"不知道有没有过期"，而是三件事：

1. **药盒上的字太小、太浅。** 对视力下降的人，找有效期的成本比丢一盒药更高。
2. **包装上印的是"未开封"的期限。** 滴眼液开封后最多 4 周、调配混悬液 7 天、胰岛素 28 天——
   这些日子包装上通常不写，而长者家里最容易出事的恰恰是这一类。
3. **一个人记不住，一家人对不上。** 谁在吃哪盒、哪盒已经扔了，没有一份共同的清单。

所以这个 App 做三件事：把药盒拍下来变成一条记录；把"开封后还剩几天"和包装有效期一起算给你看；
到点提醒，并且把清单发给家人。

## 功能

### 拍一下，记录一盒药

- **分两步拍**：先拍药名，再拍生产日期 / 有效期。一次拍全容易糊，分开拍成功率高得多。
- **双 OCR 引擎**：默认 Google ML Kit 中文识别；可在设置里切换到 PaddleOCR（PP-OCRv4 + PaddleLite 端侧推理，
  自带 DB 检测与 CTC 解码），两套都在 APK 内，离线可用。
- **药名核对**：11,359 条药名词库，Dice bigram 相似度 + 倒排索引预筛（阈值 0.42），
  OCR 结果先跟词库核对再落库；不确定时让你从识别文本里手动点选。
- **日期解析容错**：`O`/`0`、`l`/`1` 这类 OCR 常见误识别，全角数字，`2026.08`、`2026年8月`、`202608` 等写法都能读；
  只写到月份的按当月最后一天算。

### "开封后期限"是第一等公民

| 剂型 | 开封后可用 | 依据 |
|---|---|---|
| 滴眼液 / 眼膏 | 28 天 | 《中国药典》：眼用制剂启用后最多 4 周 |
| 滴耳液 / 滴鼻液 | 28 天 | 多剂量水性制剂，按 4 周保守处理 |
| 调配混悬液 / 抗生素糖浆 | 7 天 | 室温下数天即明显降解 |
| 原厂糖浆 / 口服液 | 28 天 | 含防腐剂原厂液有 28 天稳定性数据 |
| 胰岛素 | 28 天 | 说明书惯例，≤30 °C、不可冷冻 |
| 外用软膏（管装） | 90 天 | 药房惯例，取 3 个月 |
| 外用软膏（盒装） | 30 天 | 手指取用，污染风险显著更高 |
| 片剂 / 胶囊 | 按包装 | 开封后注意防潮 |

- 每条规则在详情页**原样展示依据文案**，不是一个没有出处的数字。
- 药房标签或医生给的"开封后 N 天"**优先于**内置规则。
- 生效期限取 **包装有效期** 与 **开封后期限** 中更早的那个，并说明依据是哪一条。

### 提醒与隐私

- WorkManager 每日巡检，提前 N 天提醒（默认 7 天，可调），提醒时间可设。
- 一次巡检只发**一条汇总通知**，不轰炸。
- 通知 `VISIBILITY_PRIVATE`，锁屏版本**不含药名**；可执行"已丢弃 / 顺延 3 天"。
- `allowBackup=false`；照片只在内存中用于当次识别，不上传、不落盘。

### 适老化与无障碍

- 48dp 触摸目标、正文 18sp 起、高对比配色、减弱动效开关。
- TalkBack 语义合并、章节 heading、不锁竖屏（WCAG 1.3.4）。
- 对照 WCAG 2.2 A/AA 的 55 条检查点逐条审计：29 条满足、19 条不适用、0 条不符、7 条待真机 + TalkBack 人工验证。

## 下载与安装

- **Releases**：打 `v*` tag 时工作流会自动构建并附上 APK 与 SHA-256。
- **Actions**：每次 push 到 `main` 都有构建产物（Actions → 最新 run → Artifacts，zip 里有 `app-debug.apk`）。
- 安装要求：Android 8.0 及以上；`arm64-v8a` / `armeabi-v7a`（PaddleOCR 引擎需要 64 位 ARM，32 位设备只能用 ML Kit）。
- 构建产物是 **debug 签名**，仅供测试安装，不要用于正式分发。

## 构建

需要 JDK 17+、Android SDK Platform 34、Build-Tools 34.0.0。

```bash
./gradlew :app:assembleDebug      # 产出 app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest  # 单元测试：日期解析、开封后期限、过期判定、药名匹配
```

Windows 提示：

- `gradle.properties` 里的 `android.overridePathCheck=true` 是给**含中文或空格的路径**用的，AGP 默认会因此拒绝构建。
- 单元测试在非 ASCII 路径下会 `ClassNotFoundException`（测试 worker 解析不了 classpath）。
  遇到就在 ASCII 路径建一个目录联接，从那里跑 `gradlew`，源码与产物仍是同一份。

## 持续集成

`.github/workflows/android.yml`：

- push / PR / 手动触发 → `testDebugUnitTest` + `assembleDebug`，上传 APK、SHA-256 与测试报告（失败也上传）。
- 打 `v*` tag → 额外建一个 GitHub Release，附上 APK 与校验和。
- Gradle 依赖由 `gradle/actions/setup-gradle` 缓存。

## 项目结构

```
app/src/main/java/com/example/medexpiry/
├─ ocr/        OcrEngine 抽象；MlKitOcrEngine / PaddleOcrEngine（PaddleOcrPredictor：DB + CTC）
├─ util/       DateParser、DrugNameMatcher、BudRules（开封后期限规则）、ExpiryChecker（判定）
├─ data/       Room 数据库、DAO、Repository
├─ reminder/   WorkManager 巡检、通知、设置存储（DataStore）
└─ ui/         Compose：首页 / 扫描 / 详情 / 手动录入 / 设置 / 科普

app/src/main/assets/     PaddleOCR 模型（det/rec）与字典、11,359 条药名词库
app/src/main/jniLibs/    PaddleLite 的 arm64-v8a / armeabi-v7a 动态库
app/libs/                PaddlePredictor.jar（JNI 封装）
app/schemas/             Room 导出的 schema（迁移测试用）
tools/                   药名词库构建与回归脚本（Python）
```

## 数据与依据

- **药名词库**：11,359 条，由 `tools/drug_dict_sources/` 下的分类源文件合并生成
  （`python tools/build_drug_dict.py`），来源包括 THUOCL 医学词库（Apache-2.0）、MedlinePlus、Wikipedia 药品词表。
  词库匹配算法有 Python 复现版做回归（`tools/eval_matcher.py`）。
- **开封后期限**：数值与依据文案都在 `util/BudRules.kt` 里，逐条附出处；以产品说明书和药师意见为最终准绳。
- **OCR**：PaddleOCR PP-OCRv4（Apache-2.0）与 PaddleLite 预编译库；ML Kit 文本识别中文版。
- **日期解析与判定**：`DateParser`、`ExpiryChecker` 有单元测试覆盖边界（月末、闰年、OCR 误识别、两条期限取早）。

## 已知限制

- 只做**期限提醒**，不提供诊断、剂量或停药建议；有疑问请咨询药师或医生。
- 真实药盒上药名识别仍不完美（实测有失败案例），靠词库核对 + 人工点选兜底。
- 仅支持 ARM：PaddleLite 没有 x86 库，32 位 ARM 设备上也只带 ML Kit，PaddleOCR 仅在 `arm64-v8a` 可用。
- 仓库没有 release 签名配置，只产出 debug APK。

## 许可证

[MIT](LICENSE)
