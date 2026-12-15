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

import lombok.extern.slf4j.Slf4j;
import net.dreamlu.mica.ai.ppocr.engine.PPOcrV6Engine;
import net.dreamlu.mica.ai.ppocr.engine.PPOcrV6Result;
import net.dreamlu.mica.ai.ppocr.structured.parser.core.BaseStructuredParser;
import net.dreamlu.mica.ai.ppocr.structured.parser.core.DateRepair;
import net.dreamlu.mica.ai.ppocr.structured.parser.core.FieldConfidence;
import net.dreamlu.mica.ai.ppocr.structured.parser.core.FieldSource;
import net.dreamlu.mica.ai.ppocr.structured.parser.core.LabelMatcher;
import net.dreamlu.mica.ai.ppocr.structured.parser.core.LabelMatcher.LabeledMatch;
import net.dreamlu.mica.ai.ppocr.structured.parser.core.ParsedField;
import net.dreamlu.mica.ai.ppocr.structured.parser.core.ValidationResult;
import net.dreamlu.mica.ai.ppocr.structured.parser.core.Validations;
import net.dreamlu.mica.ai.ppocr.utils.CollUtil;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 中国结婚证 OCR 结构化解析器。
 *
 * <p>版面特点：顶部为持证人、登记日期、结婚证字号、备注；下方有两组完全相同的
 * 姓名 / 性别 / 国籍 / 出生日期 / 身份证件号标签。解析时先定位两个“姓名”标签，
 * 将下方区域按 y 范围划分为两栏，再在各自栏内按标签与位置取值，避免双方串值。
 *
 * <p>所有字段均以 OCR 识别结果为准：优先标签及合并框，其次当前栏内的位置匹配；
 * 不从身份证号推算或回填性别、出生日期。
 * 不修改 OCR 引擎及公共 {@link LabelMatcher}。
 */
@Slf4j
public class MarriageCertificateParser extends BaseStructuredParser<MarriageCertificateResult> {

	private static final Pattern WHITESPACE_PATTERN = Pattern.compile("[\\s\\u3000]+");
	private static final Pattern ID_NUMBER_PATTERN = Pattern.compile(
		"(?<![0-9A-Za-z])(?:[0-9]{17}[0-9Xx]|[0-9]{15})(?![0-9A-Za-z])");
	private static final Pattern DATE_PATTERN = Pattern.compile(
		"\\d{4}[\\s\\u3000]*年[\\s\\u3000]*\\d{1,2}[\\s\\u3000]*月[\\s\\u3000]*\\d{1,2}[\\s\\u3000]*日?");
	private static final Pattern CERTIFICATE_NO_PATTERN = Pattern.compile(
		"[\\u4e00-\\u9fa5]{1,12}结字[\\s\\u3000]*[0-9]{6,}");
	private static final Pattern ALPHANUMERIC_CERTIFICATE_NO_PATTERN = Pattern.compile(
		"[A-Za-z][0-9]+(?:-[0-9]+)+");
	private static final Pattern GENDER_PATTERN = Pattern.compile("[男女]");
	private static final Pattern LABEL_PUNCT_PATTERN = Pattern.compile("[：:，,\\s\\u3000]+");
	private static final List<String> KNOWN_LABELS = CollUtil.listOf(
		"姓名", "性别", "国籍", "出生日期", "身份证件号", "身份证件号码",
		"持证人", "登记日期", "结婚证字号", "备注");

	/**
	 * 构造结婚证解析器。
	 *
	 * @param engine PP-OCRv6 推理引擎；仅调用 {@link #parseResults(List)} 时可为 null
	 */
	public MarriageCertificateParser(PPOcrV6Engine engine) {
		super(engine);
	}

