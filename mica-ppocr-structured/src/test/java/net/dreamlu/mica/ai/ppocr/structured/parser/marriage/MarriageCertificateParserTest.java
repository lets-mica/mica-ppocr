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

package net.dreamlu.mica.ai.ppocr.structured.parser.marriage;

import net.dreamlu.mica.ai.ppocr.engine.PPOcrV6Result;
import net.dreamlu.mica.ai.ppocr.structured.parser.core.ParserTestSupport;
import net.dreamlu.mica.ai.ppocr.utils.CollUtil;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 结婚证解析器单元测试。
 *
 * <p>姓名、证件号与版面内容全部为合成占位数据，不包含真实个人信息。
 */
class MarriageCertificateParserTest extends ParserTestSupport {

	@Test
	void parse_twoPeopleWithoutCrossAssignment() {
		MarriageCertificateResult r = parse(new MarriageCertificateParser(null), standardResults());
		assertEquals("测试持证人", r.getHolderName());
		assertEquals("2009年2月18日", r.getRegistrationDate());
		assertEquals("测试结字010901616", r.getCertificateNo());
		assertNull(r.getRemark());

		assertEquals("测试甲", r.getHolder().getName());
		assertEquals("女", r.getHolder().getGender());
		assertEquals("中华人民共和国", r.getHolder().getNationality());
		assertEquals("1988年1月28日", r.getHolder().getBirthDate());
		assertEquals("110101198801280027", r.getHolder().getIdNumber());

		assertEquals("测试乙", r.getSpouse().getName());
		assertEquals("男", r.getSpouse().getGender());
		assertEquals("1982年7月17日", r.getSpouse().getBirthDate());
		assertEquals("110101198207170036", r.getSpouse().getIdNumber());
		assertNotSame(r.getHolder(), r.getSpouse());
	}

	@Test
	void parse_mergedLabelsDoNotBackfillGender() {
		List<PPOcrV6Result> results = CollUtil.listOf(
			box("持证人测试持证人", 50, 100, 230, 125),
			box("登记日期：2009年2月18日", 50, 150, 340, 175),
			box("结婚证字号：测试结字010901616", 50, 200, 400, 225),
			box("姓名测试甲", 50, 300, 180, 325),
			box("国籍中华人民共和国", 50, 340, 300, 365),
			box("出生日期1988年1月28日", 300, 340, 580, 365),
			box("身份证件号110101198801280027", 50, 380, 450, 405),
			box("姓名测试乙", 50, 500, 180, 525),
			box("性别男", 300, 500, 380, 525),
			box("国籍中华人民共和国", 50, 540, 300, 565),
			box("出生日期1982年7月17日", 300, 540, 580, 565),
			box("身份证件号110101198207170036", 50, 580, 450, 605)
		);
		MarriageCertificateResult r = parse(new MarriageCertificateParser(null), results);
		assertEquals("测试持证人", r.getHolderName());
		assertEquals("2009年2月18日", r.getRegistrationDate());
		assertEquals("测试结字010901616", r.getCertificateNo());
		assertEquals("测试甲", r.getHolder().getName());
		assertNull(r.getHolder().getGender(), "性别 OCR 未识别时保持 null，不从身份证号回填");
		assertEquals("110101198801280027", r.getHolder().getIdNumber());
		assertEquals("测试乙", r.getSpouse().getName());
		assertEquals("男", r.getSpouse().getGender());
	}

	@Test
	void parse_supports15DigitAndTrailingX() {
		List<PPOcrV6Result> results = CollUtil.listOf(
			box("持证人测试持证人", 50, 100, 230, 125),
			box("登记日期2009年2月18日", 50, 150, 340, 175),
			box("结婚证字号测试结字010901616", 50, 200, 400, 225),
			box("姓名测试甲", 50, 300, 180, 325),
			box("身份证件号110101900101001", 50, 380, 450, 405),
			box("姓名测试乙", 50, 500, 180, 525),
			box("身份证件号11010119880128002X", 50, 580, 450, 605)
		);
		MarriageCertificateResult r = parse(new MarriageCertificateParser(null), results);
		assertEquals("110101900101001", r.getHolder().getIdNumber());
		assertEquals("11010119880128002X", r.getSpouse().getIdNumber());
	}

