/*
 * Copyright (c) 2019-2026, dreamlu.net All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.dreamlu.mica.ai.ppocr.config;

import ai.onnxruntime.OrtSession.SessionOptions.ExecutionMode;
import lombok.Builder;
import lombok.Getter;
import net.dreamlu.mica.ai.ppocr.pdf.PdfOcrConfig;

/**
 * PP-OCRv6 引擎配置。
 *
 * <p>使用 Builder 模式构建，所有参数均有合理默认值。
 */
@Getter
@Builder(toBuilder = true)
public final class PPOcrV6Config {

	/**
	 * 检测模型路径（必填）
	 */
	private String detModelPath;

	/**
	 * 识别模型路径（必填）
	 */
	private String recModelPath;

	/**
	 * 识别字符字典路径（必填）
	 */
	private String recCharDictPath;

	/**
	 * 检测：限制边长（默认 64）。
	 *
	 * <p>当原图长边或短边（由 {@link #detLimitType} 决定）超过该值时按比例缩放，
	 * 否则保持原图分辨率。64 + {@code detLimitType="min"} 是 PP-OCR 面向
	 * 证件 / 卡证类小图场景的经典组合：保证短边至少 64，像素信息充足，
	 * 对 4K/2K 大图也不会做无效放大。
	 */
	@Builder.Default
	private int detLimitSideLen = 64;

	/**
	 * 检测：限制类型，min 或 max（默认 min）。
	 *
	 * <p>{@code min} 表示约束"短边"，{@code max} 表示约束"长边"。
	 * 证件类场景默认使用 {@code min}，配合较小的 {@link #detLimitSideLen}
	 * 即可获得稳定识别效果；通用文档 / 自然场景可改用 {@code max} + 较大边长。
	 */
	@Builder.Default
	private String detLimitType = "min";

	/**
	 * 检测：最大边长限制（默认 1920）。
	 *
	 * <p>在 {@code detLimitType="min"} + {@code detLimitSideLen=64} 的默认组合下，
	 * 这是<b>唯一的缩放闸门</b> —— 短边 ≥ 64 的图会按原分辨率送进检测模型，
	 * 只有最长边超过本值才会被整体缩放。
	 *
	 * <p>1920 是实测安全线（tiny 档，44 张样图 × 10 个解析器逐字段比对）：
	 * <ul>
	 *   <li><b>无任何字段变为 null</b>；6 个业务字段有单字抖动（4 变差、2 变好），
	 *       其余全部一致；</li>
	 *   <li>1536 起出现静默串值（发票号码被错配到别的框），1280 出现车牌丢字
	 *       （"NBU1346" → "BU1346"）。</li>
	 * </ul>
	 *
	 * <p>⚠️ 用 {@code detLimitType="max"} 且 {@code detLimitSideLen} &gt; 1920 的场景
	 * 行为会变（原本按长边缩放，现在会被本值二次截断），这类用户需自行调大。
	 */
	@Builder.Default
	private int detMaxSideLimit = 1920;

	/**
	 * 检测：DB 后处理二值化阈值
	 */
	@Builder.Default
	private float detThresh = 0.3f;

	/**
	 * 检测：DB 后处理 box 阈值
	 */
	@Builder.Default
	private float detBoxThresh = 0.6f;

	/**
	 * 检测：DB 后处理 unclip 比率
	 */
	@Builder.Default
	private float detUnclipRatio = 1.5f;

	/**
	 * 识别：输入图像形状 [C, H, W]
	 */
	@Builder.Default
	private int[] recImageShape = {3, 48, 320};

	/**
	 * 识别：批处理大小
	 */
	@Builder.Default
	private int recBatchSize = 6;

	/**
	 * 是否优先使用 GPU 加速（默认 false，强制 CPU）
	 */
	@Builder.Default
	private boolean preferAccelerator = false;

	/**
	 * CUDA 设备号（0-based，默认 0，即 ONNX Runtime 默认设备）。
	 *
	 * <p>仅在 {@link #preferAccelerator} = true 且实际选中 {@code CUDAExecutionProvider}
	 * 时生效，对应 {@code SessionOptions#addCUDA(int)}；多卡 Linux 服务器可指定 1、2 等，
	 * 负数按 0 处理。CPU / CoreML / 未启用加速时本项被忽略。
	 *
	 * <p>需使用 {@code onnxruntime_gpu} 包及匹配的 CUDA / cuDNN，否则注册失败自动回退 CPU。
	 */
	@Builder.Default
	private int cudaDeviceId = 0;