	@Override
	public MarriageCertificateResult parseResults(List<PPOcrV6Result> results) {
		MarriageCertificateResult r = new MarriageCertificateResult();
		r.setRawResults(new ArrayList<>(results));

		ParsedField holderName = parseHolderName(results);
		ParsedField registrationDate = parseTopDate(results);
		ParsedField certificateNo = parseCertificateNo(results);
		ParsedField remark = parseRemark(results);
		r.setHolderName(holderName.value());
		r.setRegistrationDate(registrationDate.value());
		r.setRegistrationDateValue(DateRepair.toLocalDate(registrationDate.value()));
		r.setCertificateNo(certificateNo.value());
		r.setRemark(remark.value());
		apply(r, "holderName", holderName);
		apply(r, "registrationDate", registrationDate);
		apply(r, "certificateNo", certificateNo);
		apply(r, "remark", remark);
		putConfidence(r, "holderName", holderName, null);
		putConfidence(r, "registrationDate", registrationDate, null);
		putConfidence(r, "certificateNo", certificateNo, null);

		List<PPOcrV6Result> nameLabels = findNameLabels(results);
		if (!nameLabels.isEmpty()) {
			ParsedPerson holder = parsePerson(results, nameLabels.get(0),
				nameLabels.size() > 1 ? nameLabels.get(1) : null);
			r.setHolder(holder.person);
			applyPerson(r, "holder", holder);
		}
		if (nameLabels.size() > 1) {
			ParsedPerson spouse = parsePerson(results, nameLabels.get(1), null);
			r.setSpouse(spouse.person);
			applyPerson(r, "spouse", spouse);
		}
		markExpectedFields(r);
		return r;
	}

	/**
	 * 持证人只从顶部区域取值，不能误用下方“姓名”栏。
	 */
	private static ParsedField parseHolderName(List<PPOcrV6Result> results) {
		List<PPOcrV6Result> labels = findLabelBoxes(results, "持证人");
		if (labels.isEmpty()) {
			log.debug("结婚证解析：未找到持证人标签");
			return ParsedField.missing();
		}
		PPOcrV6Result label = labels.get(0);
		LabeledMatch match = matchRight(results, label, "持证人", true);
		return match.hasValue() ? LabelMatcher.toParsedField(match, FieldSource.LABEL) : ParsedField.missing();
	}

	private static ParsedField parseTopDate(List<PPOcrV6Result> results) {
		List<PPOcrV6Result> labels = findLabelBoxes(results, "登记日期");
		if (!labels.isEmpty()) {
			LabeledMatch match = matchRight(results, labels.get(0), "登记日期", true);
			String date = extractDate(match.value());
			if (date != null) {
				return LabelMatcher.toParsedField(match, FieldSource.LABEL, compact(date));
			}
		}
		log.debug("结婚证解析：登记日期标签定位未取到合法日期");
		return ParsedField.missing();
	}

	private static ParsedField parseCertificateNo(List<PPOcrV6Result> results) {
		List<PPOcrV6Result> labels = findLabelBoxes(results, "结婚证字号");
		if (!labels.isEmpty()) {
			LabeledMatch match = matchRight(results, labels.get(0), "结婚证字号", true);
			String no = extractCertificateNo(match.value());
			if (no == null) {
				no = extract(ALPHANUMERIC_CERTIFICATE_NO_PATTERN, compact(match.value()));
			}
			if (no != null) {
				return LabelMatcher.toParsedField(match, FieldSource.LABEL, no);
			}
		}
		LabeledMatch fallback = LabelMatcher.matchSubstringWithBox(results, MarriageCertificateParser::extractCertificateNo);
		if (fallback.hasValue()) {
			log.debug("结婚证解析：结婚证字号正则兜底命中");
			return LabelMatcher.toParsedField(fallback, FieldSource.PATTERN);
		}
		return ParsedField.missing();
	}

