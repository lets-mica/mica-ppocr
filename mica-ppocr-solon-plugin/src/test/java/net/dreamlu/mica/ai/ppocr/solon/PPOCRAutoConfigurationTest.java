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
import net.dreamlu.mica.ai.ppocr.utils.CollUtil;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.noear.solon.SimpleSolonApp;
import org.noear.solon.Utils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

/**
 * {@link PPOCRAutoConfiguration} 自动装配单元测试。
 *
 *
 * <p>注意：{@link net.dreamlu.mica.ai.ppocr.engine.PPOcrV6Engine} 的创建
 * 需要真实 ONNX 模型文件，此处测试仅验证配置层；引擎创建失败属于预期行为。
 */
class PPOCRAutoConfigurationTest {
	@Test
	void shouldNotCreateBeansWhenDisabled() throws Throwable {
		SimpleSolonApp app = new SimpleSolonApp(PPOCRAutoConfigurationTest.class);
		app.cfg().put("mica.ai.ppocr.enabled", "false");
		app.start(null);

		assert null == app.context().getBean(PPOcrV6Config.class);
		// 关闭 Starter 时配置对象也不应注册（与 Spring 端对齐）
		assert null == app.context().getBean(PPOCRProperties.class);
	}

	@Test
	void shouldCreateConfigBeanWithAllProperties() throws Throwable {
		SimpleSolonApp app = new SimpleSolonApp(PPOCRAutoConfigurationTest.class);
		app.cfg().put("mica.ai.ppocr.enabled", "true");
		app.cfg().put("mica.ai.ppocr.det-model-path", "/models/det.onnx");
		app.cfg().put("mica.ai.ppocr.rec-model-path", "/models/rec.onnx");
		app.cfg().put("mica.ai.ppocr.rec-char-dict-path", "/models/dict.txt");
		app.cfg().put("mica.ai.ppocr.det-limit-side-len", "128");
		app.cfg().put("mica.ai.ppocr.det-thresh", "0.5");
		app.cfg().put("mica.ai.ppocr.prefer-accelerator", "true");

		AtomicReference<Throwable> reference = new AtomicReference<>();
		try {
			app.start(null);
		} catch (Throwable e) {
			e = Utils.throwableUnwrap(e.getCause());
			while (e.getCause() != null){
				e = e.getCause();
			}
			reference.set(e);
		}

		assert reference.get() instanceof IllegalArgumentException;
		assert reference.get().getMessage().contains("file not found");
	}

	@Test
	void shouldFailOnEngineCreationWhenModelFileMissing() throws Throwable {
		SimpleSolonApp app = new SimpleSolonApp(PPOCRAutoConfigurationTest.class);
		app.cfg().put("mica.ai.ppocr.det-model-path", "/models/det.onnx");
		app.cfg().put("mica.ai.ppocr.rec-model-path", "/models/rec.onnx");
		app.cfg().put("mica.ai.ppocr.rec-char-dict-path", "/models/dict.txt");

		AtomicReference<Throwable> reference = new AtomicReference<>();
		try {
			app.start(null);
		} catch (Throwable e) {
			e = Utils.throwableUnwrap(e.getCause());
			while (e.getCause() != null){
				e = e.getCause();
			}
			reference.set(e);
		}

		assert reference.get() instanceof IllegalArgumentException;
		assert reference.get().getMessage().contains("file not found");
	}

	/**
	 * 必填模型路径为纯空白时，应与 Spring 端一致在配置校验阶段判为缺失（而不是放行到引擎报 file not found）。
	 */
	@Test
	void shouldRejectBlankRequiredPathAsMissing() throws Throwable {
		SimpleSolonApp app = new SimpleSolonApp(PPOCRAutoConfigurationTest.class);
		// 全角空格 U+3000：String.trim() 无法去除（只去 <= U+0020），必须靠 Character.isWhitespace 才能判缺失
		app.cfg().put("mica.ai.ppocr.det-model-path", "　　");
		app.cfg().put("mica.ai.ppocr.rec-model-path", "/models/rec.onnx");
		app.cfg().put("mica.ai.ppocr.rec-char-dict-path", "/models/dict.txt");

		AtomicReference<Throwable> reference = new AtomicReference<>();
		try {
			app.start(null);
		} catch (Throwable e) {
			Throwable root = Utils.throwableUnwrap(e.getCause());
			while (root.getCause() != null) {
				root = root.getCause();
			}
			reference.set(root);
		}

		assert reference.get() instanceof IllegalArgumentException;
		assert reference.get().getMessage().contains("必须配置");
		assert reference.get().getMessage().contains("mica.ai.ppocr.det-model-path");
	}

