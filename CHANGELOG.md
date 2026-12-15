# 变更记录

## 发行版本

### v1.2.7 - 未发布
- feat(structured): 新增类型化日期 / 时间字段（`xxxValue`），老的字符串字段保持票面原格式 —— 身份证 / 驾驶证 / 行驶证 / 营业执照 / 户口本 / 发票 / 火车票 / 出租车票 / 银行卡 / 结婚证 的日期与时间字段一律「直出」：只去掉 OCR 随机空格，不补零、不改分隔符、不换格式；同名字段新增 `LocalDate` / `LocalTime` / `LocalDateTime` / `YearMonth` 形态（如 `birthDateValue`），供需要 ISO-8601 或做时间运算的场景直接取用。⚠️ 行为变更：`birthDate` / `validFrom` / `validTo` / `departureDate` 等字符串字段现在始终去掉 OCR 随机空格（`1996 年 1 月 11 日` → `1996年1月11日`），格式族不变；类型化字段解析不出时为 `null`（`长期`、户口本「由久居」等非日期形态不给假日期），银行卡有效期因只有月精度（`12/25`）而用 `YearMonth`。回归测试见 `DateRepairTest` 与各解析器测试。
- fix(structured): 发票大写金额反推支持「亿」「万亿」量级 —— 原实现把含「亿」的金额整体放大一万倍（"壹亿圆整" 反推成 1000000000000.00），而反推值是要拿去覆盖 OCR 小写金额的 ⇒ 大额发票的「价税合计（小写）」会被错值覆盖；现按「万亿/亿/万/个」四段平铺结算，"陆亿伍仟万"、"壹万亿贰仟亿" 等写法均能正确反推。⚠️ 行为变更：含「亿」的发票金额反推结果与此前不同（此前为错值）。回归测试见 `UpperMoneyConverterTest`。
- fix(structured): 繁体「萬」「億」的大写金额不再整条链路失效 —— 大写金额的提取正则少收这两个字，繁体写法根本进不了「价税合计（大写）」字段，转换器里的繁体分支形同虚设；现两个解析器的字符集与转换器的可解析字集对齐，"伍萬億圆整" 可正常提取并反推。回归测试见 `InvoiceParserTest`。
- fix(structured): 大写金额反推在金额超出 long 范围时判为解析失败 —— 畸形输入（如连续多个「万」）会让金额溢出，回绕后是一个凭空捏造的巨额且不是空值，会被兜底逻辑当成有效值去覆盖 OCR 正确识别的小写金额；现溢出即放弃覆盖。回归测试见 `UpperMoneyConverterTest`。
- fix(structured): 行驶证的新能源号牌不再少一位 —— 号牌正则原先只收 4~5 位数字字母，8 位新能源号牌（如 "粤BD00001"）过不了严格校验、退到子串搜索后仍被截掉末位，号牌号码恒少一位；现覆盖 6~8 位全部形态（大型新能源 6 位、普通小汽车 7 位、小型新能源 8 位，及 7~8 位挂车）。⚠️ 行为变更：新能源号牌字段值由 7 位变为完整 8 位。回归测试见 `VehicleLicenseParserTest`。
- fix(structured): 结婚证在证件倾斜、性别值框与标签框左右交叠时不再丢失性别 —— 值框起点落在标签框内部时会被「必须位于标签右侧」的取值规则滤掉，而兜底只在标签缺失时才触发 ⇒ 双方性别恒为 null；现标签在位但取不到值时同样走本栏兜底。⚠️ 行为变更：这类版式的持证人 / 配偶性别由 null 变为有值。回归测试见 `MarriageCertificateParserTest`。
- fix(structured): 公共取值层容忍值框相对标签框的微小纵向错位 —— `LabelMatcher` 原先要求值框与标签框几何上严格 y 重叠，倾斜证件中值框整体下沉 1~2px 即被滤掉 ⇒ 字段丢失；现给 y 判定加 2px 容差。⚠️ 行为变更：这类倾斜版面的字段由 null 变为有值；21 份真实 OCR 快照字段值零变化。回归测试见 `LabelMatcherTest`。
- fix(structured): `rightOverlapTolerance` 参数不再是空转死参数 —— 该参数自初始版本起就被丢弃，按 javadoc 调容差不产生任何效果；现已接入取值判定，调大容差可容忍值框中心落在标签中心左侧。回归测试见 `LabelMatcherTest`。
- fix(structured): 结婚证/驾驶证/身份证在标签与值合并成一框时不再丢字段 —— 结婚证姓名与身份证件号、驾驶证姓名与准驾车型、身份证有效期限（含「长期」）原先因取值入口不认合并框或正则覆盖不全而恒为 null；现统一走前缀剥值、放宽准驾车型正则到 4 字符（支持 A1A2）、正则兜底改子串语义。⚠️ 行为变更：这些版面的对应字段由 null 变为有值。回归测试见 `MarriageCertificateParserTest` / `DriverLicenseParserTest` / `IdCardParserTest`。
- fix(core): ONNX Runtime 输出张量的零拷贝读取增加 buffer 偏移校验 —— 原先只检查 `hasArray()`，若 ORT 升级后返回带 `arrayOffset()` 的堆 buffer 视图，会静默读到错位数据（检测框/识别文本出错且不报错）；现偏移或非零 position 一律回退拷贝。回归测试见 `PPOcrV6EngineTensorAccessTest`。
- fix(core): PDF 配置取值增加范围校验 —— `render-dpi` 限制在 72~600、`min-text-chars >= 1`、`min-readable-ratio` 限制在 (0, 1]，越界在配置装配与首次 PDF 解析时抛可读异常；此前 `render-dpi <= 0` 会被 PDFBox 夹成 1×1 像素静默产出空页、过大直接 OOM，两个文本层阈值同时改小会把无文本层的扫描页误判为「文本层可用」而跳过 OCR 返回空页，且文本层产出 0 字符时不再走文本层通道。⚠️ 行为变更：非法 PDF 配置不再被静默接受，容器启动或首次解析 PDF 时会失败。回归测试见 `PdfOcrConfigWiringTest` / `PdfTextLayerCoordinateTest`。
- fix(core): PDF 文本层单页抽取异常不再中止整份文档 —— 单页内容流损坏时该页降级「渲染 + OCR」并记 WARN，其余页照常处理；渲染通道也失败时才让整份失败，异常信息带 1-based 页码与通道名（此前只有 PDFBox 原始消息、无页号）。回归测试见 `PdfTextLayerCoordinateTest`。
- fix(starter): Solon 端 `mica.ai.ppocr.enabled=false` 时不再注册 `PPOCRProperties` 配置 Bean —— 此前只关闭了三个自动配置类，配置对象仍留在容器里，与 Spring 端及文档所述「关闭 Starter 不注册任何 Bean」相反。⚠️ 行为变更：Solon 应用在关闭 Starter 后按类型注入 `PPOCRProperties` 将导致注入失败（与 Spring 一致）。回归测试见 `PPOCRAutoConfigurationTest`。
- fix(core): 加密 PDF 支持可选打开密码，并补充加载失败上下文 —— `PdfOcrConfig` 新增 `password`（两端 `mica.ai.ppocr.pdf.password` 可配），此前加密 PDF 一律失败且只抛 PDFBox 原始消息；现未提供或密码错误时异常统一带「PDF 解析失败（文档可能已加密，或文件已损坏）」并保留原始异常为 cause。⚠️ 行为变更：PDF 加载失败的异常消息格式变化。回归测试见 `PdfTextLayerCoordinateTest` / `PdfOcrConfigWiringTest`。
- fix(core): 0 页 PDF 不再静默返回空列表 —— 显式抛可读异常（「PDF 文档没有任何页面」），调用方不再无法区分空文档与识别无字。回归测试见 `PdfTextLayerCoordinateTest`。
- fix(core): `BufferedImageUtils.toBgrMat` 在 `mat.put` 异常路径释放 native Mat —— 当前调用路径不会触发，属防御性兜底，避免异常时 native 内存泄漏。
- fix(starter): Spring 端 `PPOcrTemplate` 兼容被 AOP 代理的解析器 —— 构造期按运行时类建索引，解析器被 CGLIB 代理后 `get(声明类型)` 曾抛「未注册解析器」；现查表未命中时按声明类型可赋值回退匹配，与 Solon 端行为对齐。回归测试见 `StructuredParserAutoConfigurationTest`。
- fix(starter): Solon 端必填路径校验与 Spring 对齐 —— `det-model-path` / `rec-model-path` / `rec-char-dict-path` 为纯空白时此前会被放行、一路走到引擎才报 `file not found`；现与 Spring 一样在启动期判为缺失并报「必须配置」。回归测试见 `PPOCRAutoConfigurationTest`。
- perf(core): PDF 渲染通道改用 `ImageType.BGR` 直出 —— PDFBox 直接产出 `TYPE_3BYTE_BGR` 位图，`toBgrMat` 走零拷贝分支，省掉每页一份全尺寸 `BufferedImage` 重绘（A4 @200 DPI 约 11.6 MB/页）；渲染像素通道顺序与识别结果不变，回归测试见 `PdfTextLayerCoordinateTest`。
- refactor(starter): 清理 Solon 端 `PPOcrTemplate.get` 的重复查表死代码。
- docs(starter): 明确 customizer 排序语义仅 Spring 端支持（Solon 端不保证顺序）；修正两端 README 必填校验报错文案的字段名为 `mica.ai.ppocr.det-model-path`。