	private static ParsedField parseRemark(List<PPOcrV6Result> results) {
		List<PPOcrV6Result> labels = findLabelBoxes(results, "备注");
		List<PPOcrV6Result> names = findNameLabels(results);
		if (labels.isEmpty()) {
			return ParsedField.missing();
		}
		PPOcrV6Result label = labels.get(0);
		String merged = mergedValue(label, "备注");
		// 合并框可能把紧邻的印章碎片（如“备注省民”“备注（盖章）”）一起识别进来。
		// 独立标签路径下面有同排/邻近/印章排除，合并框路径必须做同样的垃圾值校验，
		// 否则 remark 会被填成印章残片并回填 fieldBoxes / 置信度。
		if (merged != null && isPlausibleRemark(merged)) {
			return LabelMatcher.toParsedField(LabeledMatch.of(merged, label),
				FieldSource.LABEL, compact(merged));
		}
		// 独立“备注”标签右侧很远才是印章区域，不能把弧形印章碎片当作备注。
		// 只接受紧邻标签、且基本处在同一水平行的值框。
		int labelMaxX = LabelMatcher.maxX(label);
		int labelCenterY = (LabelMatcher.minY(label) + LabelMatcher.maxY(label)) / 2;
		int labelHeight = LabelMatcher.maxY(label) - LabelMatcher.minY(label);
		int maxX = labelMaxX + Math.max(labelHeight * 5, 100);
		int bottom = names.isEmpty() ? Integer.MAX_VALUE : LabelMatcher.minY(names.get(0));
		PPOcrV6Result best = null;
		int bestScore = Integer.MAX_VALUE;
		for (PPOcrV6Result r : results) {
			if (r == label || LabelMatcher.minY(r) >= bottom) {
				continue;
			}
			String text = r.text();
			if (text == null || text.isEmpty() || isKnownLabel(text)) {
				continue;
			}
			if (LabelMatcher.minX(r) <= labelMaxX - 10 || LabelMatcher.minX(r) > maxX) {
				continue;
			}
			int centerY = (LabelMatcher.minY(r) + LabelMatcher.maxY(r)) / 2;
			if (Math.abs(centerY - labelCenterY) > labelHeight / 4) {
				continue;
			}
			int score = (LabelMatcher.minX(r) - labelMaxX) * 10 + Math.abs(centerY - labelCenterY);
			if (score < bestScore) {
				bestScore = score;
				best = r;
			}
		}
		return best == null ? ParsedField.missing()
			: LabelMatcher.toParsedField(LabeledMatch.of(best.text(), best), FieldSource.LABEL, compact(best.text()));
	}

	/**
	 * 找下方人员栏的姓名标签；顶部持证人标签不参与。
	 */
	private static List<PPOcrV6Result> findNameLabels(List<PPOcrV6Result> results) {
		List<PPOcrV6Result> labels = findLabelBoxes(results, "姓名");
		labels.sort(Comparator.comparingInt(LabelMatcher::minY));
		return labels;
	}

	private static ParsedPerson parsePerson(List<PPOcrV6Result> results,
									 PPOcrV6Result nameLabel, PPOcrV6Result nextNameLabel) {
		int minY = LabelMatcher.minY(nameLabel) - (LabelMatcher.maxY(nameLabel) - LabelMatcher.minY(nameLabel));
		int maxY = nextNameLabel == null ? Integer.MAX_VALUE : LabelMatcher.minY(nextNameLabel);
		ParsedField name = parseRegionField(results, nameLabel, minY, maxY, "姓名", null);
		ParsedField gender = parseRegionField(results, nameLabel, minY, maxY, "性别", GENDER_PATTERN);
		ParsedField nationality = parseRegionField(results, nameLabel, minY, maxY, "国籍", null);
		if (!nationality.hasValue()) {
			nationality = parsePersonNationality(results, nameLabel, nextNameLabel);
		}
		ParsedField birthDate = parseRegionField(results, nameLabel, minY, maxY, "出生日期", DATE_PATTERN);
		if (!birthDate.hasValue()) {
			// 倾斜版面的出生日期框可能整体低于下一栏姓名标签，按左右列与人员栏中点兜底。
			birthDate = parsePersonDate(results, nameLabel, nextNameLabel);
		}
		ParsedField idNumber = parseRegionField(results, nameLabel, minY, maxY, "身份证件号", ID_NUMBER_PATTERN);
		if (!idNumber.hasValue()) {
			idNumber = parseRegionField(results, nameLabel, minY, maxY, "身份证件号码", ID_NUMBER_PATTERN);
		}

		MarriagePerson person = new MarriagePerson();
		person.setName(name.value());
		person.setNationality(nationality.value());
		person.setBirthDate(birthDate.value());
		person.setBirthDateValue(DateRepair.toLocalDate(birthDate.value()));
		person.setIdNumber(idNumber.value());
		person.setGender(gender.value());
		return new ParsedPerson(person, name, gender, nationality, birthDate, idNumber);
	}