	/**
	 * 验证 Solon 配置写 {@code classpath:} 前缀时，{@link PPOcrV6Config} 能正确透传该字符串到 engine。
	 *
	 * <p>本测试先用 yml 设置占位文件路径（绕开 {@code requireNonBlank} 校验），
	 * 再用 {@link PPOCRPropertiesCustomizer} 替换为 {@code classpath:} 路径，
	 * 断言 engine 在 classpath 资源不存在时报告 "classpath resource not found"，
	 * 而非文件系统的 "file not found"，证明 classpath: 前缀被透传给了 engine。
	 */
	@Test
	void shouldAcceptClasspathPrefixAndPropagateToConfig() throws Throwable {
		SimpleSolonApp app = new SimpleSolonApp(PPOCRAutoConfigurationTest.class);
		app.cfg().put("mica.ai.ppocr.det-model-path", "/placeholder/det.onnx");
		app.cfg().put("mica.ai.ppocr.rec-model-path", "/placeholder/rec.onnx");
		app.cfg().put("mica.ai.ppocr.rec-char-dict-path", "/placeholder/dict.txt");
		app.context().wrapAndPut(PPOCRPropertiesCustomizer.class, (PPOCRPropertiesCustomizer) builder -> builder
			.detModelPath("classpath:models/det.onnx")
			.recModelPath("classpath:models/rec.onnx")
			.recCharDictPath("classpath:models/dict.txt"));

		AtomicReference<Throwable> reference = new AtomicReference<>();
		try {
			app.start(null);
		} catch (Throwable e) {
			Throwable root = Utils.throwableUnwrap(e.getCause());
			while (root.getCause() != null) {
				root = root.getCause();
			}
			reference.set(root);
		}

		assert reference.get() instanceof IllegalArgumentException;
		assert reference.get().getMessage().contains("classpath resource not found");
	}

	/**
	 * yml 中的 {@code mica.ai.ppocr.cuda-device-id} 应绑定到 {@link PPOCRProperties}
	 * 并经 {@link PPOcrV6Config#from(PPOcrV6Config.Source)} 传到引擎配置。
	 */
	@Test
	void shouldBindCudaDeviceIdFromYaml() throws Throwable {
		Path modelDir = tinyModelDir();
		Assumptions.assumeTrue(modelDir != null, "tiny 模型缺失，跳过集成测试");

		SimpleSolonApp app = new SimpleSolonApp(PPOCRAutoConfigurationTest.class);
		app.cfg().put("mica.ai.ppocr.det-model-path", modelDir.resolve("det.onnx").toString());
		app.cfg().put("mica.ai.ppocr.rec-model-path", modelDir.resolve("rec.onnx").toString());
		app.cfg().put("mica.ai.ppocr.rec-char-dict-path", modelDir.resolve("dict.txt").toString());
		app.cfg().put("mica.ai.ppocr.prefer-accelerator", "true");
		app.cfg().put("mica.ai.ppocr.cuda-device-id", "2");
		app.start(null);

		PPOCRProperties properties = app.context().getBean(PPOCRProperties.class);
		assert properties.getCudaDeviceId() == 2;
		PPOcrV6Config config = app.context().getBean(PPOcrV6Config.class);
		assert config.isPreferAccelerator();
		assert config.getCudaDeviceId() == 2;
		app.context().getBean(PPOcrV6Engine.class).close();
	}

	private static Path tinyModelDir() {
		Path root = findRepositoryRoot();
		if (root == null) {
			return null;
		}
		Path modelDir = root.resolve("models/ppocr-v6/tiny");
		boolean ok = Files.isRegularFile(modelDir.resolve("det.onnx"))
			&& Files.isRegularFile(modelDir.resolve("rec.onnx"))
			&& Files.isRegularFile(modelDir.resolve("dict.txt"));
		return ok ? modelDir : null;
	}

	private static Path findRepositoryRoot() {
		String multiModuleDir = System.getProperty("maven.multiModuleProjectDirectory");
		if (multiModuleDir != null && Files.isDirectory(CollUtil.pathOf(multiModuleDir).resolve("models"))) {
			return CollUtil.pathOf(multiModuleDir);
		}
		Path current = CollUtil.pathOf("").toAbsolutePath();
		while (current != null && !Files.isDirectory(current.resolve("models"))) {
			current = current.getParent();
		}
		return current;
	}
}
