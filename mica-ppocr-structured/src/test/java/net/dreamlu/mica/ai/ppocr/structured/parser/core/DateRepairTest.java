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

package net.dreamlu.mica.ai.ppocr.structured.parser.core;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 日期修复单元测试。
 *
 * <p>覆盖 OCR 把日期分隔符认错的各种形态：认成数字、认成点、认成汉字、漏掉补零。
 */
class DateRepairTest {

	@Test
	void repairDate_separatorRecognizedAsDigit_restoredByDigitsRearrange() {
		// "2015-0518"：短横线被认成 0，8 位数字凑齐后按 yyyyMMdd 还原
		assertEquals("2015-05-18", DateRepair.repairDate("2015-0518"));
	}

	@Test
	void repairDate_normalSeparator_unchanged() {
		assertEquals("2015-05-18", DateRepair.repairDate("2015-05-18"));
		assertEquals("2015-05-18", DateRepair.repairDate("2015.05.18"));
		assertEquals("2015-05-18", DateRepair.repairDate("2015/05/18"));
		assertEquals("2015-05-18", DateRepair.repairDate("2015年05月18日"));
	}

	@Test
	void repairDate_singleDigitMonthAndDay_zeroPadded() {
		assertEquals("2015-05-08", DateRepair.repairDate("2015-5-8"));
		assertEquals("2015-03-05", DateRepair.repairDate("2015年3月5日"));
	}

	@Test
	void repairDate_eightDigits_restoredDirectly() {
		assertEquals("2015-05-18", DateRepair.repairDate("20150518"));
	}

	@Test
	void repairDate_daySplitByDot_keepsAllDigits() {
		// "2017-05-1.2"：日期里的点把 "12" 拆成 "1" + "2"
		assertEquals("2017-05-12", DateRepair.repairDate("2017-05-1.2"));
	}

	@Test
	void repairDate_trailingNoise_stillRepaired() {
		assertEquals("2017-05-12", DateRepair.repairDate("2017-05-12."));
	}

	@Test
	void repairDate_trailingTime_slidingWindowTakesFirstValidDate() {
		assertEquals("2015-05-18", DateRepair.repairDate("2015-05-18 12:30"));
	}

	@Test
	void repairDate_illegalDate_notRepaired() {
		// 月份 13 不是合法月份
		assertNull(DateRepair.repairDate("2015-13-18"));
		// 2 月没有 30 日
		assertNull(DateRepair.repairDate("2015-02-30"));
		// 平年 2 月 29 日非法
		assertNull(DateRepair.repairDate("2015-02-29"));
		// 闰年 2 月 29 日合法
		assertEquals("2016-02-29", DateRepair.repairDate("2016-02-29"));
	}

	@Test
	void repairDate_nullOrNonDateText_returnsNull() {
		assertNull(DateRepair.repairDate(null));
		assertNull(DateRepair.repairDate(""));
		assertNull(DateRepair.repairDate("   "));
		assertNull(DateRepair.repairDate("长期"));
		assertNull(DateRepair.repairDate("2015"));
	}

	@Test
	void isRepairableDate_matchesRepairResult() {
		assertTrue(DateRepair.isRepairableDate("2015-0518"));
		assertFalse(DateRepair.isRepairableDate("2015-13-18"));
	}

	@Test
	void looksLikeDate_dateShapes_true() {
		// 恰好 8 位纯数字
		assertTrue(DateRepair.looksLikeDate("20150305"));
		// 含日期分隔符（年/月/日 或 -/./）
		assertTrue(DateRepair.looksLikeDate("2015年3月5日"));
		assertTrue(DateRepair.looksLikeDate("2015-03-05"));
		assertTrue(DateRepair.looksLikeDate("2015.03.05"));
		assertTrue(DateRepair.looksLikeDate("2015/03/05"));
	}

	@Test
	void looksLikeDate_nonDate_false() {
		// 长数字串无分隔符：身份证号等，滑窗修出来的只会是假日期
		assertFalse(DateRepair.looksLikeDate("11010519491231002X"));
		assertFalse(DateRepair.looksLikeDate("2015"));
		assertFalse(DateRepair.looksLikeDate("长期"));
		assertFalse(DateRepair.looksLikeDate("abc"));
		assertFalse(DateRepair.looksLikeDate(""));
		assertFalse(DateRepair.looksLikeDate(null));
	}

