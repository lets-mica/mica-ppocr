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

import net.dreamlu.mica.ai.ppocr.engine.PPOcrV6Engine;
import net.dreamlu.mica.ai.ppocr.structured.parser.core.BaseTest;

/**
 * 结婚证结构化解析调试入口。
 *
 * <p>在 mica-ppocr 目录运行本 main，将输出 OCR 框、结构化字段与可视化图片。
 */
public class MarriageCertificateMain extends BaseTest<MarriageCertificateParser, MarriageCertificateResult> {

	private static final String IMAGE_PATH = "mica-ppocr/test_images/marriage/marriage-synthetic.png";
	private static final String VIS_PATH = "mica-ppocr/test_images/marriage/vis.png";

	public static void main(String[] args) {
		new MarriageCertificateMain().demo(IMAGE_PATH, VIS_PATH);
	}

	@Override
	protected MarriageCertificateParser newParser(PPOcrV6Engine engine) {
		return new MarriageCertificateParser(engine);
	}

	@Override
	protected void printResult(MarriageCertificateResult r) {
		System.out.println("certificateNo:    " + r.getCertificateNo());
		System.out.println("registrationDate: " + r.getRegistrationDate());
		System.out.println("remark:           " + r.getRemark());
		System.out.println("holderName:       " + r.getHolderName());
		printPerson("holder", r.getHolder());
		printPerson("spouse", r.getSpouse());
		System.out.println("needsReview:      " + r.isNeedsReview());
		System.out.println("reviewReasons:    " + r.getReviewReasons());
	}

	private static void printPerson(String prefix, MarriagePerson p) {
		if (p == null) {
			System.out.println(prefix + ": null");
			return;
		}
		System.out.println(prefix + ".name:         " + p.getName());
		System.out.println(prefix + ".gender:       " + p.getGender());
		System.out.println(prefix + ".nationality:  " + p.getNationality());
		System.out.println(prefix + ".birthDate:    " + p.getBirthDate());
		System.out.println(prefix + ".idNumber:     " + p.getIdNumber());
	}
}
