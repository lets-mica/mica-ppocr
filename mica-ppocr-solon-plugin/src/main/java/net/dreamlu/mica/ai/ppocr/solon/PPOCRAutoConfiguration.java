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

import net.dreamlu.mica.ai.ppocr.config.PPOcrV6Config;
import net.dreamlu.mica.ai.ppocr.engine.PPOcrV6Engine;
import net.dreamlu.mica.ai.ppocr.pdf.PdfOcrConfig;
import org.noear.solon.annotation.Bean;
import org.noear.solon.annotation.Condition;
import org.noear.solon.annotation.Configuration;
import org.noear.solon.annotation.Inject;

import java.util.List;

/**
 * PP-OCR 自动配置。
 *
 * <p>启用条件：mica.ai.ppocr.enabled=true（默认）。
 * 启用后必填项（det-model-path / rec-model-path / rec-char-dict-path）缺失将启动失败。
 *
 * <p>在装配 {@link PPOcrV6Config} 之前会按容器注入顺序应用所有 {@link PPOCRPropertiesCustomizer}，
 * 供业务方在 yml 之外做旁路覆盖（环境变量 / 配置中心 / 路径解析等）。
 * 注意：Solon 端<b>不保证自定义排序</b>（无 {@code @Order} 语义），需排序请用 Spring Boot 端。
 */
@Configuration
@Condition(onClass = PPOcrV6Engine.class, onExpression = "${mica.ai.ppocr.enabled:true} == true")
public class PPOCRAutoConfiguration {

	private static void requireNonBlank(String value, String name) {
		// 与 Spring 端 StringUtils.hasText 对齐：null / "" / 纯空白都判缺失。
		// 不能用 String.trim()：它只去 <= U+0020 的字符，全角空格 U+3000 等会漏判。
		if (value == null || isBlank(value)) {
			throw new IllegalArgumentException(
				"mica-ppocr 启用失败：[" + name + "] 必须配置（可在 app.yml 中设置 mica.ai.ppocr.enabled=false 关闭该 Starter）");
		}
	}

	/** 等价于 Spring {@code StringUtils.hasText} 的否定（Java 8，Character.isWhitespace 覆盖全角空格等）。 */
	private static boolean isBlank(String value) {
		for (int i = 0; i < value.length(); i++) {
			if (!Character.isWhitespace(value.charAt(i))) {
				return false;
			}
		}
		return true;
	}

	/**
	 * 组装 PPOcrV6Config。
	 *
	 * <p>字段拷贝逻辑下沉到 {@link PPOcrV6Config#from(PPOcrV6Config.Source)}，
	 * 本方法只负责必填校验与 customizer 注入。
	 *
	 * <p>PDF 通道配置：<b>直接采用容器里的 {@link PdfOcrConfig} Bean</b>
	 * （业务方自定义的 Bean 会直接改变引擎行为）。
	 *
	 * @param properties  yml 配置属性
	 * @param customizers PPOCRPropertiesCustomizer 集合
	 * @param pdfOcrConfig 容器中的 PdfOcrConfig（可缺省）
	 * @return PPOcrV6Config 实例
	 */
	@Bean
	public PPOcrV6Config ppocrV6Config(PPOCRProperties properties,
									   List<PPOCRPropertiesCustomizer> customizers,
									   @Inject(required = false) PdfOcrConfig pdfOcrConfig) {
		requireNonBlank(properties.getDetModelPath(), "mica.ai.ppocr.det-model-path");
		requireNonBlank(properties.getRecModelPath(), "mica.ai.ppocr.rec-model-path");
		requireNonBlank(properties.getRecCharDictPath(), "mica.ai.ppocr.rec-char-dict-path");
		// 容器里没有 PdfOcrConfig（如用户排除了 PdfAutoConfiguration）时回落 yml 派生值
		PdfOcrConfig effectivePdf = pdfOcrConfig != null ? pdfOcrConfig : properties.getPdfOcrConfig();
		PPOcrV6Config.PPOcrV6ConfigBuilder builder = PPOcrV6Config.from(properties).toBuilder()
			.pdfOcrConfig(effectivePdf);
		// 按容器注入顺序应用（Solon 端无 @Order 排序语义）
		customizers.forEach(customizer -> customizer.customize(builder));
		return builder.build();
	}

	/**
	 * 注册 PP-OCR 推理引擎。
	 *
	 * <p>引擎<b>构造期自动预热</b>（{@code PPOcrV6Engine} 构造器内部完成），
	 * 把 ONNX Runtime 的计算图优化、内存池初始化与 JIT 提前到启动期，
	 * 消除「滚动更新后首个慢请求打爆新实例」的事故 —— 调用方无需任何额外动作。
	 *
	 * <p>预热失败只记 WARN，<b>不影响引擎可用性</b>。
	 *
	 * @param ppOcrV6Config PP-OCR 配置
	 * @return PPOcrV6Engine 实例
	 */
	@Bean
	@Condition(onMissingBean = PPOcrV6Engine.class)
	public PPOcrV6Engine ppocrV6Engine(PPOcrV6Config ppOcrV6Config) {
		return new PPOcrV6Engine(ppOcrV6Config);
	}
}