	/**
	 * 性别兜底：性别只使用本栏 OCR 值；支持两种场景 ——
	 * ① 倾斜导致"女"与"性别"标签左右交叠；
	 * ② 标签本身缺失。
	 */
	private static ParsedField parseGenderInPersonRow(List<PPOcrV6Result> results,
											 PPOcrV6Result nameLabel, int minY, int maxY) {
		int centerY = (LabelMatcher.minY(nameLabel) + LabelMatcher.maxY(nameLabel)) / 2;
		int height = LabelMatcher.maxY(nameLabel) - LabelMatcher.minY(nameLabel);
		int nameX = LabelMatcher.minX(nameLabel);
		PPOcrV6Result best = null;
		int bestDistance = Integer.MAX_VALUE;
		for (PPOcrV6Result r : results) {
			if (LabelMatcher.minY(r) < minY || LabelMatcher.minY(r) >= maxY
				|| LabelMatcher.minX(r) <= nameX + 50) {
				continue;
			}
			String value = extract(GENDER_PATTERN, r.text());
			if (value == null) {
				continue;
			}
			int distance = Math.abs((LabelMatcher.minY(r) + LabelMatcher.maxY(r)) / 2 - centerY);
			if (distance <= height && distance < bestDistance) {
				bestDistance = distance;
				best = r;
			}
		}
		return best == null ? ParsedField.missing()
			: LabelMatcher.toParsedField(LabeledMatch.of(best.text(), best), FieldSource.LABEL,
				extract(GENDER_PATTERN, best.text()));
	}

	/**
	 * 国籍兜底：OCR 漏掉“国籍”标签时，按本栏姓名下方的左列“中国”识别。
	 */
	private static ParsedField parsePersonNationality(List<PPOcrV6Result> results,
											  PPOcrV6Result nameLabel, PPOcrV6Result nextNameLabel) {
		int nameMinY = LabelMatcher.minY(nameLabel);
		int upper = LabelMatcher.maxY(nameLabel) - (LabelMatcher.maxY(nameLabel) - nameMinY) / 2;
		int lower = nextNameLabel == null ? Integer.MAX_VALUE
			: LabelMatcher.minY(nextNameLabel) + (LabelMatcher.maxY(nextNameLabel) - LabelMatcher.minY(nextNameLabel));
		int maxX = LabelMatcher.maxX(nameLabel) + (LabelMatcher.maxX(nameLabel) - LabelMatcher.minX(nameLabel)) * 5;
		for (PPOcrV6Result r : results) {
			String text = compact(r.text());
			if (!"中国".equals(text) && !"中华人民共和国".equals(text)) {
				continue;
			}
			if (LabelMatcher.minY(r) < upper || LabelMatcher.minY(r) >= lower
				|| LabelMatcher.minX(r) > maxX) {
				continue;
			}
			return LabelMatcher.toParsedField(LabeledMatch.of(text, r), FieldSource.PATTERN);
		}
		return ParsedField.missing();
	}

	/**
	 * 出生日期兜底：用本栏姓名和下一栏姓名的中线作为下界，保留明显倾斜的右列日期。
	 */
	private static ParsedField parsePersonDate(List<PPOcrV6Result> results,
										PPOcrV6Result nameLabel, PPOcrV6Result nextNameLabel) {
		int upper = LabelMatcher.minY(nameLabel);
		int lower = nextNameLabel == null ? Integer.MAX_VALUE
			: (LabelMatcher.minY(nameLabel) + LabelMatcher.minY(nextNameLabel)) / 2;
		int nameX = LabelMatcher.minX(nameLabel);
		for (PPOcrV6Result r : results) {
			String text = r.text();
			if (text == null || !text.startsWith("出生日期")) {
				continue;
			}
			int y = LabelMatcher.minY(r);
			if (y < upper || y >= lower || LabelMatcher.minX(r) <= nameX + 50) {
				continue;
			}
			String date = extractDate(text);
			if (date != null) {
				return LabelMatcher.toParsedField(LabeledMatch.of(date, r), FieldSource.LABEL, compact(date));
			}
		}
		return ParsedField.missing();
	}