	/**
	 * 是否启用文档方向分类（PP-OCRv6 use_doc_orientation_classify，对应 PP-LCNet_x1_0_doc_ori）
	 */
	@Builder.Default
	private boolean useDocOrientationClassify = false;

	/**
	 * 文档方向分类模型路径（useDocOrientationClassify=true 时必填）
	 */
	private String docOrientationModelPath;

	/**
	 * 文档方向分类阈值：模型判定「需要旋转」的把握下限，范围 [0, 1]，默认 0.91。
	 *
	 * <p>doc_ori 模型输出自带 Softmax（概率），后处理直接取 argmax；阈值比较的是
	 * 「非正立」三类（90°/180°/270°）的概率之和，低于该值按 0°（不旋转）处理 ——
	 * 等价于「模型判定为正立的概率 ≤ 9% 才旋转」。
	 *
	 * <p>取值依据（实测 doc_ori 模型的 4 类概率，45 张样本图 × 4 个朝向 = 180 个样本）：
	 * <ul>
	 *   <li>真实倒置图 idcard1：模型判定为正立的概率 0.044 → 远低于 0.09，正常旋转</li>
	 *   <li>正向图误判 bankcard5 / taxi3 / taxi1 / invoice5：正立概率 0.101 / 0.152 / 0.175 / 0.225 → 均高于 0.09，不会误旋转</li>
	 *   <li>0.09 是「零误旋转」前提下旋转召回最高的取值：125 个方向判定正确的倒置样本中 113 个被正确旋转</li>
	 * </ul>
	 *
	 * <p>调高（如 0.95）更保守（更少旋转）；调低（如 0.8）更激进（更多旋转，但可能误转正向图）。
	 */
	@Builder.Default
	private float docOrientationThresh = 0.91f;

	/**
	 * ONNX Runtime 线程数
	 */
	@Builder.Default
	private int intraOpNumThreads = 1;

	/**
	 * ONNX Runtime 线程数
	 */
	@Builder.Default
	private int interOpNumThreads = 1;

	/**
	 * 是否启用 ONNX Runtime CPU memory arena（默认 false，关闭）。
	 *
	 * <p>arena 会为后续推理预留内存并复用，输入 shape 固定时能减少 malloc 开销；
	 * 但 OCR 场景输入分辨率随图片变化（det 输入为原始分辨率），
	 * arena 高水位会随历史出现过的最大图持续抬升，且<b>推理结束后不归还 OS</b>：
	 * <ul>
	 *   <li>识别同一张图（固定 shape）→ arena 复用，内存稳定</li>
	 *   <li>持续识别新图片（新 shape）→ arena 不断扩展，Docker 等内存受限环境下
	 *       表现为内存持续增长直至 OOM（issue #14）</li>
	 * </ul>
	 *
	 * <p>关闭后每次推理的临时内存用完即释放，内存占用稳定可控，
	 * 代价是推理吞吐约有 10% 左右的损耗（参考 RapidOCR 实测）。
	 * 仅当输入分辨率固定且追求极致吞吐时才建议开启。
	 */
	@Builder.Default
	private boolean enableCpuMemArena = false;

	/**
	 * 是否启用 ONNX Runtime 内存模式优化（默认 false，关闭，与 {@link #enableCpuMemArena} 同步使用）。
	 *
	 * <p>内存模式优化会在首次推理时按计算图预分配中间激活张量，
	 * 后续推理复用，shape 固定时收益明显；shape 变化时会按新图重新规划。
	 * 与 CPU arena 配合时（默认行为）二者都会持续吃内存；
	 * 在容器 / 内存受限环境下建议与 {@code enableCpuMemArena} 一起关闭。
	 *
	 * <p>关闭后每次推理按需分配/释放临时张量，内存峰值可控，
	 * 吞吐约有 10% 左右的损耗。
	 */
	@Builder.Default
	private boolean enableMemoryPattern = false;

