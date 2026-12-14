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

package net.dreamlu.mica.ai.ppocr.structured.parser.invoice;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.Map;

/**
 * 大写金额 → 小写金额字符串解析器。
 *
 * <p>用于 OCR 通道的小写金额兑底：价税合计 OCR 误识后（如 "59976.00" → "593.82"，
 * 在多列金额表格上丢位），优先取大写金额反推结果。
 *
 * <p>支持中文大写数字：零壹贰叁肆伍陆柒挪玖拾佰仟万亿圆元角分整。
 *
 * <p>输入示例：
 * <ul>
 *   <li>"伍万玖仟玖佰染拾陆圆整" → "59976.00"</li>
 *   <li>"贰拾壹圆染角玖分" → "21.79"</li>
 *   <li>"壹佰叁拾玖圆整" → "139.00"</li>
 *   <li>"陆仟壹佰叁拾贰圆伍角整" → "6132.50"</li>
 * </ul>
 *
 * <p>实现说明：
 * <ol>
 *   <li>将中文数字逐字映射为 {@code long}，按 万亿/亿/万/个 四段平铺结算；</li>
 *   <li>圆后转为角分（最大两位小数）；</li>
 *   <li>输出 "X.XX"（含 .00）格式，便于与文本层 "¥59976.00" 对齐。</li>
 * </ol>
 */
final class UpperMoneyConverter {

	private static final Map<Character, Integer> DIGITS = new HashMap<>();
	static {
		DIGITS.put('零', 0);
		DIGITS.put('壹', 1);
		DIGITS.put('贰', 2);
		DIGITS.put('叁', 3);
		DIGITS.put('肆', 4);
		DIGITS.put('伍', 5);
		DIGITS.put('陆', 6);
		DIGITS.put('柒', 7);
		DIGITS.put('捌', 8);
		DIGITS.put('玖', 9);
	}

	private UpperMoneyConverter() {
	}

	/**
	 * 把大写金额文本转换为 "X.XX" 小写金额字符串。
	 *
	 * @param upper 大写金额文本（如 "伍万玖仟玖佰染拾陆圆整"），可为 null
	 * @return 小写金额字符串（如 "59976.00"）；输入无效返回 null
	 */
	static String toLower(String upper) {
		if (upper == null) return null;
		String s = stripNoise(upper);
		if (s.isEmpty()) return null;

		// 切分圆/元前后
		int yuanIdx = indexOfYuan(s);
		int afterStart;
		long yuan;
		int jiaoFenCount;
		if (yuanIdx < 0) {
			// 无圆元，整段视为整数部分
			afterStart = s.length();
			yuan = parseInteger(s, 0, s.length());
			jiaoFenCount = 0;
		} else {
			yuan = parseInteger(s, 0, yuanIdx);
			afterStart = yuanIdx + 1;
			jiaoFenCount = parseJiaoFen(s, afterStart);
		}
		if (yuan < 0) {
			return null;
		}
		BigDecimal total = BigDecimal.valueOf(yuan)
			.add(BigDecimal.valueOf(jiaoFenCount).movePointLeft(2));
		return total.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
	}

