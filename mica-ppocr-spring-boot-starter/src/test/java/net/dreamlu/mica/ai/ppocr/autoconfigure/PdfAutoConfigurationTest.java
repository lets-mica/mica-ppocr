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

package net.dreamlu.mica.ai.ppocr.autoconfigure;

import net.dreamlu.mica.ai.ppocr.pdf.PdfOcrConfig;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link PdfAutoConfiguration} 单元测试。
 */
class PdfAutoConfigurationTest {

	@Test
	void pdfDisabledByProperty() {
		// mica.ai.ppocr.pdf.enabled=false 时：Bean 仍存在，但取 PdfOcrConfig.defaults()（忽略 yml 的 pdf 参数）
		new ApplicationContextRunner()
			.withConfiguration(AutoConfigurations.of(PdfAutoConfiguration.class))
			.withPropertyValues("mica.ai.ppocr.pdf.enabled=false")
			.run(context -> {
				assertThat(context).hasNotFailed();
				assertThat(context).hasSingleBean(PdfOcrConfig.class);
				PdfOcrConfig cfg = context.getBean(PdfOcrConfig.class);
				assertThat(cfg.getRenderDpi()).isEqualTo(PdfOcrConfig.defaults().getRenderDpi());
				assertThat(cfg.getMinTextChars()).isEqualTo(PdfOcrConfig.defaults().getMinTextChars());
				assertThat(cfg.getMinReadableRatio()).isEqualTo(PdfOcrConfig.defaults().getMinReadableRatio());
				assertThat(cfg.isForceOcr()).isEqualTo(PdfOcrConfig.defaults().isForceOcr());
			});
	}

	@Test
	void pdfDisabledIgnoresYmlPdfValues() {
		// enabled=false 时，yml 里写了 pdf 参数也应被忽略
		new ApplicationContextRunner()
			.withConfiguration(AutoConfigurations.of(PdfAutoConfiguration.class))
			.withPropertyValues(
				"mica.ai.ppocr.pdf.enabled=false",
				"mica.ai.ppocr.pdf.render-dpi=300",
				"mica.ai.ppocr.pdf.min-text-chars=50"
			)
			.run(context -> {
				assertThat(context).hasNotFailed();
				PdfOcrConfig cfg = context.getBean(PdfOcrConfig.class);
				assertThat(cfg.getRenderDpi()).isEqualTo(200);
				assertThat(cfg.getMinTextChars()).isEqualTo(20);
			});
	}

	@Test
	void userDefinedPdfOcrConfigBeanWins() {
		// 业务方自定义 PdfOcrConfig Bean 时，自动配置退让，容器里就是自定义值
		new ApplicationContextRunner()
			.withConfiguration(AutoConfigurations.of(PdfAutoConfiguration.class))
			.withBean(PdfOcrConfig.class, () -> PdfOcrConfig.builder()
				.renderDpi(999)
				.minTextChars(77)
				.build())
			.run(context -> {
				assertThat(context).hasNotFailed();
				PdfOcrConfig cfg = context.getBean(PdfOcrConfig.class);
				assertThat(cfg.getRenderDpi()).isEqualTo(999);
				assertThat(cfg.getMinTextChars()).isEqualTo(77);
			});
	}

	@Test
	void pdfConfigBindingIsolated() {
		// 隔离 PDF 配置绑定：只注册 PdfAutoConfiguration（不依赖 engine 创建）
		new ApplicationContextRunner()
			.withConfiguration(AutoConfigurations.of(PdfAutoConfiguration.class))
			.run(context -> {
				assertThat(context).hasBean("pdfOcrConfig");
				PdfOcrConfig cfg = context.getBean(PdfOcrConfig.class);
				// 默认值与 PdfOcrConfig.defaults() 保持一致（引擎默认行为不变）
				assertThat(cfg.getRenderDpi()).isEqualTo(200);
				assertThat(cfg.getMinTextChars()).isEqualTo(20);
				assertThat(cfg.getMinReadableRatio()).isEqualTo(0.90);
				assertThat(cfg.isForceOcr()).isFalse();
			});
	}

	@Test
	void pdfConfigBindsCustomValues() {
		new ApplicationContextRunner()
			.withConfiguration(AutoConfigurations.of(PdfAutoConfiguration.class))
			.withPropertyValues(
				"mica.ai.ppocr.pdf.render-dpi=300",
				"mica.ai.ppocr.pdf.min-text-chars=50",
				"mica.ai.ppocr.pdf.min-readable-ratio=0.8",
				"mica.ai.ppocr.pdf.force-ocr=true",
				"mica.ai.ppocr.pdf.password=secret"
			)
			.run(context -> {
				assertThat(context).hasBean("pdfOcrConfig");
				PdfOcrConfig cfg = context.getBean(PdfOcrConfig.class);
				assertThat(cfg.getRenderDpi()).isEqualTo(300);
				assertThat(cfg.getMinTextChars()).isEqualTo(50);
				assertThat(cfg.getMinReadableRatio()).isEqualTo(0.8);
				assertThat(cfg.isForceOcr()).isTrue();
				assertThat(cfg.getPassword()).isEqualTo("secret");
			});
	}
}