### v1.2.6 - 2026-11-13
- feat(structured): 身份证 / 驾驶证 / 银行卡补上 `fieldBoxes` 回填 —— 10 个内置解析器现已全部支持 `fieldBoxes`，字段可视化与高亮定位不必再自己按文本二次匹配。⚠️ 行为变更：这 3 个解析器的 `fieldBoxes` 由空 map 变为有内容。
- fix(core): 检测框坐标不再被整数化 —— 框坐标与 Python 参考实现逐位对齐。⚠️ 行为变更：检测框坐标会变（约 98% 的框位移 ≤3px），按像素坐标做业务判断的下游需复核；裁剪边界随框位移而变 ⇒ 个别文本框的识别结果会有细微出入。回归测试见 `DbPostProcessorTest`。
- fix(core): PDF 双通道的框坐标统一为渲染图像素 —— 同一份 PDF 里「文本层 + 渲染 OCR」两类框不再整体错位。⚠️ 行为变更：文本层 `box` 坐标整体放大 `renderDpi / 72` 倍（200 DPI 下约 2.78×），按 point 解读坐标的代码需调整；识别文本与解析结果不变。回归测试见 `PdfTextLayerCoordinateTest`。
- fix(structured): 发票明细表的列归属判定补上「值框起点」口径 —— 数值列「值右对齐」版式（如数电票）的明细金额 / 税额以前会整列漏掉，现在能取到。⚠️ 行为变更：这类版式的明细金额 / 税额由 null 变为有值。回归测试见 `InvoiceParserTest`。
- fix(structured): 老版增值税发票的「价税合计（小写）」不再被误取成不含税金额 —— OCR 把 ¥ 认错导致小写金额取不到时，改用中文大写金额反推的值校正。回归测试见 `InvoiceParserTest`。
- fix(structured): 金额字段的货币符号统一归一成半角 `¥` —— 火车票与发票的金额以前随票面字形在 `￥` / `¥` 之间摇摆，下游做前缀比对会漏掉一半样本。⚠️ 行为变更：这两个单据的金额字段货币符前缀恒为半角 `¥`。回归测试见 `MoneyUtilTest`。
- fix(structured): 银行卡有效期补合并框兜底 —— 卡面「VALID THRU 12/25」被 OCR 合成一框时，该字段以前整条静默丢失，现在能剥出值。
- fix(structured): `fieldBoxes` 不再登记「有框无值」的字段 —— 值没识别出来时不再留下高亮框，调用方按 key 取值不会再拿到 null 却看到框。
- fix(structured): 通用解析器的日期归一化不再把长数字串修成假日期 —— 18 位身份证号以前会被修成 `1101-05-19` 这种恰好合法的日期，还能通过形态校验拿到满置信度；现只有「恰好 8 位数字」或「含日期分隔符」的文本才进修复流程。⚠️ 行为变更：长数字串不再被改写成日期。
- fix(build): `mica-ppocr-core` 的 `slf4j-api` 改为 `provided` scope —— 此前所有下游被强塞 slf4j-api 2.0.20，与 Spring Boot 2.7 的 logback-classic 不兼容，可能出现「No SLF4J providers were found」而全站日志哑掉。⚠️ 行为变更：单独引入 `mica-ppocr-core`（不经 starter / plugin）的项目需自行引入 `org.slf4j:slf4j-api`。
- fix(build): 发布时的 javadoc 报错全部清零 —— 失效的类 / 方法引用与缺失的接口注释已修复，四个模块的 javadoc jar 现在零 error、零 warning 生成，发布日志不再整片飘红。
- fix(repo): `.gitignore` 的 medium 档模型豁免规则移到 `*.zip` 之后 —— 新增或重新添加模型 zip 不再被静默忽略。
- fix(test): OpenCV 加载回归测试的 classpath 解析不再依赖 surefire 的运行模式 —— surefire 移除 `forkCount=0`（测试改为 fork 模式）后，测试进程里能看到的 classpath 可能只剩一个「只有 manifest 的 jar」，子进程因而找不到探针类。现改为多来源收集候选、展开 manifest-only jar 后再校验（须能同时定位到探针类与引擎类），fork 与 in-process 两种模式均可用。回归测试见 `PPOcrV6EngineOpenCvLoadTest`。
- perf(core): 检测最大边长限制默认 4000 → 1920 —— 2K~4K 图的检测耗时大幅下降（行驶证 1638 → 951 ms、发票 1495 → 1223 ms、PDF 通道 1374 → 1149 ms）。⚠️ **行为变更**：默认检测分辨率下调，44 张样图 × 10 个解析器比对中无字段变为 null，6 个字段有单字抖动；`detLimitType=max` 且 `detLimitSideLen` 大于 1920 的场景需自行调大。
- perf(core): DB 后处理的二值化改为一次 Java 遍历直出 0/255 掩码 —— DB 后处理耗时 10.2 → 6.8 ms（-33%），每次 OCR 的 native 分配/释放量降到约 2.7 MB。**框坐标与识别文本逐位不变**，回归测试见 `DbPostProcessorTest`。
- perf(core): det / rec 预处理的归一化改为按字节值预计算查表 —— det 预处理 20.5 → 19.4 ms。**归一化张量逐位不变**。
- perf(core): ONNX Runtime 输出张量改为零拷贝读取 —— **每次 OCR 的堆分配降 32%~40%、峰值存活堆降 26%~46%**，端到端耗时降 1%~2%。**识别文本与置信度逐位不变**，回归测试见 `PPOcrV6EngineTensorAccessTest`。
- perf(core): 模型与 PDF 的加载通道改为不整份进堆 —— Java 堆上不再出现与模型等大的数组（medium 档 rec 模型约 73 MiB），扫描件 PDF 也不再整份驻留。**推理结果与 PDF 解析结果均逐位 / 逐字不变**。⚠️ 行为变更：jar 内的 `classpath:` 资源仍走字节版；PDFBox 会持有该文件的读句柄直到文档关闭 —— Windows 上处理期间该文件不能删除 / 改名。回归测试见 `ModelSessionLoadingTest` / `PdfEngineRunPdfIntegrationTest`。
- perf(structured): 结构化解析层的正则全部预编译 + 标签定位不再重复扫描 —— 单次正则调用快 5.4×（matches）/ 2.1×（replaceAll），解析耗时降 ~22%、堆分配降 60%~68%。**解析结果逐字不变**。
- perf(structured): 解析日志的级别按「是否确定有误」重排 —— 10 个内置解析器的字段级未命中（"未匹配到户号"等）与 `LabelMatcher` 的「位置匹配格式异常，改走正则兜底」一律由 `warn` 调成 `debug`，并把**失败原因与处理建议写进消息本身**（形如「标签定位与数字正则兜底都没命中；该版面可能本就没有此字段，如户口本副页」），开 `debug` 即可定位。⚠️ 行为变更：校验位不符、版面完全认不出、结果类字段名未登记这类「确定有误」仍保留 `warn` 并补上可执行的修复建议；行驶证车辆类型改为**按最终值告警** —— 词表纠错能救回来的值不再告警，只有纠不回来才提示；批量识别工具把文件名与解析日志打进同一条流，避免 stdout / stderr 错位对不上是哪张图。
- refactor(core): PDF 依赖改为可选 —— 只做图片 OCR 的项目不再被动背上 pdfbox + fontbox。⚠️ **行为变更**：需要处理 PDF 输入的项目要显式引入 `org.apache.pdfbox:pdfbox:3.0.8`；未引入时 `run(byte[])` 收到 PDF 输入抛 `IllegalStateException` 并指明要补的依赖。
- refactor(core): 移除 JTS 依赖 —— 多边形偏移（unclip）改为纯 Java 实现，运行时不再有第三方几何库依赖，**unclip 单次调用 5.34 → 1.63 μs、每次堆分配 12.7 KB → 2.7 KB**。**检测框坐标与识别文本逐位不变**，回归测试见 `OffsetTest`。