	/**
	 * ONNX Runtime 执行模式（默认 "sequential"）：sequential / parallel（大小写不敏感）。
	 *
	 * <p>对应 {@code OrtSession.SessionOptions#setExecutionMode}：
	 * <ul>
	 *   <li>{@code sequential}（默认）：计算图节点按拓扑序逐个执行，内存占用低；
	 *       PP-OCR 的 det / rec 是独立 session 且流水线严格串行，串行模式足够。</li>
	 *   <li>{@code parallel}：计算图内无依赖的节点并行执行，吞吐更高，
	 *       但需要配合 {@link #interOpNumThreads} &gt; 1，且内存占用更高。</li>
	 * </ul>
	 *
	 * <p>非法值回退 {@code sequential} 并告警。
	 */
	@Builder.Default
	private ExecutionMode execMode = ExecutionMode.SEQUENTIAL;

	/**
	 * PDF 双通道配置（默认 {@link PdfOcrConfig#defaults()}）。
	 *
	 * <p>控制 PDF 通道的三件事：
	 * <ul>
	 *   <li>{@code renderDpi}：渲染通道输出 DPI（默认 200）</li>
	 *   <li>{@code minTextChars} / {@code minReadableRatio}：文本层可用性双阈值，
	 *       不达标时降级到「渲染 + OCR」通道</li>
	 *   <li>{@code forceOcr}：跳过文本层探测，所有页面强制走「渲染 + OCR」</li>
	 * </ul>
	 *
	 * <p>该配置由 {@link net.dreamlu.mica.ai.ppocr.engine.PPOcrV6Engine} 的 PDF 入口消费
	 * （{@code run(byte[])} / {@code run(Path)} 自动嗅探到 PDF 时生效）；
	 * 图片通道不受影响。
	 */
	@Builder.Default
	private PdfOcrConfig pdfOcrConfig = PdfOcrConfig.defaults();

	/**
	 * 返回使用全部默认字段的 PPOcrV6Config。
	 *
	 * @return 默认配置
	 */
	public static PPOcrV6Config defaults() {
		return builder().build();
	}

	/**
	 * 通用配置源：把任意具有同名 getter 的属性对象转换为 {@link PPOcrV6Config}。
	 *
	 * <p>用于消除 spring-boot / solon 两端自动配置中 18 行
	 * {@code builder().detModelPath(...).recModelPath(...)...} 复制：
	 * 两端只需让各自的 {@code PPOCRProperties} 实现本接口，
	 * 即可调用 {@code PPOcrV6Config.from(properties)} 一行完成转换。
	 *
	 * <p>core 不直接依赖 spring-boot / solon，避免编译期绑定两端框架；
	 * 接口契约以"用得到的 getter 名"为白名单，由两端实现自行暴露。
	 *
	 * @author L.cm
	 */
	public interface Source {
		/**
		 * 检测模型路径。
		 *
		 * @return 检测模型文件路径
		 */
		String getDetModelPath();

		/**
		 * 识别模型路径。
		 *
		 * @return 识别模型文件路径
		 */
		String getRecModelPath();

		/**
		 * 识别字符字典路径。
		 *
		 * @return 字符字典文件路径
		 */
		String getRecCharDictPath();

		/**
		 * 检测限制边长。
		 *
		 * @return 限制边长（默认 64）
		 */
		int getDetLimitSideLen();

		/**
		 * 检测限制类型。
		 *
		 * @return {@code min}（约束短边）或 {@code max}（约束长边）
		 */
		String getDetLimitType();

		/**
		 * 检测最大边长限制。
		 *
		 * @return 最大边长（默认 1920）
		 */
		int getDetMaxSideLimit();

		/**
		 * DB 后处理二值化阈值。
		 *
		 * @return 二值化阈值（默认 0.3）
		 */
		float getDetThresh();

		/**
		 * DB 后处理 box 阈值。
		 *
		 * @return box 阈值（默认 0.6）
		 */
		float getDetBoxThresh();

		/**
		 * DB 后处理 unclip 比率。
		 *
		 * @return unclip 比率（默认 1.5）
		 */
		float getDetUnclipRatio();

		/**
		 * 识别输入图像形状。
		 *
		 * @return 形状数组 [C, H, W]（默认 {3, 48, 320}）
		 */
		int[] getRecImageShape();

		/**
		 * 识别批处理大小。
		 *
		 * @return 每批裁剪图数量（默认 6）
		 */
		int getRecBatchSize();

