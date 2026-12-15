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

package net.dreamlu.mica.ai.ppocr.pdf;

import lombok.Builder;
import lombok.Getter;

/**
 * PDF 双通道 OCR 配置。
 *
 * <p>控制文本层通道的可用性判定与渲染通道的输出精度：
 * <ul>
 *   <li>{@link #minTextChars} / {@link #minReadableRatio}：文本层可用性双阈值。
 *       页面抽取的非空白字符数达到 {@code minTextChars} 且可读字符占比达到
 *       {@code minReadableRatio} 时，判定文本层可用，走"坐标抽取"通道；
 *       否则降级"渲染 + OCR"通道（CID 字体缺 ToUnicode、Type3 字形、整页图片
 *       等"伪文字型 PDF"都会落在不可用分支）。</li>
 *   <li>{@link #renderDpi}：渲染通道的输出 DPI。扫描件内嵌位图有原始分辨率，
 *       超过原图信息量的重采样只会放大噪声，发票/证件类 200~300 为宜。</li>
 *   <li>{@link #forceOcr}：跳过文本层探测，所有页面强制走"渲染 + OCR"。
 *       用于竖排、页面旋转等文本层坐标不可信的版式兜底。</li>
 * </ul>
 */
@Getter
@Builder
public class PdfOcrConfig {

	/**
	 * 渲染 DPI 允许的最小值：低于 72 意味着渲染位图比 PDF point 还小，无意义；
	 * 且 PDFBox 会把非正数 DPI 夹成 1×1 像素（整页 0 框、静默空结果）。
	 */
	public static final int MIN_RENDER_DPI = 72;
	/**
	 * 渲染 DPI 允许的最大值：A4 @600 DPI 单页位图约 350 MB，再高极易触发堆 OOM。
	 */
	public static final int MAX_RENDER_DPI = 600;

	/**
	 * 渲染通道输出 DPI（默认 200，发票/证件类建议 200~300，合法范围
	 * [{@link #MIN_RENDER_DPI}, {@link #MAX_RENDER_DPI}]）。
	 *
	 * <p><b>同时是 PDF 双通道的坐标单位基准</b>：两条通道产出的框都统一为
	 * 「按此 DPI 渲染的位图」的像素坐标 —— 文本层的 point 坐标会按
	 * {@code renderDpi / 72} 缩放（并补上页面 {@code /Rotate} 旋转），
	 * 因此同一份 PDF 里即使电子页走文本层、扫描页走 OCR，框也能对照同一张渲染图定位。
	 */
	@Builder.Default
	private final int renderDpi = 200;
	/**
	 * 文本层可用最小非空白字符数（默认 20，合法值 &gt;= 1，低于视为无文本层）。
	 */
	@Builder.Default
	private final int minTextChars = 20;
	/**
	 * 文本层可读字符占比下限（默认 0.90，合法范围 (0, 1]）。
	 * 缺 ToUnicode 映射的 CID 字体会抽取出一批私有区/未赋值字符，拉低占比。
	 */
	@Builder.Default
	private final double minReadableRatio = 0.90;
	/**
	 * 是否强制所有页面走"渲染 + OCR"通道（默认 false）。
	 * 用于文本层坐标不可信的版式（竖排、页面 /Rotate 旋转等）兜底。
	 */
	@Builder.Default
	private final boolean forceOcr = false;
	/**
	 * 加密 PDF 的打开密码（默认 {@code null}，表示未加密或无需密码）。
	 *
	 * <p>仅对「需要打开密码」的加密 PDF 生效；密码错误或未提供时 PDF 加载失败，
	 * 异常信息会带上「PDF 解析失败（文档可能已加密，或文件已损坏）」上下文。
	 */
	@Builder.Default
	private final String password = null;

	private static final PdfOcrConfig DEFAULTS = builder().build();

	/**
	 * 默认配置（不可变共享实例）。
	 *
	 * @return 默认配置
	 */
	public static PdfOcrConfig defaults() {
		return DEFAULTS;
	}