	/**
	 * 清噪声：去掉 OCR 前缀的 ⊙ 等符号、末尾"整"、空白、繁体"圆"。
	 */
	private static String stripNoise(String s) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (DIGITS.containsKey(c)
				|| c == '拾' || c == '佰' || c == '仟'
				|| c == '万' || c == '億' || c == '亿'
				|| c == '圆' || c == '元'
				|| c == '角' || c == '分'
				|| c == '整'
				|| c == '萬') {
				sb.append(c);
			}
		}
		return sb.toString();
	}

	private static int indexOfYuan(String s) {
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c == '圆' || c == '元') return i;
		}
		return -1;
	}

	/**
	 * 解析整数部分（圆/元之前）。
	 *
	 * <p>按 "万亿(10^12) / 亿(10^8) / 万(10^4) / 个(1)" 四段平铺结算：
	 * 拾佰仟 在段内累积（0~9999）；"万" 若出现在某个 "亿" 之前，属于该亿的
	 * 前置系数（"三万亿"、"壹万贰仟亿"），段值升 10^4 后待 "亿" 结算，
	 * 否则按普通万段结算进合计；遇 "亿" 按 10^8 结算；零 仅补位。
	 * 结尾把剩余段和未配单位的数字按个位并入。
	 *
	 * <p>所有累加走 {@link Math#addExact} / {@link Math#multiplyExact}：
	 * 畸形输入（如连续多个"万"）会让金额超出 long 范围，而回绕后的值是凭空捏造的
	 * 巨额 ⇒ 一律判为解析失败返回 -1（上层据此得到 null，放弃用大写覆盖 OCR 小写值）。
	 *
	 * @return 整数金额；解析失败返回 -1
	 */
	private static long parseInteger(String s, int start, int end) {
		long total = 0;        // 已结算合计（绝对值）
		long section = 0;      // 当前段累积（0~9999）
		long curDigit = 0;     // 当前未配单位的数字

		try {
			for (int i = start; i < end; i++) {
				char c = s.charAt(i);
				Integer digit = DIGITS.get(c);
				if (digit != null) {
					curDigit = digit;
					continue;
				}
				if (c == '拾') {
					if (curDigit == 0) curDigit = 1;  // "拾"起头 = 10
					section = Math.addExact(section, curDigit * 10);
					curDigit = 0;
				} else if (c == '佰') {
					section = Math.addExact(section, curDigit * 100);
					curDigit = 0;
				} else if (c == '仟') {
					section = Math.addExact(section, curDigit * 1000);
					curDigit = 0;
				} else if (c == '万' || c == '萬') {
					section = Math.addExact(section, curDigit);
					curDigit = 0;
					if (hasYiAhead(s, i + 1, end)) {
						// 后面还有"亿"：此"万"是亿的前置系数放大器（"三万亿"=3×10^12、
						// "壹万贰仟亿"=12000亿），段值升 10^4 后继续累积，待"亿"一并结算
						section = Math.multiplyExact(section, 10_000);
					} else {
						total = Math.addExact(total, Math.multiplyExact(section, 10_000));
						section = 0;
					}
				} else if (c == '亿' || c == '億') {
					section = Math.addExact(section, curDigit);
					total = Math.addExact(total, Math.multiplyExact(section, 100_000_000));
					section = 0;
					curDigit = 0;
				} else {
					// 其它字符（理论上 stripNoise 已过滤）
					return -1;
				}
			}
			// 收尾：剩余段 + 残留数字按个位并入
			return Math.addExact(Math.addExact(total, section), curDigit);
		} catch (ArithmeticException e) {
			// 溢出：金额超出 long 表示范围 ⇒ 解析失败，不返回回绕的假值
			return -1;
		}
	}

	/**
	 * [from, end) 内是否还有 "亿/億"，用于判定 "万" 属于亿的前置系数。
	 */
	private static boolean hasYiAhead(String s, int from, int end) {
		for (int i = from; i < end; i++) {
			char c = s.charAt(i);
			if (c == '亿' || c == '億') {
				return true;
			}
		}
		return false;
	}

	/**
	 * 解析圆/元后的角分，转换为分（0~99）。
	 *
	 * <p>"伍角" = 50 分；"染角玖分" = 79 分；"整" 或空 = 0 分。
	 */
	private static int parseJiaoFen(String s, int start) {
		int fen = 0;
		int curDigit = 0;
		boolean sawJiao = false;
		boolean sawFen = false;
		for (int i = start; i < s.length(); i++) {
			char c = s.charAt(i);
			Integer digit = DIGITS.get(c);
			if (digit != null) {
				curDigit = digit;
				continue;
			}
			if (c == '角') {
				fen += curDigit * 10;
				curDigit = 0;
				sawJiao = true;
			} else if (c == '分') {
				fen += curDigit;
				curDigit = 0;
				sawFen = true;
			} else if (c == '整') {
				// 结尾，整元，无角分
				if (!sawJiao && !sawFen) {
					fen = 0;
				}
				break;
			}
		}
		// 容错：仅有数字残留（不可能，但防 OCR 漏掉"角"/"分"标签）→ 不补
		return fen;
	}
}