	/**
	 * 在指定人员栏内解析一个字段。标签和候选值都必须位于该栏 y 范围内。
	 */
	private static ParsedField parseRegionField(List<PPOcrV6Result> results, PPOcrV6Result nameLabel,
										  int minY, int maxY, String label, Pattern valuePattern) {
		PPOcrV6Result nearestLabel = null;
		int nearestDistance = Integer.MAX_VALUE;
		for (PPOcrV6Result r : results) {
			String text = r.text();
			if (text == null || text.isEmpty() || LabelMatcher.minY(r) < minY || LabelMatcher.minY(r) >= maxY) {
				continue;
			}
			if (!text.equals(label) && !text.startsWith(label)) {
				continue;
			}
			// 姓名 / 性别 / 出生日期位于右列；姓名值在姓名标签右侧，
			// 不能再套用“姓名与国籍同属左列”的限制，否则第二栏姓名会被漏掉。
			boolean rightColumn = label.equals("出生日期") || label.equals("性别");
			if (rightColumn && LabelMatcher.minX(r) <= LabelMatcher.minX(nameLabel) + 50) {
				continue;
			}
			if (!rightColumn && LabelMatcher.minX(r) > LabelMatcher.minX(nameLabel) + 50) {
				continue;
			}
			int distance = Math.abs(LabelMatcher.minY(r) - LabelMatcher.minY(nameLabel));
			if (distance < nearestDistance) {
				nearestDistance = distance;
				nearestLabel = r;
			}
		}
		if (nearestLabel == null && "性别".equals(label)) {
			// 性别值可能与标签框左右交叠，不能强制要求值框整体位于标签右侧。
			return parseGenderInPersonRow(results, nameLabel, minY, maxY);
		}
		if (nearestLabel == null && "国籍".equals(label)) {
			return ParsedField.missing();
		}
		if (nearestLabel == null) {
			return ParsedField.missing();
		}
		LabeledMatch match = matchPersonValue(results, nearestLabel, label, minY, maxY, valuePattern);
		if ("性别".equals(label)) {
			// 标签在位、但按"标签右侧取值"取不到性别值时，同样走本栏兜底：
			// 证件倾斜会让值框起点落在标签框内部（"性别"框 759~831 与"女"框 809~931 左右交叠），
			// 此时值框被"必须位于标签右侧"的规则滤掉 ⇒ 性别恒为 null。
			String gender = match.hasValue() ? extract(valuePattern, match.value()) : null;
			if (gender == null || gender.isEmpty()) {
				return parseGenderInPersonRow(results, nameLabel, minY, maxY);
			}
			return LabelMatcher.toParsedField(match, FieldSource.LABEL, gender);
		}
		if (!match.hasValue()) {
			return ParsedField.missing();
		}
		String value = valuePattern == null ? compact(match.value()) : extract(valuePattern, match.value());
		if (value == null || value.isEmpty()) {
			return ParsedField.missing();
		}
		return LabelMatcher.toParsedField(match, FieldSource.LABEL, value);
	}