	/**
	 * 通用配置源：把任意具有同名 getter 的属性对象转换为 {@link PdfOcrConfig}。
	 *
	 * <p>与 {@link net.dreamlu.mica.ai.ppocr.config.PPOcrV6Config.Source} 同构：
	 * core 不依赖 spring-boot / solon，接口契约以"用得到的 getter 名"为白名单，
	 * 由两端实现自行暴露。
	 *
	 * @author L.cm
	 */
	public interface Source {
		/**
		 * 渲染通道输出 DPI。
		 *
		 * @return 渲染 DPI（默认 200，发票 / 证件类建议 200~300）
		 */
		int getRenderDpi();

		/**
		 * 文本层可用最小非空白字符数。
		 *
		 * @return 最小字符数（默认 20，低于视为无文本层）
		 */
		int getMinTextChars();

		/**
		 * 文本层可读字符占比下限。
		 *
		 * @return 可读占比（默认 0.90）
		 */
		double getMinReadableRatio();

		/**
		 * 是否强制所有页面走"渲染 + OCR"通道。
		 *
		 * @return true 表示强制 OCR（默认 false）
		 */
		boolean isForceOcr();

		/**
		 * 加密 PDF 的打开密码。
		 *
		 * <p>默认实现返回 {@code null}（未加密 / 无需密码），旧实现类无需改动即可编译。
		 *
		 * @return 打开密码；未配置时返回 {@code null}
		 */
		default String getPassword() {
			return null;
		}
	}

	/**
	 * 校验配置取值是否在合法范围。
	 *
	 * <p>非法阈值若不拦截会静默改变通道分流结果：{@code renderDpi <= 0} 被 PDFBox
	 * 夹成 1×1 像素（整页 0 框、空结果），过大则 OOM；
	 * {@code minTextChars=0} 与 {@code minReadableRatio=0} 叠加时无文本层的扫描页
	 * 也会被判为"文本层可用"，跳过 OCR 直接产出空页。
	 *
	 * @return 校验通过的自身
	 * @throws IllegalArgumentException 任一字段越界
	 */
	public PdfOcrConfig validate() {
		if (renderDpi < MIN_RENDER_DPI || renderDpi > MAX_RENDER_DPI) {
			throw new IllegalArgumentException("mica.ai.ppocr.pdf.render-dpi 必须在 "
				+ MIN_RENDER_DPI + "~" + MAX_RENDER_DPI + " 之间，当前为 " + renderDpi);
		}
		if (minTextChars < 1) {
			throw new IllegalArgumentException("mica.ai.ppocr.pdf.min-text-chars 必须 >= 1，当前为 " + minTextChars
				+ "（如需强制走 OCR 通道请设置 mica.ai.ppocr.pdf.force-ocr=true）");
		}
		if (!(minReadableRatio > 0.0 && minReadableRatio <= 1.0)) {
			throw new IllegalArgumentException("mica.ai.ppocr.pdf.min-readable-ratio 必须在 (0, 1] 之间，当前为 " + minReadableRatio
				+ "（如需强制走 OCR 通道请设置 mica.ai.ppocr.pdf.force-ocr=true）");
		}
		return this;
	}

	/**
	 * 把 {@link Source} 配置源转换为 {@link PdfOcrConfig}。
	 *
	 * <p>构造后立即校验取值范围（越界抛 {@link IllegalArgumentException}），
	 * 使 yml 写错的配置在容器启动期就暴露，而不是退化成静默空结果或 OOM。
	 *
	 * @param source 配置源（spring-boot / solon 各自的 pdf 子配置）
	 * @return 构造好的 PdfOcrConfig；{@code source} 为 null 时返回 {@link #defaults()}
	 * @throws IllegalArgumentException 配置值越界
	 */
	public static PdfOcrConfig from(Source source) {
		if (source == null) {
			return defaults();
		}
		return builder()
			.renderDpi(source.getRenderDpi())
			.minTextChars(source.getMinTextChars())
			.minReadableRatio(source.getMinReadableRatio())
			.forceOcr(source.isForceOcr())
			.password(source.getPassword())
			.build()
			.validate();
	}
}
