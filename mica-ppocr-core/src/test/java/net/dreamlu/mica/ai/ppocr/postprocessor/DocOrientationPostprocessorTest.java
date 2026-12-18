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

package net.dreamlu.mica.ai.ppocr.postprocessor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * DocOrientationPostprocessor 单元测试。
 *
 * <p>重点覆盖：doc_ori 模型输出已自带 Softmax，后处理不得再做第二次归一化
 * （旧实现二次 softmax 把 top-1 概率压到 e/(3+e) ≈ 0.475 以内，
 *  置信度阈值形同虚设，方向恒被降级成 0°）。
 */
class DocOrientationPostprocessorTest {

	/**
	 * issue #IL48CU 报告人贴出的原始概率（模型输出自带 Softmax，和为 1.000）。
	 *
	 * <p>旧实现二次 softmax 后 top-1 只有 0.327（&lt; 阈值 0.4）→ 方向被降级成 0°。
	 */
	private static final float[] ISSUE_SAMPLE = {0.069f, 0.340f, 0.050f, 0.541f};

	/**
	 * 直立样本（doc_ori 判为 0°）。
	 */
	private static final float[] UPRIGHT_SAMPLE = {0.853294f, 0.046495f, 0.049506f, 0.050705f};

	@Test
	void call_takesArgmaxOfProbabilitiesWithoutSecondSoftmax() {
		DocOrientationPostprocessor.Result result = new DocOrientationPostprocessor().call(ISSUE_SAMPLE);

		assertEquals(3, result.label());
		assertEquals(270, result.degrees());
		// 分数就是模型给出的概率本身，不做二次归一化（旧实现此处为 0.327）
		assertEquals(0.541f, result.score(), 1e-6f);
	}

	@Test
	void call_keepsUprightWhenModelSaysUpright() {
		DocOrientationPostprocessor.Result result = new DocOrientationPostprocessor().call(UPRIGHT_SAMPLE);

		assertEquals(0, result.label());
		assertEquals(0, result.degrees());
		assertEquals(0.853294f, result.score(), 1e-6f);
	}

	@Test
	void call_rotatesWhenModelIsConfidentlyNonUpright() {
		// 非正立概率 0.95 ≥ 阈值 0.91 → 采纳旋转角度
		DocOrientationPostprocessor.Result result = new DocOrientationPostprocessor().call(new float[] {0.05f, 0.60f, 0.20f, 0.15f});

		assertEquals(1, result.label());
		assertEquals(90, result.degrees());
	}

	@Test
	void call_degradesToZeroWhenRotateProbBelowThreshold() {
		// argmax 是 90°，但非正立概率只有 0.80 < 阈值 0.91 → 按 0° 处理
		DocOrientationPostprocessor.Result result = new DocOrientationPostprocessor().call(new float[] {0.20f, 0.30f, 0.30f, 0.20f});

		assertEquals(0, result.label());
		assertEquals(0, result.degrees());
	}

	@Test
	void call_higherThresholdMeansFewerRotations() {
		float[] probs = {0.05f, 0.60f, 0.20f, 0.15f};

		assertEquals(90, new DocOrientationPostprocessor(0.91f).call(probs).degrees());
		assertEquals(0, new DocOrientationPostprocessor(0.99f).call(probs).degrees());
	}

	@Test
	void call_exposesAllFourProbabilities() {
		DocOrientationPostprocessor.Result result = new DocOrientationPostprocessor().call(ISSUE_SAMPLE);

		assertEquals(4, result.probs().length);
		assertArrayEquals(ISSUE_SAMPLE, result.probs(), 1e-6f);
	}

	@Test
	void call_rejectsInputThatIsNotProbability() {
		// logits 传入会被拒绝，避免静默算出错误方向
		DocOrientationPostprocessor post = new DocOrientationPostprocessor();

		assertThrows(IllegalArgumentException.class, () -> post.call(new float[] {2.1f, 0.5f, 0.3f, 0.1f}));
	}

	@Test
	void call_rejectsIllegalInputLength() {
		DocOrientationPostprocessor post = new DocOrientationPostprocessor();

		assertThrows(IllegalArgumentException.class, () -> post.call(new float[] {0.25f, 0.25f, 0.25f}));
		assertThrows(IllegalArgumentException.class, () -> post.call(null));
	}

	@Test
	void constructor_rejectsThresholdOutOfRange() {
		assertThrows(IllegalArgumentException.class, () -> new DocOrientationPostprocessor(-0.1f));
		assertThrows(IllegalArgumentException.class, () -> new DocOrientationPostprocessor(1.1f));
	}
}