	/**
	 * 人员栏按“最近的下一标签”截断候选范围：姓名遇到性别、性别遇到下一行标签即停止，
	 * 不再因另一栏的性别框离本栏更近而串值。
	 */
	private static LabeledMatch matchPersonValue(List<PPOcrV6Result> results, PPOcrV6Result labelBox,
											  String label, int minY, int maxY, Pattern valuePattern) {
		String merged = mergedValue(labelBox, label);
		if (merged != null) {
			return LabeledMatch.of(merged, labelBox);
		}
		int labelMinY = LabelMatcher.minY(labelBox);
		int labelMaxY = LabelMatcher.maxY(labelBox);
		int labelMaxX = LabelMatcher.maxX(labelBox);
		int labelCenterY = (labelMinY + labelMaxY) / 2;
		int nextLabelX = Integer.MAX_VALUE;
		for (PPOcrV6Result r : results) {
			String text = compact(r.text());
			if (!isKnownLabel(text) || LabelMatcher.minY(r) < minY || LabelMatcher.minY(r) >= maxY) {
				continue;
			}
			// 证件拍摄存在倾斜：姓名标签 y 下沿可能比同行性别标签低数像素。
			// 这里只利用水平位置截断，不按 y 下沿误删同排标签。
			if (LabelMatcher.minX(r) > labelMaxX && Math.abs(
				(LabelMatcher.minY(r) + LabelMatcher.maxY(r)) / 2 - labelCenterY) <= labelMaxY - labelMinY) {
				nextLabelX = Math.min(nextLabelX, LabelMatcher.minX(r));
			}
		}
		PPOcrV6Result best = null;
		int bestScore = Integer.MAX_VALUE;
		for (PPOcrV6Result r : results) {
			if (r == labelBox || LabelMatcher.minY(r) < minY || LabelMatcher.minY(r) >= maxY) {
				continue;
			}
			String text = r.text();
			if (text == null || text.isEmpty() || isKnownLabel(text)) {
				continue;
			}
			if (LabelMatcher.maxY(r) < labelMinY || LabelMatcher.minY(r) > labelMaxY) {
				continue;
			}
			int x0 = LabelMatcher.minX(r);
			if (x0 <= labelMaxX - 10 || x0 >= nextLabelX) {
				continue;
			}
			int dx = x0 - labelMaxX;
			int dy = Math.abs((LabelMatcher.minY(r) + LabelMatcher.maxY(r)) / 2 - labelCenterY);
			int score = dx * 10 + dy;
			if (score < bestScore) {
				bestScore = score;
				best = r;
			}
		}
		if (best != null) {
			return LabeledMatch.of(best.text(), best);
		}
		// 宽松规则（仅当严格规则一无所获时）：倾斜会让值框起点落进标签框内部（交叠 >10px），
		// 此时不能再用几何一刀切 —— 改为「文本能通过本字段正则」才收，避免把左列标签当值。
		for (PPOcrV6Result r : results) {
			if (r == labelBox || LabelMatcher.minY(r) < minY || LabelMatcher.minY(r) >= maxY) {
				continue;
			}
			String text = r.text();
			if (text == null || text.isEmpty() || isKnownLabel(text)) {
				continue;
			}
			if (LabelMatcher.maxY(r) < labelMinY || LabelMatcher.minY(r) > labelMaxY) {
				continue;
			}
			int x0 = LabelMatcher.minX(r);
			if (x0 >= nextLabelX) {
				continue;
			}
			String value = valuePattern == null ? compact(text) : extract(valuePattern, text);
			if (value == null || value.isEmpty()) {
				continue;
			}
			// 姓名（无正则）时排除证件号/日期形态，避免把同栏其它字段当姓名
			if (valuePattern == null
				&& (ID_NUMBER_PATTERN.matcher(value).matches() || extractDate(value) != null)) {
				continue;
			}
			int dx2 = Math.abs(x0 - labelMaxX);
			int dy2 = Math.abs((LabelMatcher.minY(r) + LabelMatcher.maxY(r)) / 2 - labelCenterY);
			int score2 = dx2 * 10 + dy2;
			if (score2 < bestScore) {
				bestScore = score2;
				best = r;
			}
		}
		return best == null ? LabeledMatch.textOnly(null) : LabeledMatch.of(best.text(), best);
	}

	private static String mergedValue(PPOcrV6Result labelBox, String label) {
		String text = labelBox.text();
		if (text == null || !text.startsWith(label) || text.length() <= label.length()) {
			return null;
		}
		String merged = text.substring(label.length());
		return LABEL_PUNCT_PATTERN.matcher(merged).matches() ? null : stripLabelPunct(merged);
	}

