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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * {@link UpperMoneyConverter} 单元测试。
 */
class UpperMoneyConverterTest {

	@Test
	void plainInteger() {
		assertEquals("59976.00",
			UpperMoneyConverter.toLower("伍万玖仟玖佰柒拾陆圆整"));
	}

	@Test
	void withJiaoFen() {
		assertEquals("21.79", UpperMoneyConverter.toLower("贰拾壹圆柒角玖分"));
	}

	@Test
	void smallAmount() {
		assertEquals("139.00", UpperMoneyConverter.toLower("壹佰叁拾玖圆整"));
	}

	@Test
	void jiaoOnly() {
		assertEquals("6132.50", UpperMoneyConverter.toLower("陆仟壹佰叁拾贰圆伍角整"));
	}

	@Test
	void zero() {
		assertEquals("0.00", UpperMoneyConverter.toLower("零圆整"));
	}

	@Test
	void qiPrefix() {
		// "染" 在发票 OCR 中常出现；保证不被误识成其它字
		assertEquals("2.00", UpperMoneyConverter.toLower("贰圆整"));
	}

	@Test
	void noYuan() {
		// 兜底：整段为整数（已极少出现）
		assertEquals("100.00", UpperMoneyConverter.toLower("壹佰"));
	}

	@Test
	void withPrefixNoise() {
		// OCR 可能输出 "⊙伍万玖仟玖佰染拾陆圆整"
		assertEquals("59976.00",
			UpperMoneyConverter.toLower("⊙伍万玖仟玖佰柒拾陆圆整"));
	}

	@Test
	void nullOrEmptyReturnsNull() {
		assertNull(UpperMoneyConverter.toLower(null));
		assertNull(UpperMoneyConverter.toLower(""));
		assertNull(UpperMoneyConverter.toLower("⊙"));
	}

	@Test
	void wanOnlyZero() {
		// 0万 + 5
		assertEquals("5.00", UpperMoneyConverter.toLower("零万伍圆整"));
	}

	@Test
	void yiOnly() {
		assertEquals("100000000.00", UpperMoneyConverter.toLower("壹亿圆整"));
	}

	@Test
	void yiWithWan() {
		// 六亿五千万 = 650,000,000
		assertEquals("650000000.00", UpperMoneyConverter.toLower("陆亿伍仟万圆整"));
	}

	@Test
	void yiWithWanAndUnits() {
		assertEquals("120005678.00", UpperMoneyConverter.toLower("壹亿贰仟万伍仟陆佰柒拾捌圆整"));
	}

	@Test
	void yiWithJiaoFen() {
		assertEquals("650000000.79", UpperMoneyConverter.toLower("陆亿伍仟万圆柒角玖分"));
	}

	@Test
	void wanYi() {
		assertEquals("3000000000000.00", UpperMoneyConverter.toLower("叁万亿圆整"));
	}

	@Test
	void wanYiWithYi() {
		// 一万亿二千亿 = 1.2 万亿
		assertEquals("1200000000000.00", UpperMoneyConverter.toLower("壹万亿贰仟亿圆整"));
	}

	@Test
	void traditionalWanYi() {
		assertEquals("5000000000000.00", UpperMoneyConverter.toLower("伍萬億圆整"));
	}

	@Test
	void yiCoefficientOverWan() {
		// 一万二千亿 = 12000 亿
		assertEquals("1200000000000.00", UpperMoneyConverter.toLower("壹万贰仟亿圆整"));
	}

	@Test
	void yiCoefficientWithWanTail() {
		// 一万二千亿零五千万 = 12000亿(1.2万亿) + 5000万 = 1,200,050,000,000
		assertEquals("1200050000000.00", UpperMoneyConverter.toLower("壹万贰仟亿零伍仟万圆整"));
	}

	// ---- 个段 ----

	@Test
	void unitSectionDigitOnly() {
		assertEquals("9.00", UpperMoneyConverter.toLower("玖圆整"));
	}

	@Test
	void unitSectionLeadingShi() {
		assertEquals("15.00", UpperMoneyConverter.toLower("拾伍圆整"));
	}

	@Test
	void unitSectionZeroFill() {
		assertEquals("2001.00", UpperMoneyConverter.toLower("贰仟零壹圆整"));
	}

	// ---- 万段 ----

