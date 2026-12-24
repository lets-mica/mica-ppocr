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

package net.dreamlu.mica.ai.ppocr.solon;

import ai.onnxruntime.OrtSession.SessionOptions.ExecutionMode;
import lombok.Data;
import net.dreamlu.mica.ai.ppocr.config.PPOcrV6Config;
import net.dreamlu.mica.ai.ppocr.pdf.PdfOcrConfig;
import org.noear.solon.annotation.BindProps;
import org.noear.solon.annotation.Condition;
import org.noear.solon.annotation.Configuration;

/**
 * PP-OCR 配置属性。
 *
 * <p>对应 mica.ai.ppocr 配置前缀。
 *
 * <p>类级挂了与三个自动配置类相同的 {@code mica.ai.ppocr.enabled} 条件：
 * 关闭 Starter 时本配置对象也<b>不注册</b>（与 Spring 端及同类 javadoc 的承诺一致）。
 */
@Data
@Configuration
@BindProps(prefix = "mica.ai.ppocr")
@Condition(onExpression = "${mica.ai.ppocr.enabled:true} == true")
public class PPOCRProperties implements PPOcrV6Config.Source {

	/**
	 * 是否启用该 Starter。默认 true：启用时必填的 det/rec 模型路径及字典缺失将启动失败。
	 *
	 * <p>设为 false 时<b>两端行为一致</b>：{@code PPOCRAutoConfiguration} /
	 * {@code PdfAutoConfiguration} / {@code StructuredParserAutoConfiguration}
	 * 三个配置类整体不生效，容器里不会注册任何 PP-OCR 功能 Bean
	 * （引擎 / 11 个解析器 / 模板 / 配置对象），应用照常启动。
	 *
	 * <p>⚠️ OpenCV 原生库由 {@link net.dreamlu.mica.ai.ppocr.engine.PPOcrV6Engine} 构造期加载，
	 * 开关关闭时引擎 Bean 缺席 ⇒ <b>OpenCV 也不会加载</b>，业务方自行使用 {@code org.opencv.*}
	 * 需自行 {@code nu.pattern.OpenCV.loadLocally()}。
	 */
	private boolean enabled = true;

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
	 * 检测图像限制边长（默认 64）。
	 *
	 * <p>与 {@link #detLimitType} 配合使用：长边 / 短边超过此值时按比例缩放。
	 * 默认组合 {@code 64 + "min"} 面向证件 / 卡证类小图场景，
	 * 保证短边至少 64 像素；通用文档 / 自然场景可改为较大值 + "max"。
	 */
	private int detLimitSideLen = 64;

	/**
	 * 检测限制类型（默认 "min"）：min（短边限制） / max（长边限制）。
	 */
	private String detLimitType = "min";

	/**
	 * 检测最大边长限制（默认 1920）
	 */
	private int detMaxSideLimit = 1920;

	/**
	 * 检测阈值
	 */
	private float detThresh = 0.3f;

	/**
	 * 检测框阈值
	 */
	private float detBoxThresh = 0.6f;

	/**
	 * 检测 unclip 比例
	 */
	private float detUnclipRatio = 1.5f;

	/**
	 * 识别输入 shape [C, H, W]。
	 *
	 * <p>⚠️ 引擎当前只取 {@code H} 段（{@code recImageShape[1]}）；{@code W} 段不参与推理，
	 * 识别宽度的分桶上下限（320 ~ 3200）写死在 {@code PPOcrV6Engine} 构造处。
	 * 改 {@code W} 不影响运行行为。
	 */
	private int[] recImageShape = {3, 48, 320};

	/**
	 * 识别批处理大小
	 */
	private int recBatchSize = 6;

	/**
	 * 是否优先使用 GPU 加速（默认 false，强制 CPU 保证跨平台 bit-exact）
	 */
	private boolean preferAccelerator = false;

	/**
	 * CUDA 设备号（0-based，默认 0，即 ORT 默认设备；对应 yml {@code cuda-device-id}）。
	 *
	 * <p>仅在 {@code prefer-accelerator=true} 且实际选中 CUDA 时生效，多卡服务器可指定
	 * {@code cuda-device-id: 1} 等；负数按 0 处理。需换用 {@code onnxruntime_gpu} 包并具备匹配的 CUDA / cuDNN。
	 */
	private int cudaDeviceId = 0;

	/**
	 * 是否启用文档方向分类（PP-OCRv6 use_doc_orientation_classify，对应 PP-LCNet_x1_0_doc_ori）
	 */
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
	private float docOrientationThresh = 0.91f;

	/**
	 * ONNX 内部线程数
	 */
	private int intraOpNumThreads = 1;

	/**
	 * ONNX 交互线程数
	 */
	private int interOpNumThreads = 1;

	/**
	 * ONNX Runtime 执行模式（默认 "sequential"）：sequential / parallel（大小写不敏感）。
	 *
	 * <p>sequential：计算图节点按拓扑序逐个执行，内存占用低，PP-OCR 默认流水线足够；
	 * parallel：无依赖节点并行执行，吞吐更高，但需要 {@link #interOpNumThreads} &gt; 1 且内存占用更高。
	 * 非法值回退 sequential。
	 */
	private ExecutionMode execMode = ExecutionMode.SEQUENTIAL;

	/**
	 * 是否启用 ONNX Runtime CPU memory arena（默认 false，关闭）。
	 *
	 * <p>arena 为后续推理预留并复用内存，输入 shape 固定时减少 malloc 开销；
	 * 但 OCR 输入分辨率随图片变化，arena 高水位会随历史最大图持续抬升且不归还 OS，
	 * 内存受限环境（Docker）表现为内存持续增长直至 OOM（issue #14）。
	 * 关闭后临时内存用完即释放，吞吐损失约 10%。
	 */
	private boolean enableCpuMemArena = false;

	/**
	 * 是否启用 ONNX Runtime 内存模式优化（默认 false，关闭，与 {@link #enableCpuMemArena} 同步使用）。
	 *
	 * <p>首次推理时按计算图预分配中间激活张量并复用，shape 固定时收益明显；
	 * shape 变化时会按新图重新规划，与 CPU arena 一起在容器 / 内存受限环境下持续吃内存，
	 * 建议保持关闭。关闭后每次推理按需分配 / 释放临时张量，内存峰值可控。
	 */
	private boolean enableMemoryPattern = false;

	/**
	 * PDF 通道配置（PDF 能力随 {@code mica-ppocr-core} 内置的 PDFBox 通道提供，
	 * 原独立的 {@code mica-ppocr-pdf} 模块已并入 core）。
	 *
	 * <p>本子配置会被转换成 {@link PdfOcrConfig}，经 {@link PPOcrV6Config} 传给
	 * {@link net.dreamlu.mica.ai.ppocr.engine.PPOcrV6Engine}，
	 * <b>由引擎的 PDF 入口实际消费</b>（图片通道不受影响）。
	 *
	 * <p>对应 yml：
	 * <pre>
	 * mica:
	 *   ai:
	 *     ppocr:
	 *       pdf:
	 *         enabled: true
	 *         render-dpi: 200
	 *         min-text-chars: 20
	 *         min-readable-ratio: 0.90
	 *         force-ocr: false
	 *         password: ""
	 * </pre>
	 */
	private Pdf pdf = new Pdf();

	/**
	 * 把 PDF 子配置转换为 {@link PdfOcrConfig}。
	 *
	 * <p>{@code pdf.enabled=false} 时返回 {@link PdfOcrConfig#defaults()}（忽略本子配置）。
	 *
	 * @return PDF 双通道配置
	 */
	public PdfOcrConfig getPdfOcrConfig() {
		return pdf.isEnabled() ? PdfOcrConfig.from(pdf) : PdfOcrConfig.defaults();
	}

	/**
	 * PDF 通道子配置。
	 */
	@Data
	public static class Pdf implements PdfOcrConfig.Source {
		/**
		 * 是否应用本子配置（默认 true）。
		 *
		 * <p>false 时引擎忽略以下 pdf 参数，一律使用 {@link PdfOcrConfig#defaults()}
		 * （renderDpi=200 / minTextChars=20 / minReadableRatio=0.90 / forceOcr=false）。
		 */
		private boolean enabled = true;
		/**
		 * PDF 渲染通道 DPI（默认 200）。调高提升小字精度，代价是渲染耗时与内存。
		 */
		private int renderDpi = 200;
		/**
		 * 文本层判定的最少字符数（默认 20）。低于此值视为无文本层，走「渲染 + OCR」通道。
		 */
		private int minTextChars = 20;
		/**
		 * 文本层判定中可读字符的最低占比（0~1，默认 0.90）。低于此值视为无文本层，走「渲染 + OCR」通道。
		 */
		private double minReadableRatio = 0.90;
		/**
		 * 强制走 OCR 通道（跳过文本层判定与抽文）。用于已知是扫描件但 PDF 仍被标了文本层的场景。
		 */
		private boolean forceOcr = false;
		/**
		 * 加密 PDF 的打开密码（默认空，表示未加密或无需密码）。
		 * 明文密码建议通过环境变量 / 配置中心注入。
		 */
		private String password;
	}
}