### v1.2.5 - 2026-11-01
- feat(structured): 新增通用解析器（声明式 schema 入口）。`structured/parser/generic/` 提供 `OcrFieldSchema` / `OcrStructuredParser` / `OcrStructuredResult` / `FieldSpec` / `FieldRule` / `ValueNormalizer` / `ValueLocator` 共 7 个类，新增单据类型写一份 schema 即可抽取字段、无需再实现解析器类，与存量 10 个强类型 parser 并行存在；取值走「标签定位 → 合并框剥值 → 正则兜底」，校验位与字段置信度复用 `Validations` / `FieldConfidence`，Spring Boot / Solon `PPOcrTemplate` 同步新增 `generic(schema)`。
- feat(structured): 补齐「正确性」层 —— 结构化结果新增字段级置信度与人工复核出口：`BaseStructuredResult` 新增 `fieldConfidences` / `needsReview` / `reviewReasons`；新增 `core/Validations.java` 提供 GB 11643 / Luhn / GB 32100 三套校验位（`PASS` / `FAIL` / `UNCHECKABLE` 三态），已接入身份证、银行卡、营业执照、驾驶证四个解析器。**校验不通过时置信度直接归零（不是打折）**，但**字段值仍然保留** —— 丢值会让下游比现在更糟；「字段缺失」也不等于「值不可信」，是否复核由解析器按版面预期显式标记。
- feat(structured): **证件号回填性别** —— 身份证号与驾驶证证号的倒数第二位即性别位（奇男偶女）。OCR 把"性别"整块漏识别时，号码本身能救回性别（`FieldSource.BACKFILL`），比直接留 null 有用得多。18 位取第 17 位、15 位旧证取末位。
- feat(structured): 新增 `core/DateRepair.java`，把被 OCR 弄乱分隔符的日期还原成 `yyyy-MM-dd`（"2015-0518"短横线被认成 0、"2015年3月5日"单位数月日补零、"2017-05-1.2"小数点把 12 拆成 1+2）。⚠️ **"纯数字 8 位"路径必须排在"结构化切分"之前**（后者会把 `2017-05-1.2` 切成 `2017-05-01`，丢掉 12 的 2）；非法日期宁可不修。已接入驾驶证（出生 / 初次领证 / 有效期限）与营业执照（成立日期）。
- feat(structured): `LabelMatcher` 三增强 —— ① 相邻同排片段拼接重建标签；② 新增 `core/LabelAliases.java` 标签别名表，覆盖"多字 / 带空格 / 换说法"三类 OCR 走样，仅在规范标签落空时兜底 ⇒ **只增不减**、不改变既有命中行为；③ 新增 `core/LabelMatchStatus.java`，`LabeledMatch` 增加 `status` 字段区分 `FOUND` / `LABEL_WITHOUT_VALUE` / `NOT_FOUND`。⚠️ 标签查找顺序为 `完整等于 > 以标签开头 > 片段拼接 > fragment 回退 > 别名兜底`，**拼接层必须排在 fragment 回退之前**（片段天然是标签子串，否则永不触发）。⚠️ 行为变更：命中拼接片段时返回合成框而非单个碎片框。
- perf(core): `Offset.area()` / `Offset.perimeter()` 改用纯 Java 实现 —— 原先走 OpenCV `Imgproc.contourArea` / `arcLength`，每次调用都要构造 `MatOfPoint2f` 并跨 JNI 进入 native，单次约 550ns 且**隐式依赖 native 库**；现改为鞋带公式 + `Math.hypot` 边长和，单次约 12ns（≈45×），零对象分配、零 native 触达。**数值逐位等价**（累加顺序与边长求和顺序严格对齐 OpenCV 源码）⇒ `unclipDistance` 输入不变 ⇒ 框坐标与识别文本不变，由 structured 集成测试回归锁定。顺带 `OffsetTest` 不再需要自行 `loadOpenCv()`。
- feat(core): `PPOcrV6Engine` 构造期自动预热 —— 构造器初始化完成后自动跑一遍 det + rec 全链路，用一张 64×64 程序化合成笔画图把 ONNX Runtime 的计算图优化、内存池初始化与 JIT 提前到初始化期。实测（tiny 档，独立 JVM 各 9 次采样）：首调惩罚 113ms → 23ms（消掉 80%），首个请求 688ms → 615ms，初始化期代价约 60ms。预热是引擎的**初始化语义、无开关**（`warmUp()` 为内部方法）；⚠️ 预热图尺寸取 det 的 `limit_side_len`（64×64），使 det 输入即预热图本身、零插值；预热失败只记 WARN，不影响引擎可用性。
- fix(core): `PPOcrV6Engine.close()` 与在途推理的并发崩溃 —— ONNX Session 释放后底层 native 句柄被 free，与推理重叠会访问已释放内存，表现为 **SIGSEGV（JVM 级崩溃，不可捕获）**。现用公平模式 `ReentrantReadWriteLock` 保护会话生命周期：推理入口持读锁（可并发），`close()` 持写锁；`close()` 采用**有界等待 + 超时延迟释放**（默认等 1000ms，超时则引擎立即退役但不释放 native 会话，释放延后到在途推理结束），关停不会被长耗时推理拖住且绝不 use-after-free。⚠️ 行为变更：超时后在途推理可能被中断（抛 `IllegalStateException`）。回归测试见 `PPOcrV6EngineLifecycleTest`。
- refactor(core): OpenCV 原生库加载收敛到 `PPOcrV6Engine` 构造期（`ensureOpenCvLoaded()`），Spring Starter / Solon Plugin 的 `OpenCVNativeLoader` 随之删除。openpnp 的 OpenCV 不会随 JVM 启动自动加载，原先靠各处各记得调一次 `loadLocally()`，漏掉则故障被推迟到**首个推理请求**才以 `UnsatisfiedLinkError` 暴露；现改为构造期 **fail fast**（抛 `IllegalStateException`），保证「构造成功 ⇒ 推理不会撞 native 缺失」。⚠️ 行为变更：`mica.ai.ppocr.enabled=false` 时引擎 bean 不存在 ⇒ **OpenCV 原生库不再加载**，业务方自行使用 `org.opencv.*` 需自己调 `loadLocally()`。
- fix(structured): 银行卡号校验不再放过「各位数字全同」的占位串 —— Luhn 对全零串加权和恒为 0（`0 % 10 == 0`）会误判为通过，导致 `000000000000000000` 这类票据占位符拿到满分置信度且不触发人工复核。现于 Luhn 之前加形态前置校验，各位数字全同即判 `FAIL`，该字段置信度直接归零并置位复核（值仍保留）。含不同数字的正常卡号判定不受影响。
- fix(structured): 证件号回填出生日期不再输出非法日期 —— 号码被 OCR 认错时出生日期段可能拼出「13 月」「32 日」，此前会原样输出并因是推算来源而不触发置信度归零。现统一用 `LocalDate.of` 校验月份范围、当月天数与闰年规则（与 `DateRepair` 同一口径），非法则该字段置空而非给出一个假日期。⚠️ 行为变更：身份证号推出出生日期的格式不变，仅非法日期改为返回空。