	@Test
	void wanSectionFullUnits() {
		assertEquals("12345.00", UpperMoneyConverter.toLower("壹万贰仟叁佰肆拾伍圆整"));
	}

	@Test
	void wanSectionLeadingShi() {
		assertEquals("100000.00", UpperMoneyConverter.toLower("拾万圆整"));
	}

	@Test
	void wanSectionMax() {
		assertEquals("999999.00", UpperMoneyConverter.toLower("玖拾玖万玖仟玖佰玖拾玖圆整"));
	}

	// ---- 亿段 ----

	@Test
	void yiSectionWithUnits() {
		assertEquals("3500000000.00", UpperMoneyConverter.toLower("叁拾伍亿圆整"));
	}

	@Test
	void yiSectionMaxCoefficient() {
		assertEquals("999900000000.00", UpperMoneyConverter.toLower("玖仟玖佰玖拾玖亿圆整"));
	}

	// ---- 万亿段 ----

	@Test
	void wanYiSectionWithUnits() {
		// 万亿系数带拾位：壹拾贰万亿 = 12 万亿
		assertEquals("12000000000000.00", UpperMoneyConverter.toLower("壹拾贰万亿圆整"));
	}

	@Test
	void wanYiZeroBridgeToUnit() {
		// 万亿段=1、亿/万段为 0、个段=1
		assertEquals("1000000000001.00", UpperMoneyConverter.toLower("壹万亿零壹圆整"));
	}

	@Test
	void wanYiZeroBridgeToWan() {
		// 万亿段=1、亿段为 0、万段=2000
		assertEquals("1000020000000.00", UpperMoneyConverter.toLower("壹万亿零贰仟万圆整"));
	}

	// ---- 跨段组合 ----

	@Test
	void yiZeroBridgeToWan() {
		// 亿段=1、万段=5、个段=0
		assertEquals("100050000.00", UpperMoneyConverter.toLower("壹亿零伍万圆整"));
	}

	@Test
	void allFourSections() {
		// 万亿=12、亿=3456、万=7890、个=1234
		assertEquals("12345678901234.00",
			UpperMoneyConverter.toLower("壹拾贰万亿叁仟肆佰伍拾陆亿柒仟捌佰玖拾万壹仟贰佰叁拾肆圆整"));
	}

	@Test
	void allFourSectionsQianLevel() {
		// 万亿=1234、亿=5678、万=1234、个=5678；同串内两个"万"分别走
		// 亿前置系数升位与普通万段结算两条分支
		assertEquals("1234567812345678.00",
			UpperMoneyConverter.toLower("壹仟贰佰叁拾肆万亿伍仟陆佰柒拾捌亿壹仟贰佰叁拾肆万伍仟陆佰柒拾捌圆整"));
	}

	// ---- 溢出保护 ----

	@Test
	void overflowedAmount_returnsNull() {
		// 连续多个"万"是"亿"的前置系数时，段值每次 ×10^4 ⇒ 金额超出 long 范围
		// ⇒ 必须判为解析失败，不能返回回绕后的假巨额 —— 那会被下游当成有效值
		// 去覆盖 OCR 正确识别的小写金额
		assertNull(UpperMoneyConverter.toLower("壹万壹万壹万壹亿圆整"));
	}

	@Test
	void overflowedAmountWithMoreWan_returnsNull() {
		// 更长的畸形输入同样必须返回 null
		assertNull(UpperMoneyConverter.toLower("壹万壹万壹万壹万壹万壹万壹万壹万壹万壹亿圆整"));
	}

	@Test
	void amplifiedAmountWithinLong_isParsed() {
		// 溢出阈值下方：两个"万"前置系数（10^16 量级，仍在 long 内）必须正常解析，
		// 证明溢出保护没有误伤合法值
		assertEquals("10001000100000000.00",
			UpperMoneyConverter.toLower("壹万壹万壹亿圆整"));
	}

	@Test
	void maxAmountWithinLong_isParsed() {
		// 边界：仍在 long 范围内的最大四段金额必须正常解析，不能被溢出保护误伤
		assertEquals("9999999999999999.00",
			UpperMoneyConverter.toLower("玖仟玖佰玖拾玖万亿玖仟玖佰玖拾玖亿玖仟玖佰玖拾玖万玖仟玖佰玖拾玖圆整"));
	}
}
