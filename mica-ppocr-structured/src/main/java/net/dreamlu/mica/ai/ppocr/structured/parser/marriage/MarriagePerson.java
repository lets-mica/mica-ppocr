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

import java.time.LocalDate;

/**
 * 结婚证中的一方人员信息。
 *
 * <p>结婚证上下两栏使用相同的字段标签，因此每个人的信息独立保存，
 * 不根据上下位置推断丈夫或妻子身份。
 *
 * <p><b>类型化日期字段</b>：{@code birthDateValue} 是 {@link #birthDate} 的
 * {@link LocalDate} 形态，解析不出时为 {@code null}。
 */
@Data
public class MarriagePerson {

	/**
	 * 姓名。
	 */
	private String name;
	/**
	 * 性别：男 / 女。
	 */
	private String gender;
	/**
	 * 国籍。
	 */
	private String nationality;
	/**
	 * 出生日期，保留证件原文格式（仅去除 OCR 空白）。
	 */
	private String birthDate;
	/**
	 * 出生日期（类型化）：由 {@link #birthDate} 解析而来，解析不出时为 {@code null}
	 */
	private LocalDate birthDateValue;
	/**
	 * 身份证件号，支持 15 位、18 位及末位 X。
	 */
	private String idNumber;
}