### v1.2.4 - 2026-10-25
- feat(core): 接通 `PdfOcrConfig` —— `mica.ai.ppocr.pdf.*` 不再是死配置。`PPOcrV6Config` 新增 `pdfOcrConfig`，`PPOcrV6Engine` 的 PDF 入口改为消费它（原先硬编码 `PdfOcrConfig.defaults()`），影响**文本层可用性判定**与**渲染通道 DPI**；新增 `getPdfOcrConfig()` 便于观测生效值。
- feat(starter): PDF 通道配置两端对齐 —— 新增 `mica.ai.ppocr.pdf.enabled`（`false` 时引擎用默认值）；**校正两端默认值**（`minTextChars` 10→20、`minReadableRatio` 0.6→0.90，与引擎原有实际行为一致），不配置即保持原行为；Solon 端补注册 `PdfAutoConfiguration`（此前拿不到 `PdfOcrConfig` bean）。
- fix(starter): `PdfOcrConfig` Bean 现在**就是引擎使用的配置**，不再是只读副本 —— 业务方自定义同名 Bean 会直接改变引擎行为，此前会被静默忽略（容器里是自定义值、引擎仍用 yml/默认值）。⚠️ 行为变更：`pdf.enabled=false` 时 Bean 仍然存在（取默认值），此前是不注册 Bean；两端均容忍该 Bean 缺失（回落到 yml 派生值），不会因排除自动配置类而启动失败。
- fix(starter): 修复 `mica.ai.ppocr.enabled=false` 致容器启动失败 —— Spring 端 `StructuredParserAutoConfiguration` 曾漏挂总开关，其 10 个解析器 Bean 以 `PPOcrV6Engine` 为构造参数注入，引擎 Bean 因主配置被关闭而不存在时直接抛 `NoSuchBeanDefinitionException`，**容器 refresh 失败**。现把 `PPOCRAutoConfiguration` / `PdfAutoConfiguration` / `StructuredParserAutoConfiguration` 三者统一挂到 `mica.ai.ppocr.enabled`（Spring `@ConditionalOnProperty`、Solon `@Condition(onExpression)`），关闭 Starter 时**不注入任何 Bean**、容器照常启动。⚠️ 行为变更：关闭 Starter 时两端都不再留下 `PdfOcrConfig` Bean（此前会残留一个）。
- feat(parser): 支持按版面类型声明专属 DB 检测参数。`BaseStructuredParser` 新增 `detParams()` 钩子（默认 `null` = 引擎默认），一站式 `parse(...)` 自动带上，显式传入优先；已落地在 `PddLuckyBagParser.DET_PARAMS`（海报类大字号稀疏数字放宽 `boxThresh`、收紧 `unclipRatio`）。
- perf(core): 三处预处理（det / rec / doc_ori）内存融合 —— 归一化结果直接写入 CHW / NCHW，去掉 HWC flat 中间数组与 CV_32F 中间 Mat，峰值堆内存减半。det（3000×4000 图）275 MB → 137 MB、110 ms → 42 ms（2.6×）；rec（50 框 × 1200px 宽）79.1 MB → 39.8 MB、21.1 ms → 15.9 ms，另省约 40 MB native 内存。uint8 → CV_32F 与 uint8 → 提升为 float 在 0~255 上逐位相同，数值与 Python 参考实现保持 bit-exact，由三个新增预处理测试回归锁定。
- fix(core): 修复文档方向预处理的 native 缓冲滞留 —— 中心裁剪子 Mat 视图与 resize 本体原先释放顺序颠倒，现改为「先视图、后本体」（引用计数 2 → 1 → 0）。
- fix(core): 识别 / 文档方向预处理显式校验输入为 8bit 3 通道 Mat —— 归一化按「每像素 3 字节」逐行读，而 `Mat.get(row, 0, byte[])` 是从 (row, 0) 起连续读满数组长度：通道数 &lt; 3 会**跨行读**（把相邻行数据当本行像素），&gt; 3 会**通道步长错位**，会**静默产出错误的归一化张量**。OpenCV 虽有「缓冲长度须为通道数整数倍」的前置校验，但 1 通道（灰度图）恒能绕过。旧实现越界即抛 `ArrayIndexOutOfBoundsException`，故障模式由「响亮崩溃」退化为「静默错误」，现改为显式抛 `IllegalArgumentException`。
- fix(test): 修复 `MemoryLeakReproTest` 误报 —— 判据参考点由 round 5 改为 `max(round 5, round 10)`，并移除 `stabilizeJvmMemory()` 的早退守卫。round 5 紧跟强制 GC，是堆刚被 uncommit 的人为凹点，后续正常回升被算成「增长」；实测误报样本 round 20 仍比 baseline **低 26.8 MB**，却因以 round 5 为参考被判为 +87 MB 泄漏。触发条件是 surefire `forkCount=0` 下全量套件与单独跑的基线状态不一致（堆已被前序测试撑到 1 GB → 稳定化被跳过），修正后两种场景同构。
- perf(structured): 结构化解析热路径分配优化 —— 火车票解析器 3 处 `Pattern.compile` 提为类常量；户口本解析器标签片段数组提为类常量（消除逐框每次约 110 个 String 引用分配）；银行卡持卡人反查 O(n²) → O(n)（语义不变）。
- refactor(core): 清理零调用死代码 —— `Offset.toFloat`，以及 PDF 通道三个无 `detParams` 的私有重载。
- feat(pdd): 拼多多福袋结构化结果新增类型字段 —— 新增 `PddLuckyBagType` 枚举（`LUCKY_BAG` / `FRUIT` / `UNKNOWN`），`getType()` 区分「百亿补贴 抽福袋」与「百亿补贴 水果分享券」两类分享图（按标题 / 口号 / 背景水印文案判定）；`fieldBoxes` 同步回填 "type" 关键框。