	/**
	 * 从标签合并框剥值；没有合并值时取标签右侧最近的非标签框。
	 */
	private static LabeledMatch matchRight(List<PPOcrV6Result> results, PPOcrV6Result labelBox,
									String label, boolean excludeLeft) {
		return matchRight(results, labelBox, label, excludeLeft, Integer.MIN_VALUE, Integer.MAX_VALUE, false);
	}

	private static LabeledMatch matchRight(List<PPOcrV6Result> results, PPOcrV6Result labelBox,
									String label, boolean excludeLeft, int minY, int maxY) {
		return matchRight(results, labelBox, label, excludeLeft, minY, maxY, false);
	}

	private static LabeledMatch matchRight(List<PPOcrV6Result> results, PPOcrV6Result labelBox,
									String label, boolean excludeLeft, int minY, int maxY,
									boolean nearestCenter) {
		String text = labelBox.text();
		if (text != null && text.startsWith(label) && text.length() > label.length()) {
			String merged = text.substring(label.length());
			if (!LABEL_PUNCT_PATTERN.matcher(merged).matches()) {
				return LabeledMatch.of(stripLabelPunct(merged), labelBox);
			}
		}
		int labelMinY = LabelMatcher.minY(labelBox);
		int labelMaxY = LabelMatcher.maxY(labelBox);
		int labelCenterX = (LabelMatcher.minX(labelBox) + LabelMatcher.maxX(labelBox)) / 2;
		int labelMaxX = LabelMatcher.maxX(labelBox);
		PPOcrV6Result best = null;
		int bestScore = Integer.MAX_VALUE;
		for (PPOcrV6Result r : results) {
			if (r == labelBox || LabelMatcher.minY(r) < minY || LabelMatcher.minY(r) >= maxY) {
				continue;
			}
			String candidate = r.text();
			if (candidate == null || candidate.isEmpty() || isKnownLabel(candidate)) {
				continue;
			}
			int x0 = LabelMatcher.minX(r);
			if (excludeLeft && x0 <= labelMaxX - 10) {
				continue;
			}
			if (LabelMatcher.maxY(r) < labelMinY || LabelMatcher.minY(r) > labelMaxY) {
				continue;
			}
			int dx = nearestCenter
				? Math.abs((x0 + LabelMatcher.maxX(r)) / 2 - labelCenterX)
				: Math.abs(x0 - labelMaxX);
			int dy = Math.abs((LabelMatcher.minY(r) + LabelMatcher.maxY(r)) / 2
				- (labelMinY + labelMaxY) / 2);
			int score = dx * 10 + dy;
			if (score < bestScore) {
				bestScore = score;
				best = r;
			}
		}
		return best == null ? LabeledMatch.textOnly(null) : LabeledMatch.of(best.text(), best);
	}

	private static List<PPOcrV6Result> findLabelBoxes(List<PPOcrV6Result> results, String label) {
		List<PPOcrV6Result> found = new ArrayList<>();
		for (PPOcrV6Result r : results) {
			String text = r.text();
			if (text != null && (text.equals(label) || text.startsWith(label))) {
				found.add(r);
			}
		}
		if (!found.isEmpty()) {
			return found;
		}
		PPOcrV6Result fuzzy = LabelMatcher.findLabelBox(results, label);
		if (fuzzy != null) {
			found.add(fuzzy);
		}
		return found;
	}

	private static String extractCertificateNo(String text) {
		if (text == null) {
			return null;
		}
		Matcher matcher = CERTIFICATE_NO_PATTERN.matcher(text);
		return matcher.find() ? compact(matcher.group()) : null;
	}

	private static String extractDate(String text) {
		return extract(DATE_PATTERN, text);
	}

	private static String extract(Pattern pattern, String text) {
		if (text == null) {
			return null;
		}
		Matcher matcher = pattern.matcher(text);
		return matcher.find() ? matcher.group() : null;
	}

	private static String compact(String text) {
		return text == null ? null : WHITESPACE_PATTERN.matcher(text).replaceAll("");
	}

