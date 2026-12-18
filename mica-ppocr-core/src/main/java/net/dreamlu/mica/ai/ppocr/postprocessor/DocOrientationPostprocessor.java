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

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.ToString;
import lombok.experimental.Accessors;

/**
 * 文档方向分类模型后处理：从 4 类概率中取出最大概率对应的方向标签。
 *
 * <p><b>入参是概率而不是 logits</b>：doc_ori 模型的计算图末尾自带 Softmax
 * （onnx 图最后一个节点即 Softmax，输出 {@code fetch_name_0}），后处理不再做第二次归一化。
 * 二次 softmax 会把分数整体压低 —— 4 类下 top-1 概率的数学上限只有 e/(3+e) ≈ 0.475，
 * 任何 &gt; 0.475 的置信度阈值都会形同虚设，方向因此恒被降级成 0°。
 *
 * <p>对应官方 PP-LCNet_x1_0_doc_ori 输出层：
 * <ul>
 *   <li>label 0 → 0°（无需旋转）</li>
 *   <li>label 1 → 90°（顺时针）</li>
 *   <li>label 2 → 180°</li>
 *   <li>label 3 → 270°（顺时针）</li>
 * </ul>
 *
 * <p>label 映射来自 PaddleX 官方标签文件：
 * {@code ppcls/utils/PULC_label_list/text_image_orientation_label_list.txt}
 */
@ToString
public final class DocOrientationPostprocessor {

	/**
	 * label 0 = 0°。
	 */
	public static final int ROT_0 = 0;
	/**
	 * label 1 = 90° 顺时针。
	 */
	public static final int ROT_90 = 1;
	/**
	 * label 2 = 180°。
	 */
	public static final int ROT_180 = 2;
	/**
	 * label 3 = 270° 顺时针。
	 */
	public static final int ROT_270 = 3;

	/**
	 * 方向标签到角度的映射（顺时针），与 PaddleX 官方 TAG_LIST 一致。
	 */
	public static final int[] DEGREES = {0, 90, 180, 270};

	/**
	 * 默认阈值（0.91）：模型判定「需要旋转」的把握下限。
	 */
	public static final float DEFAULT_ROTATE_PROB_THRESHOLD = 0.91f;

	/**
	 * 方向判定阈值：模型把多少概率质量放在「非正立」三类（90°/180°/270°）上的下限。
	 *
	 * <p>等价于「模型判定为正立（0°）的概率 ≤ 1 - 阈值」才采纳旋转角度；
	 * 阈值调高更保守（更少旋转），调低更激进。
	 */
	private final float rotateProbThreshold;

	/**
	 * 创建后处理器。
	 *
	 * @param rotateProbThreshold 方向判定阈值，模型判定「需要旋转」的把握下限，
	 *                            范围 [0, 1]。低于该值按 0°（不旋转）处理。
	 *                            默认 {@value #DEFAULT_ROTATE_PROB_THRESHOLD}。
	 */
	public DocOrientationPostprocessor(float rotateProbThreshold) {
		if (rotateProbThreshold < 0.0f || rotateProbThreshold > 1.0f) {
			throw new IllegalArgumentException("rotateProbThreshold must be in [0, 1], got " + rotateProbThreshold);
		}
		this.rotateProbThreshold = rotateProbThreshold;
	}

	/**
	 * 使用默认阈值（0.91）创建后处理器。
	 */
	public DocOrientationPostprocessor() {
		this(DEFAULT_ROTATE_PROB_THRESHOLD);
	}

	/**
	 * 对 4 类概率取 argmax，并按阈值决定是否采纳旋转角度。
	 *
	 * @param probs 长度为 4 的分类概率（模型输出自带 Softmax，和约等于 1）
	 * @return 分类结果（label + 置信度 + 对应角度）
	 */
	public Result call(float[] probs) {
		if (probs == null || probs.length != 4) {
			throw new IllegalArgumentException("probs must be length 4, got " + (probs == null ? "null" : probs.length));
		}
		// 入参必须是模型输出的概率（onnx 图末尾自带 Softmax），不是 logits
		float sum = probs[0] + probs[1] + probs[2] + probs[3];
		if (sum < 0.9f || sum > 1.1f) {
			throw new IllegalArgumentException(
					"probs must be probabilities summing to ~1 (doc_ori model ends with Softmax), got sum=" + sum);
		}

		// argmax（概率已由模型归一化，此处不再二次 softmax）
		int bestLabel = 0;
		float bestProb = probs[0];
		for (int i = 1; i < 4; i++) {
			if (probs[i] > bestProb) {
				bestProb = probs[i];
				bestLabel = i;
			}
		}

		// 旋转闸门：模型判定「需要旋转」的把握 = 非正立三类概率之和 = 1 - p(正立)；
		// 把握不足时按 0° 处理（不旋转）
		float rotateProb = 1.0f - probs[ROT_0];
		if (rotateProb < rotateProbThreshold) {
			bestLabel = ROT_0;
		}

		return new Result(bestLabel, DEGREES[bestLabel], bestProb, probs);
	}

	/**
	 * 文档方向分类结果。
	 */
	@Getter
	@ToString
	@RequiredArgsConstructor
	@EqualsAndHashCode
	@Accessors(fluent = true)
	public static class Result {
		/**
		 * 类别索引 (0=0° / 1=90° / 2=180° / 3=270°)
		 *
		 * <p>为 0 时有两种可能：模型判定即为正立，或模型的旋转判定未达阈值被否决。
		 */
		private final int label;
		/**
		 * 顺时针角度
		 */
		private final int degrees;
		/**
		 * 置信度（模型对最高概率类别的概率，模型输出自带 Softmax）
		 */
		private final float score;
		/**
		 * 4 类完整概率（模型输出自带 Softmax）
		 */
		private final float[] probs;
	}
}
