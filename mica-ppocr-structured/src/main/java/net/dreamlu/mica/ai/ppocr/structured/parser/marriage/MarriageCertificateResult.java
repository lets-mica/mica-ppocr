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

import lombok.Data;
import lombok.EqualsAndHashCode;
import net.dreamlu.mica.ai.ppocr.structured.parser.core.BaseStructuredResult;

import java.time.LocalDate;

/**
 * 中国结婚证 OCR 结构化解析结果。
 *
 * <p>{@link #holderName} 是顶部“持证人”字段；{@link #holder} 与 {@link #spouse}
 * 分别是下方第一栏和第二栏人员信息。三者独立保存，避免重复标签之间互相串值。
 *
 * <p>字段定位框登记在父类的 {@code fieldBoxes} 中；双方字段使用
 * {@code holder.name}、{@code spouse.idNumber} 等带人员前缀的 key。
 *
 * <p><b>类型化日期字段</b>：{@code registrationDateValue} 是 {@link #registrationDate} 的
 * {@link LocalDate} 形态；双方人员的出生日期见 {@code MarriagePerson.getBirthDateValue()}。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class MarriageCertificateResult extends BaseStructuredResult {

	/**
	 * 结婚证字号，含地域及“结字”前缀，例如“赣玉结字010901616”。
	 */
	private String certificateNo;
	/**
	 * 登记日期，保留证件原文格式（仅去除 OCR 空白）。
	 */
	private String registrationDate;
	/**
	 * 登记日期（类型化）：由 {@link #registrationDate} 解析而来，解析不出时为 {@code null}
	 */
	private LocalDate registrationDateValue;
	/**
	 * 备注；未填写或未识别到时为 null。
	 */
	private String remark;
	/**
	 * 顶部“持证人”姓名。
	 */
	private String holderName;
	/**
	 * 下方第一栏人员信息。
	 */
	private MarriagePerson holder;
	/**
	 * 下方第二栏人员信息。
	 */
	private MarriagePerson spouse;
}