	private static String stripLabelPunct(String text) {
		return LABEL_PUNCT_PATTERN.matcher(text).replaceFirst("");
	}

	private static boolean isKnownLabel(String text) {
		String value = compact(text);
		for (String label : KNOWN_LABELS) {
			if (value.startsWith(label)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * 备注合并框剥出的候选值是否可信：排除印章碎字、其它已知标签与纯标点。
	 * 仅有中文/字母/数字且不含印章关键词时才当作备注值。
	 */
	private static boolean isPlausibleRemark(String merged) {
		String value = compact(merged);
		if (value == null || value.isEmpty() || isKnownLabel(value)) {
			return false;
		}
		// 印章常见 OCR 碎片：省/市/民/政/厅/局/章/专用等单独或短组合出现
		if (value.matches("[省市民族政厅局章专用印登机]+")) {
			return false;
		}
		// 至少要有一个中文/字母/数字实义字符
		return value.matches(".*[\\u4e00-\\u9fa5A-Za-z0-9].*");
	}

	private static void applyPerson(MarriageCertificateResult r, String prefix, ParsedPerson parsed) {
		apply(r, prefix + ".name", parsed.name);
		apply(r, prefix + ".gender", parsed.gender);
		apply(r, prefix + ".nationality", parsed.nationality);
		apply(r, prefix + ".birthDate", parsed.birthDate);
		apply(r, prefix + ".idNumber", parsed.idNumber);
		putConfidence(r, prefix + ".name", parsed.name, null);
		putConfidence(r, prefix + ".gender", parsed.gender, null);
		putConfidence(r, prefix + ".nationality", parsed.nationality, null);
		putConfidence(r, prefix + ".birthDate", parsed.birthDate, null);
		ValidationResult validation = Validations.validateIdCard(parsed.idNumber.value());
		if (validation.mismatched()) {
			log.warn("结婚证解析：{}；建议核对号码并换更高档位模型重试", validation.message());
		}
		putConfidence(r, prefix + ".idNumber", parsed.idNumber, validation);
	}

	private static void apply(MarriageCertificateResult r, String field, ParsedField parsed) {
		if (parsed != null && parsed.hasValue()) {
			LabelMatcher.applyFieldBox(r, field, parsed);
		}
	}

	private static void putConfidence(MarriageCertificateResult r, String field,
								  ParsedField parsed, ValidationResult validation) {
		r.putFieldConfidence(FieldConfidence.of(field, parsed, validation));
	}

	private static void markExpectedFields(MarriageCertificateResult r) {
		markMissing(r, "holderName", r.getHolderName());
		markMissing(r, "registrationDate", r.getRegistrationDate());
		markMissing(r, "certificateNo", r.getCertificateNo());
		if (r.getHolder() == null) {
			r.markNeedsReview("结婚证下方第一栏人员信息未识别到");
		} else {
			markMissing(r, "holder.name", r.getHolder().getName());
			markMissing(r, "holder.idNumber", r.getHolder().getIdNumber());
		}
		if (r.getSpouse() == null) {
			r.markNeedsReview("结婚证下方第二栏人员信息未识别到");
		} else {
			markMissing(r, "spouse.name", r.getSpouse().getName());
			markMissing(r, "spouse.idNumber", r.getSpouse().getIdNumber());
		}
	}

	private static void markMissing(MarriageCertificateResult r, String field, String value) {
		if (value == null || value.isEmpty()) {
			r.markNeedsReview("结婚证应有 " + field + " 字段，但未识别到");
		}
	}

	private static final class ParsedPerson {
		private final MarriagePerson person;
		private final ParsedField name;
		private final ParsedField gender;
		private final ParsedField nationality;
		private final ParsedField birthDate;
		private final ParsedField idNumber;

		private ParsedPerson(MarriagePerson person, ParsedField name, ParsedField gender,
							 ParsedField nationality, ParsedField birthDate, ParsedField idNumber) {
			this.person = person;
			this.name = name;
			this.gender = gender;
			this.nationality = nationality;
			this.birthDate = birthDate;
			this.idNumber = idNumber;
		}
	}
}