		/**
		 * 是否优先使用 GPU 加速。
		 *
		 * @return true 表示优先使用加速器
		 */
		boolean isPreferAccelerator();

		/**
		 * CUDA 设备号（0-based）。默认方法，保证既有 {@link Source} 实现二进制 / 源码兼容。
		 *
		 * @return CUDA 设备号（默认 0）
		 */
		default int getCudaDeviceId() {
			return 0;
		}

		/**
		 * 是否启用文档方向分类。
		 *
		 * @return true 表示启用 doc_ori
		 */
		boolean isUseDocOrientationClassify();

		/**
		 * 文档方向分类模型路径。
		 *
		 * @return doc_ori 模型文件路径；未启用方向分类时为 null
		 */
		String getDocOrientationModelPath();

		/**
		 * 文档方向分类置信度阈值。
		 *
		 * @return 阈值（默认 0.4），低于此值视为 0°
		 */
		float getDocOrientationThresh();

		/**
		 * ONNX Runtime intra-op 线程数。
		 *
		 * @return 单次算子内部的并行线程数（默认 1）
		 */
		int getIntraOpNumThreads();

		/**
		 * ONNX Runtime inter-op 线程数。
		 *
		 * @return 图节点之间的并行线程数（默认 1）
		 */
		int getInterOpNumThreads();

		/**
		 * ONNX Runtime 执行模式。
		 *
		 * @return {@code SEQUENTIAL} 或 {@code PARALLEL}
		 */
		ExecutionMode getExecMode();

		/**
		 * 是否启用 ONNX Runtime CPU memory arena。
		 *
		 * @return true 表示启用 arena（默认关闭）
		 */
		boolean isEnableCpuMemArena();

		/**
		 * 是否启用 ONNX Runtime 内存模式优化。
		 *
		 * @return true 表示启用内存模式（默认关闭）
		 */
		boolean isEnableMemoryPattern();
	}

	/**
	 * 把 {@link Source} 配置源转换为 {@link PPOcrV6Config}。
	 *
	 * <p>约定：null 字段（如未配置的 docOrientationModelPath）会保留为 null，
	 * 由 {@code PPOcrV6Engine} 构造器按 {@code useDocOrientationClassify} 决定是否必填。
	 *
	 * <p>⚠️ PDF 通道配置（{@link #pdfOcrConfig}）<b>不在 {@link Source} 白名单内</b> ——
	 * {@code Source} 是对外公开的接口契约，新增抽象方法会破坏既有第三方实现
	 * （新增属性一律用 {@code default} 方法提供默认值，如 {@link Source#getCudaDeviceId()}）。
	 * 因此 PDF 配置需显式装配：{@code PPOcrV6Config.from(source).toBuilder()
	 * .pdfOcrConfig(pdfConfig).build()}。Spring Boot / Solon 两端自动配置已按此装配。
	 *
	 * @param source 配置源（spring-boot / solon 各自的 properties）
	 * @return 构造好的 PPOcrV6Config
	 */
	public static PPOcrV6Config from(Source source) {
		return builder()
			.detModelPath(source.getDetModelPath())
			.recModelPath(source.getRecModelPath())
			.recCharDictPath(source.getRecCharDictPath())
			.detLimitSideLen(source.getDetLimitSideLen())
			.detLimitType(source.getDetLimitType())
			.detMaxSideLimit(source.getDetMaxSideLimit())
			.detThresh(source.getDetThresh())
			.detBoxThresh(source.getDetBoxThresh())
			.detUnclipRatio(source.getDetUnclipRatio())
			.recImageShape(source.getRecImageShape())
			.recBatchSize(source.getRecBatchSize())
			.preferAccelerator(source.isPreferAccelerator())
			.cudaDeviceId(source.getCudaDeviceId())
			.useDocOrientationClassify(source.isUseDocOrientationClassify())
			.docOrientationModelPath(source.getDocOrientationModelPath())
			.docOrientationThresh(source.getDocOrientationThresh())
			.intraOpNumThreads(source.getIntraOpNumThreads())
			.interOpNumThreads(source.getInterOpNumThreads())
			.execMode(source.getExecMode())
			.enableCpuMemArena(source.isEnableCpuMemArena())
			.enableMemoryPattern(source.isEnableMemoryPattern())
			.build();
	}
}