	@Test
	void parse_photographedLayoutKeepsBothNamesAndSkipsSeal() {
		// 合成数据 + 实际样本的版面坐标：姓名单框、性别与值合并、印章文字倾斜。
		List<PPOcrV6Result> results = CollUtil.listOf(
			box("持证人测试甲", 583, 173, 715, 201),
			box("登记日期2009年2月18日", 584, 244, 787, 273),
			box("结婚证字号测试结字010901616", 585, 315, 818, 339),
			box("备注", 582, 365, 625, 391),
			box("省民", 764, 368, 830, 406),
			box("印章残片", 715, 370, 787, 449),
			box("姓名", 578, 500, 620, 526),
			box("测试甲", 666, 494, 707, 520),
			box("性别", 826, 497, 859, 518),
			box("女", 897, 500, 913, 515),
			box("国籍", 578, 531, 617, 556),
			box("中华人民共和国", 669, 526, 787, 549),
			box("出生日期1988年1月28日", 825, 527, 994, 549),
			box("身份证件号110101198801280027", 576, 557, 820, 586),
			box("姓名", 566, 626, 608, 654),
			box("测试乙", 665, 625, 704, 649),
			box("性别 男", 820, 621, 921, 649),
			box("国籍", 565, 660, 606, 687),
			box("中华人民共和国", 658, 655, 783, 680),
			box("出生日期1982年7月17日", 824, 655, 1000, 680),
			box("身份证件号110101198207170036", 564, 691, 818, 720)
		);
		MarriageCertificateResult r = parse(new MarriageCertificateParser(null), results);
		assertEquals("测试结字010901616", r.getCertificateNo());
		assertEquals("测试甲", r.getHolder().getName());
		assertEquals("测试乙", r.getSpouse().getName());
		assertNull(r.getRemark());
	}

	@Test
	void parse_alphanumericCertificateAndTiltedSecondBirthDate() {
		List<PPOcrV6Result> results = CollUtil.listOf(
			box("持证人测试甲", 286, 277, 558, 321),
			box("登记日期2017年09月15日", 290, 418, 688, 475),
			box("结婚证字号", 289, 556, 462, 605),
			box("J000000-1230-123000", 466, 564, 842, 624),
			box("备注", 289, 663, 362, 710),
			box("姓名测试甲", 292, 932, 523, 981),
			box("性别男", 766, 925, 925, 1000),
			box("国籍 中国", 292, 986, 488, 1061),
			box("出生日期1993年03月06日", 771, 992, 1159, 1057),
			box("身份证件号411528199303060018", 296, 1054, 880, 1100),
			box("姓名", 294, 1175, 366, 1217),
			box("测试乙", 390, 1178, 523, 1228),
			box("性别女", 768, 1169, 919, 1228),
			box("国籍", 294, 1231, 367, 1277),
			box("中国", 392, 1249, 482, 1299),
			box("出生日期1989年12月30日", 768, 1221, 1163, 1309),
			box("身份证件号311528198912300018", 292, 1289, 873, 1353)
		);
		MarriageCertificateResult r = parse(new MarriageCertificateParser(null), results);
		assertEquals("J000000-1230-123000", r.getCertificateNo());
		assertEquals("测试甲", r.getHolder().getName());
		assertEquals("测试乙", r.getSpouse().getName());
		assertEquals("1989年12月30日", r.getSpouse().getBirthDate());
		assertNull(r.getRemark());
	}

	@Test
	void parse_overlappingGenderBoxesAndFragmentedNationality() {
		List<PPOcrV6Result> results = CollUtil.listOf(
			box("持证人测试甲", 257, 265, 515, 306),
			box("登记日期2015年08月03日", 257, 405, 675, 453),
			box("结婚证字号J151515-1555-155555", 262, 546, 824, 596),
			box("备注", 266, 664, 337, 707),
			box("姓名", 272, 895, 343, 942),
			box("测试甲", 388, 893, 513, 940),
			box("性别", 759, 896, 831, 935),
			box("女", 809, 894, 931, 948),
			box("中国", 334, 968, 472, 1018),
			box("出生日期1978年12月23日", 759, 979, 1150, 1019),
			box("身份证件号411528197812230018", 279, 1064, 796, 1104),
			box("姓名", 278, 1161, 349, 1204),
			box("测试乙", 360, 1157, 486, 1200),
			box("性别", 762, 1160, 832, 1199),
			box("男", 809, 1157, 929, 1209),
			box("国", 274, 1198, 318, 1318),
			box("中国", 343, 1227, 471, 1278),
			box("出生日期1977年04月01日", 761, 1241, 1150, 1284),
			box("身份证件号311528197704010018", 284, 1325, 793, 1365)
		);
		MarriageCertificateResult r = parse(new MarriageCertificateParser(null), results);
		assertEquals("女", r.getHolder().getGender());
		assertEquals("中国", r.getHolder().getNationality());
		assertEquals("男", r.getSpouse().getGender());
		assertEquals("中国", r.getSpouse().getNationality());
		assertEquals("1977年04月01日", r.getSpouse().getBirthDate());
	}

	@Test
	void parse_fieldBoxesOnlyForPresentValues() {
		MarriageCertificateResult r = parse(new MarriageCertificateParser(null), standardResults());
		assertFalse(r.getFieldBoxes().isEmpty());
		assertTrue(r.getFieldBoxes().containsKey("holder.name"));
		assertTrue(r.getFieldBoxes().containsKey("spouse.idNumber"));
		assertFalse(r.getFieldBoxes().containsKey("remark"));
		assertEquals("测试甲", r.getHolder().getName());
	}