### v1.2.3 - 2026-09-12
- feat(ppocr): run 系列方法全面支持按调用覆盖 DB 参数。`run` / `runMat` 新增 `DbDetParams` 重载（thresh / boxThresh / unclipRatio / maxCandidates / minSize），按调用临时调整检测阈值、无需改动引擎构造期配置，线程安全（临时构造 DbPostProcessor，不修改共享状态）；同步下沉到 PDF 双通道，`BaseStructuredParser` 新增 5 个 `parse(..., DbDetParams)` 重载，Spring Boot / Solon `PPOcrTemplate` 同步支持。
- fix(ppocr): 修复词典空白 token 处理导致识别结果丢空格、英文单词粘连问题。CtcLabelDecoder 对齐 Python 参考实现（仅剥 `\n\r`），原样保留词典中间全角空格（U+3000）与末尾 ASCII 空格两个空白 token，并新增回归测试锁定。github #23 感觉 @muhm21cn 反馈。
- fix(security): 修复发票大写金额转换 `parseJiaoFen` 的整型隐患（`curDigit` 由 long 改为 int），消除 CodeQL 告警（java/implicit-cast-in-compound-assignment）。

### v1.2.2 - 2026-09-07
- feat(core): 新增 PDF 双通道模块 文字型 PDF；扫描件自动降级 PDFBox 渲染位图（DPI 可配，默认 200）。
- feat(core): 新增 DbDetParams + detectMat(Mat, DbDetParams) 按调用覆盖 DB 阈值 (github issue #24) 感谢 @wangj-pc 反馈。
- fix(structured): 修复发票商品名称跨行被误拆为两条明细。明细行的"锚"是数值列（金额/税额），`InvoiceTableParser` 新增续行合并。
- fix(core): 修复 GPU 加速 provider 未注册问题 gitee #IKDEZI 感谢 @wuyuan 反馈。

### v1.2.1 - 2026-09-01
- feat(structured): 优化行驶证结构化解析。
- feat(structured): 发票解析统一入口 + 支持新版电子发票（数电票）。
- fix(structured): 修复发票解析器地址电话/开户行账号多框拼接与发票号码解析。

### v1.2.0 - 2026-08-27
- fix(core): 修复动态分辨率下内存持续增长（github #14 根治）：新增 `enableCpuMemArena`（默认 false）、`enableMemoryPattern`（默认 false）配置，关闭 ONNX Runtime CPU arena / 内存模式优化，临时内存用完即释放，Docker 等内存受限环境不再 OOM；新增 `execMode` 配置（sequential / parallel）暴露 ORT 执行模式。Spring Boot Starter 与 Solon 插件同步暴露三个配置项。
- refactor(core): 全面支持 Java 8（`record` / `List.of` / `Path.of` 等 Java 9+ API 替换为 `CollUtil` 工具与 Lombok `@Value` 风格，Spring Boot Starter 改用 `@Configuration` 兼容 2.5~4.x）。

### v1.1.7 - 2026-08-26
- feat(pdd): 新增拼多多福袋 OCR 结构化解析器（PddLuckyBagParser / PddLuckyBagResult），从「百亿补贴 抽福袋」分享图提取 8 位福袋码（邀请码）。
- feat(idcard): 优化性别解析和住址提取逻辑，增强兼容性。性别解析支持合并框切割（兼容"性别男民族汉"双标签连写合并框及"性""别"字缺失场景）。github #13 感谢 `@iamxiaojianzheng` 贡献。
- fix(idcard): 优化身份证地址跨行解析逻辑与消除多标签合并框告警 gitee #13 感谢 `@xiaojianzheng` 贡献。
- fix(idcard): 提升身份证识别的精度 gitee !2 感谢 `@张海阳` 贡献。
- fix(vehicle): 新增真实 OCR 样本单元测试验证合并框"所有人xxx"正确剥离前缀；测试覆盖车辆类型和所有人的正确解析；保留旧的多语言标签回退逻辑，兼顾更多场景识别。
- fix(household): 修正户籍信息日期识别和关系字段匹配逻辑。`parseRelationship` 对"与户主关系"标签严格 y 中心匹配避免误匹配上下行内容。
- fix(core): 修复 PPOcrV6Engine.decodeMat 泄漏 MatOfByte native buffer。github #14 感谢 `@iamxiaojianzheng` 反馈。

### v1.1.6 - 2026-08-21
- fix(config): 还原 detLimitSideLen、detLimitType 默认组合为 64 + min，更适合证件类解析。

### v1.1.4 - 2026-08-21
- feat(structured): 新增火车票和出租车票 OCR 结构化解析器。
- feat(parser): 新增户口本（常住人口登记卡）OCR 结构化解析器。支持姓名、性别、出生地、民族、籍贯、出生日期、户号等字段的标签匹配和正则兜底识别，处理标签切碎、多行标签及跨框合并等 OCR 异常情况。
- feat(idcard): 兼容 15 位身份证号解析，并增加按身份证号推算出生日期的兜底。gitee #IK94VR 感谢 `@zhanghaiyang` 反馈
- feat(core): 模型路径支持 `classpath:` 前缀，可把模型打进 Spring Boot Fat Jar。tiny、small 模型尺寸较小方便内置，简化部署。
- refactor(config): 文档方向分类阈值由 0.3 调至 0.4。detLimitSideLen、detLimitType 默认组合由 64 + min 改为 960 + max（PaddleX v4 / v5 / v6 的官方推荐组合）。
- refactor(core): 简化 PPOcrTemplate 结构化解析器管理实现。构造器参数从固定多个解析器改为列表形式，用 LinkedHashMap 按类型索引解析器并支持通用 get(Class) 获取；Solon 与 Spring Boot Starter 同步新增户口本解析器注册及参数校验。
- docs(skill): 新增 `mica-ppocr-custom-parser` skill，覆盖自定义结构化解析器全链路。

### v1.1.3 - 2026-08-15
- feat(idcard): 优化身份证多标签合并框解析逻辑。新增正面字段标签数组，支持"性别男民族汉"双标签连写的合并框切分；性别、民族字段解析兼容标签与数值合并场景；身份证号解析加入正则兜底，处理标签残缺或合并场景；补充标签残缺及标签与值合并场景的单元测试。
- refactor(core): 重构结构化解析器基类及测试基类。BaseStructuredParser 由接口改为抽象类，统一持有 PPOcrV6Engine 引擎并提供一站式 parse() 实现，子类构造时绑定引擎、仅需重写 parseResults；BaseTest 支持泛型，统一管理引擎创建、OCR 调用及结构化结果打印；测试辅助方法抽取至 ParserTestSupport，删除静态单例与工具类风格入口，提升扩展性与代码复用性。
- refactor(parser): 优化银行卡、驾驶证、身份证等解析器代码结构。持卡人姓名黑名单、驾驶证非签发机关标签前缀等提为类常量；LabelMatcher 泛型参数改为 Function 并返回不可变 List.copyOf，查询标签框日志级别由 WARN 降为 DEBUG；统一多行拼接 skipTexts 参数为 Set；删除发票解析中过时的字符串截断与片段检测方法，行为完全等价。
- refactor(PPOcrTemplate): 简化 PPOcrTemplate 模板，各个结构化解析器改为链式调用。

### v1.1.2 - 2026-08-13
- feat(solon): 新增 mica-ppocr-solon-plugin Solon 插件适配模块，提供 PPOcrTemplate 一站式封装与结构化解析器自动装配，能力与 Spring Boot Starter 对齐；补充 Solon 端到端集成测试验证插件装配与 OCR 全流程可用性。
- feat(structured): 新增营业执照结构化解析器（BusinessLicenseParser），抽取社会信用代码、单位名称、住址、法定代表人、有效日期至、成立日期、类型、注册资本、经营范围共 9 个字段；基于"标签定位 + 位置匹配"策略覆盖横版/竖版版式，处理 OCR 常见噪声（信用代码合并/截断、名称与类型 fragment 拆字、经营范围多行拼接等）；LabelMatcher 扩展 matchPattern / findLabelBox / collectMultiLineRight 等基础能力供复用；Spring Boot Starter 自动注册 BusinessLicenseParser bean，PPOcrTemplate 新增 parseBusinessLicense(...) 5 种入参重载；配套 5 张真实样本 + 可视化产物。
- refactor(structured): 优化 BusinessLicenseParser 编码规范（行为完全等价，47 个单元测试 + 9 个 starter 测试全绿）：所有字段标签字符串提为 LABEL_* 常量（12 个）消除散落字面量；信用代码长度、置信度阈值等魔术数字集中到"调参常量"分组；TYPE_KEYWORD / LEGAL_PERSON_LABELS / SCOPE_SKIP_FRAGMENTS 等从方法局部提升为类常量；parseType / parseLegalPerson / parseBusinessScope / parseAddress 按语义拆出若干子函数便于单测；stripMergedLabel / stripFragmentPrefix / stripMergedScope 改返回 LabeledMatch 便于日志携带原始框；javadoc 字段命名同步修正（住所→住址，营业期限→有效日期至）并补充分拆方法语义；if 单行加花括号、长行按 if/else 分行、fragment 判空逻辑简化等风格统一。
- feat(structured): 新增增值税发票结构化解析支持（InvoiceParser）；PPOcrTemplate 增添增值税发票多种入参解析方法；Spring Boot 与 Solon 自动配置同步注册 InvoiceParser 解析器单例；测试资源补充 3 张发票 OCR JSON（上海增值税普通发票、湖北增值税普通发票、江苏增值税专用发票）含完整文本及位置信息，为解析器提供多样化版式样本。
- refactor(logging): 结构化解析模块日志级别全面由 info 调整为 debug：营业执照解析、驾驶证签发机关正则兜底、身份证号正则兜底命中、标签剥值及正则兜底、行驶证各字段兜底匹配等日志统一降为 debug，显著降低控制台输出噪音。
- chore(build): 优化 solon 插件编译与配置元数据支持；pom.xml 补充 solon-configuration-processor（scope=provided）并调整 maven-compiler-plugin 的 annotationProcessorPaths；新增 src/main/resources/META-INF/solon/additional-solon-configuration-metadata.json，为 detLimitType 字段补充 min/max enum hints，同时支持 camelCase 与 kebab-case 双写法输入；构建时自动合并生成 solon-configuration-metadata.json。
- docs(readme): 依赖项 groupId 更正为 net.dreamlu；新增营业执照、增值税发票解析器相关说明与代码示例；Solon 插件适配相关文档同步更新。

### v1.1.1 - 2026-08-13
- feat(ocr): 支持 PP-OCRv6 文档方向分类（use_doc_orientation_classify）。使用 PP-LCNet_x1_0_doc_ori 模型（4 类：0°/90°/180°/270°），在 OCR 检测前对整图做方向校正，避免用户侧倒拍/横拍导致识别失败。新增 PPOcrV6Config.useDocOrientationClassify / docOrientationModelPath / docOrientationThresh 配置项；PPOcrV6Engine.runMat 在检测前自动完成方向分类 + 旋转；行为完全向后兼容（默认关闭）。gitee #IK86TX 感谢 `@goalsword` 建议。
- refactor(engine): PPOcrV6Engine 内部代码精简。`run(Path)` / `detect(Path)` 抽出 `loadMat(Path)` 私有方法消除 native-vs-fallback 重复；`closeSessions` 用 for 循环消除 3 段重复 try/catch；`runMat` 拆为"Mat 生命周期管理"和"核心流水线"两层，单层嵌套；`classifyAndRotateDocOrientation` 改用 switch 表达式。净减 12 行，行为完全不变。
- perf(core): 性能优化 + 修 native Mat 泄漏。DocOrientationPreprocessor 修 resizeShort 返回新 Mat 未 release 的泄漏（约 1.5 MB/调用，长期运行 OOM 风险）；CtcLabelDecoder 解码循环 3 合并为 1 次（call(float[][][]) 同步：argmax + max + CTC 单次扫描）；CtcLabelDecoder.stripTrailing 改用 Java 11+ String.stripTrailing；DbPostProcessor.boxScore 去冗余 float[][] 深拷贝；PPOcrTemplate 4×5 解析器便捷方法去中间跳转；9 个测试全部通过。
- docs(readme): 补充 PP-OCRv6 文档方向分类（use_doc_orientation_classify）使用说明；§2 模型目录新增 doc_ori 可选模型；新增 §4.3 完整子章节（模型下载 / Java 代码 / Spring Boot yml / 性能代价 / 与弃用 use_angle_cls 的关系）。
- chore(build): onnxruntime 依赖版本降级为 1.18.0，兼容更多系统版本 gitee #IK8695 感谢 `@goalsword` 反馈

### v1.1.0 - 2026-08-12
- feat(parser): 新增 mica-ppocr-structured 结构化解析模块，支持行驶证、身份证、银行卡、驾驶证 4 类证件；提供 SPI 接口 BaseStructuredParser 与公共骨架 LabelMatcher（标签定位 + 位置匹配 + 正则兜底）。
- feat(starter): 新增 PPOcrTemplate 一站式封装（mica-ppocr-spring-boot-starter），自动装配 PPOcrTemplate 与 4 个结构化解析器 Bean；提供纯 OCR 识别及 4 类证件结构化解析便捷方法。
- feat(core): 结构化结果支持可视化坐标，新增 BaseStructuredResult 抽象类，统一持有 rawResults（完整 OCR 原始框）与 fieldBoxes（字段→坐标列表映射）。
- refactor(core): 公开 API 去掉 Mat 入参；PPOcrV6Engine 的 run / detect 统一委托到 Path 版本（默认 FS 走 OpenCV native 读取，非默认 FS 自动回退 Files.readAllBytes → byte[]），新增 String / File / Path / byte[] / InputStream 5 种入参重载；原 Mat 版重命名为 runMat / detectMat / recognizeMat（public，标记为"已持有 Mat 复用"的高级场景，调用方负责 release）；内部统一 try-finally 释放 Mat，调用方无需任何 native 内存管理。

### v1.0.1 - 2026-08-10
- fix(core): 释放原生推理资源，避免本地句柄泄漏；新增泄漏回归测试并加固构造器清理路径。
- refactor(opencv): OpenCV 加载方法由 loadShared 改为 loadLocally

### v1.0.0 - 2026-08-07
- feat(core): 实现 PP-OCRv6 文字检测与识别核心功能（DB 后处理 + CTC 解码）。