	// ==================== 类型化转换 ====================

	@Test
	void toLocalDate_commonShapes() {
		assertEquals(LocalDate.of(1973, 10, 24), DateRepair.toLocalDate("1973年10月24日"));
		assertEquals(LocalDate.of(1996, 1, 11), DateRepair.toLocalDate("1996 年 1 月 11 日"));
		assertEquals(LocalDate.of(2020, 1, 1), DateRepair.toLocalDate("2020.01.01"));
		assertEquals(LocalDate.of(2015, 5, 18), DateRepair.toLocalDate("2015-0518"));
		assertEquals(LocalDate.of(2015, 5, 18), DateRepair.toLocalDate("20150518"));
	}

	@Test
	void toLocalDate_illegalOrNonDate_null() {
		assertNull(DateRepair.toLocalDate(null));
		assertNull(DateRepair.toLocalDate(""));
		assertNull(DateRepair.toLocalDate("长期"));
		assertNull(DateRepair.toLocalDate("2015-13-18"));
		assertNull(DateRepair.toLocalDate("2015-02-30"));
		// 身份证号这类长数字串：闸门拦住，不许滑窗修成假日期
		assertNull(DateRepair.toLocalDate("11010519491231002X"));
		// 银行卡有效期只有月精度，补"日"就是造假
		assertNull(DateRepair.toLocalDate("12/25"));
	}

	@Test
	void toLocalDate_withClock_keepsDatePart() {
		assertEquals(LocalDate.of(2014, 9, 9), DateRepair.toLocalDate("2014年09月09日15:52开"));
		assertEquals(LocalDate.of(2015, 5, 18), DateRepair.toLocalDate("2015-05-18 12:30"));
	}

	@Test
	void toLocalTime_commonShapes() {
		assertEquals(LocalTime.of(15, 52), DateRepair.toLocalTime("15:52"));
		assertEquals(LocalTime.of(9, 0), DateRepair.toLocalTime("09:00"));
		assertEquals(LocalTime.of(15, 1), DateRepair.toLocalTime("15：01"));
		assertEquals(LocalTime.of(15, 1, 30), DateRepair.toLocalTime("15:01:30"));
	}

	@Test
	void toLocalTime_noClock_null() {
		assertNull(DateRepair.toLocalTime(null));
		assertNull(DateRepair.toLocalTime(""));
		assertNull(DateRepair.toLocalTime("2015-05-18"));
		assertNull(DateRepair.toLocalTime("长期"));
		// 冒号后不足两位：不是时刻，是 OCR 把分隔符认成冒号的噪声
		assertNull(DateRepair.toLocalTime("2021-0:3-13"));
	}

	@Test
	void toLocalDateTime_fromSingleText() {
		assertEquals(LocalDateTime.of(2014, 9, 9, 15, 52),
			DateRepair.toLocalDateTime("2014年09月09日15:52开"));
		// 缺日期或缺时刻都不给
		assertNull(DateRepair.toLocalDateTime("15:52"));
		assertNull(DateRepair.toLocalDateTime("2014年09月09日"));
	}

	@Test
	void toLocalDateTime_fromDateAndTime() {
		assertEquals(LocalDateTime.of(2014, 9, 9, 15, 52),
			DateRepair.toLocalDateTime(LocalDate.of(2014, 9, 9), LocalTime.of(15, 52)));
		assertNull(DateRepair.toLocalDateTime(LocalDate.of(2014, 9, 9), null));
		assertNull(DateRepair.toLocalDateTime(null, LocalTime.of(15, 52)));
	}

	@Test
	void toYearMonth_monthYear() {
		assertEquals(YearMonth.of(2025, 12), DateRepair.toYearMonth("12/25"));
		assertEquals(YearMonth.of(2025, 12), DateRepair.toYearMonth("12/2025"));
		assertEquals(YearMonth.of(2005, 1), DateRepair.toYearMonth("1/05"));
	}

	@Test
	void toYearMonth_nonMonthYear_null() {
		assertNull(DateRepair.toYearMonth(null));
		assertNull(DateRepair.toYearMonth(""));
		assertNull(DateRepair.toYearMonth("长期"));
		// 完整日期不是月年形态
		assertNull(DateRepair.toYearMonth("2020-01-01"));
		// 月份非法
		assertNull(DateRepair.toYearMonth("13/25"));
	}
}