	@Test
	void parse_mergedRemarkWithSealFragmentIsRejected() {
		// 合并框把印章碎字一起识别进来时，不能把碎片当作备注值（也不回填 fieldBoxes）。
		List<PPOcrV6Result> results = CollUtil.listOf(
			box("持证人测试持证人", 50, 100, 230, 125),
			box("登记日期：2009年2月18日", 50, 150, 340, 175),
			box("结婚证字号：测试结字010901616", 50, 200, 400, 225),
			box("备注省民", 50, 250, 200, 275),
			box("姓名测试甲", 50, 300, 180, 325),
			box("国籍中华人民共和国", 50, 340, 300, 365),
			box("出生日期1988年1月28日", 300, 340, 580, 365),
			box("身份证件号110101198801280027", 50, 380, 450, 405),
			box("姓名测试乙", 50, 500, 180, 525),
			box("性别男", 300, 500, 380, 525),
			box("出生日期1982年7月17日", 300, 540, 580, 565),
			box("身份证件号110101198207170036", 50, 580, 450, 605)
		);
		MarriageCertificateResult r = parse(new MarriageCertificateParser(null), results);
		assertNull(r.getRemark());
		assertFalse(r.getFieldBoxes().containsKey("remark"));
	}

	@Test
	void parse_nameAndIdNumberWhenValueBoxOverlapsLabel() {
		// 合成数据 + 倾斜版面坐标：姓名/证件号值框起点落进标签框内部（交叠 > 10px）。
		// 修正前：10px 规则把值框整条滤掉且无兜底 ⇒ 姓名/证件号恒 null。
		List<PPOcrV6Result> results = CollUtil.listOf(
			box("持证人", 50, 100, 130, 125),
			box("测试持证人", 160, 100, 280, 125),
			box("登记日期", 50, 150, 140, 175),
			box("2009年2月18日", 160, 150, 340, 175),
			box("结婚证字号", 50, 200, 160, 225),
			box("测试结字010901616", 180, 200, 400, 225),
			box("姓名", 50, 300, 200, 325),
			box("测试甲", 165, 300, 300, 325),       // 起点 165 <= 200-10：交叠 35px
			box("性别", 400, 300, 450, 325),
			box("女", 500, 300, 530, 325),
			box("身份证件号", 50, 380, 210, 405),
			box("110101198801280027", 190, 380, 450, 405) // 起点 190 <= 210-10：交叠 20px
		);
		MarriageCertificateResult r = parse(new MarriageCertificateParser(null), results);
		assertNotNull(r.getHolder());
		assertEquals("测试甲", r.getHolder().getName());
		assertEquals("110101198801280027", r.getHolder().getIdNumber());
	}

	@Test
	void parse_emptyResults() {
		MarriageCertificateResult r = parse(new MarriageCertificateParser(null), CollUtil.<PPOcrV6Result>listOf());
		assertNotNull(r);
		assertNull(r.getHolderName());
		assertNull(r.getHolder());
		assertNull(r.getSpouse());
		assertTrue(r.isNeedsReview());
		assertTrue(r.getRawResults().isEmpty());
	}

	private static List<PPOcrV6Result> standardResults() {
		return CollUtil.listOf(
			box("持证人", 50, 100, 130, 125),
			box("测试持证人", 160, 100, 280, 125),
			box("登记日期", 50, 150, 140, 175),
			box("2009年2月18日", 160, 150, 340, 175),
			box("结婚证字号", 50, 200, 160, 225),
			box("测试结字010901616", 180, 200, 400, 225),
			box("备注", 50, 250, 100, 275),
			box("姓名", 50, 300, 100, 325),
			box("测试甲", 160, 300, 250, 325),
			box("性别", 300, 300, 350, 325),
			box("女", 450, 300, 480, 325),
			box("国籍", 50, 340, 100, 365),
			box("中华人民共和国", 160, 340, 310, 365),
			box("出生日期", 350, 340, 450, 365),
			box("1988年1月28日", 470, 340, 650, 365),
			box("身份证件号", 50, 380, 160, 405),
			box("110101198801280027", 180, 380, 450, 405),
			box("姓名", 50, 500, 100, 525),
			box("测试乙", 160, 500, 250, 525),
			box("性别", 300, 500, 350, 525),
			box("男", 450, 500, 480, 525),
			box("国籍", 50, 540, 100, 565),
			box("中华人民共和国", 160, 540, 310, 565),
			box("出生日期", 350, 540, 450, 565),
			box("1982年7月17日", 470, 540, 650, 565),
			box("身份证件号", 50, 580, 160, 605),
			box("110101198207170036", 180, 580, 450, 605)
		);
	}

	@Test
	void parse_typedDateFields() {
		MarriageCertificateResult r = parse(new MarriageCertificateParser(null), standardResults());
		assertEquals(LocalDate.of(2009, 2, 18), r.getRegistrationDateValue());
		assertNotNull(r.getHolder());
		assertEquals(LocalDate.of(1988, 1, 28), r.getHolder().getBirthDateValue());
		assertNotNull(r.getSpouse());
		assertEquals(LocalDate.of(1982, 7, 17), r.getSpouse().getBirthDateValue());
	}

}
