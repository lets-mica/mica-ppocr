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

package net.dreamlu.mica.ai.ppocr.solon;

import net.dreamlu.mica.ai.ppocr.engine.PPOcrV6Engine;
import net.dreamlu.mica.ai.ppocr.engine.PPOcrV6Result;
import net.dreamlu.mica.ai.ppocr.postprocessor.DbDetParams;
import net.dreamlu.mica.ai.ppocr.structured.parser.bankcard.BankCardParser;
import net.dreamlu.mica.ai.ppocr.structured.parser.business.BusinessLicenseParser;
import net.dreamlu.mica.ai.ppocr.structured.parser.core.BaseStructuredParser;
import net.dreamlu.mica.ai.ppocr.structured.parser.driver.DriverLicenseParser;
import net.dreamlu.mica.ai.ppocr.structured.parser.generic.OcrFieldSchema;
import net.dreamlu.mica.ai.ppocr.structured.parser.generic.OcrStructuredParser;
import net.dreamlu.mica.ai.ppocr.structured.parser.household.HouseholdRegisterParser;
import net.dreamlu.mica.ai.ppocr.structured.parser.idcard.IdCardParser;
import net.dreamlu.mica.ai.ppocr.structured.parser.invoice.InvoiceParser;
import net.dreamlu.mica.ai.ppocr.structured.parser.marriage.MarriageCertificateParser;
import net.dreamlu.mica.ai.ppocr.structured.parser.pdd.PddLuckyBagParser;
import net.dreamlu.mica.ai.ppocr.structured.parser.taxi.TaxiReceiptParser;
import net.dreamlu.mica.ai.ppocr.structured.parser.train.TrainTicketParser;
import net.dreamlu.mica.ai.ppocr.structured.parser.vehicle.VehicleLicenseParser;
import net.dreamlu.mica.ai.ppocr.utils.CollUtil;
import org.noear.solon.core.AppContext;

import java.io.File;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * PP-OCR 结构化识别模板。
 *
 * <p>持有 {@link PPOcrV6Engine} 与若干 {@link BaseStructuredParser} 实现，对外提供：
 * <ul>
 *   <li>{@link #run(String)} / {@link #run(File)} / {@link #run(Path)} / {@link #run(byte[])} /
 *       {@link #run(InputStream)} —— 纯 OCR 识别，返回散落文字框列表；
 *       每个 {@code run} 还配套一个 {@code (..., DbDetParams)} 重载，
 *       用于按调用临时覆盖 DB 后处理参数（见 {@link DbDetParams}）；</li>
 *   <li>{@link #vehicleLicense()} / {@link #idCard()} / {@link #bankCard()} /
 *       {@link #driverLicense()} / {@link #businessLicense()} / {@link #invoice()} /
 *       {@link #trainTicket()} / {@link #taxiReceipt()} / {@link #householdRegister()} /
 *       {@link #marriageCertificate()} / {@link #pddLuckyBag()} ——
 *       获取 11 类内置解析器，每个解析器已绑定 engine，自带 10 个 {@code parse(...)} 重载
 *       （5 种入参 × 带/不带 {@link DbDetParams}）；</li>
 *   <li>{@link #get(Class)} —— 通用查表入口，自定义解析器或不想加 getter 时使用。</li>
 * </ul>
 *
 * <p>解析器采用<b>懒加载</b>：按<b>声明类型</b>从 {@link AppContext} 取 bean，
 * 不在构造期建立「运行时类 → 实例」索引。
 *
 * <p>典型用法（Solon 上传）：
 * <pre>
 * &#64;Autowired
 * private PPOcrTemplate ppocr;
 *
 * &#64;PostMapping("/vehicle")
 * public VehicleLicenseResult recognize(&#64;RequestParam("file") MultipartFile file) throws IOException {
 *     return ppocr.vehicleLicense().parse(file.getBytes());
 * }
 *
 * // 自定义解析器或不想加 getter 的场景
 * MyCustomResult r = ppocr.get(MyCustomParser.class).parse(bytes);
 * </pre>
 *
 * <p>本类不接管 {@link PPOcrV6Engine} 的生命周期：
 * Solon 场景下由容器管理 engine 的关闭；非 Solon 场景由调用方自行关闭 engine。
 */
public final class PPOcrTemplate {
	private final AppContext appContext;
	private final PPOcrV6Engine engine;
	private final Map<Class<?>, BaseStructuredParser<?>> parsers;

	/**
	 * 构造模板，传入已初始化的推理引擎与 Solon {@link AppContext}。
	 *
	 * <p>解析器采用懒加载：构造时不立即通过 {@link AppContext#getBeansOfType} 收集。
	 * 原因是 Solon 4.x 下 {@link PPOcrTemplate} 的 {@code @Bean} 方法与各解析器
	 * {@code @Bean} 方法同属一个 {@code @Configuration} 时，构造期容器内 {@code BeanWrap}
	 * 注册顺序未确定，{@code getBeansOfType} 返回的结果非确定（实测在
	 * {@code mica-ppocr-solon-plugin} 集成测试中数量在 1~9 之间波动）。
	 *
	 * <p>改为在每次 {@link #get(Class)} 调用时再 {@code getBean(...)}，此时容器已启动完毕，
	 * 各解析器必定已注册。同时缓存结果以避免重复查找。
	 *
	 * @param appContext AppContext（不为 null）
	 * @param engine     PP-OCRv6 推理引擎（不为 null）
	 * @throws IllegalArgumentException 任一参数为 null
	 */
	public PPOcrTemplate(AppContext appContext, PPOcrV6Engine engine) {
		this.appContext = Objects.requireNonNull(appContext, "AppContext must not be null");
		this.engine = Objects.requireNonNull(engine, "PPOcrV6Engine must not be null");
		this.parsers = new ConcurrentHashMap<>();
	}

	// ==================================================================
	// 纯 OCR（非结构化）：返回散落文字框列表
	// ==================================================================

	/**
	 * 纯 OCR 识别：检测 → 排序 → 裁剪 → 识别。
	 *
	 * @param imagePath 图片路径
	 * @return 识别结果列表（按阅读顺序排列）
	 */
	public List<PPOcrV6Result> run(String imagePath) {
		if (imagePath == null || imagePath.isEmpty()) {
			throw new IllegalArgumentException("imagePath must not be empty");
		}
		return run(CollUtil.pathOf(imagePath));
	}

	/**
	 * 纯 OCR 识别：检测 → 排序 → 裁剪 → 识别。
	 *
	 * @param imageFile 图片文件
	 * @return 识别结果列表（按阅读顺序排列）
	 */
	public List<PPOcrV6Result> run(File imageFile) {
		if (imageFile == null) {
			throw new IllegalArgumentException("imageFile must not be null");
		}
		return run(imageFile.toPath());
	}

	/**
	 * 纯 OCR 识别：检测 → 排序 → 裁剪 → 识别。
	 *
	 * <p>兼容非默认文件系统（如 ZIP / JIMFS / 内存 FS）：优先走 native 文件读取，
	 * 不支持的 FileSystem 自动退回 {@code Files.readAllBytes}。
	 *
	 * @param imagePath 图片路径
	 * @return 识别结果列表（按阅读顺序排列）
	 * @throws UncheckedIOException 读取字节时发生 IO 异常
	 */
	public List<PPOcrV6Result> run(Path imagePath) {
		return engine.run(imagePath);
	}

	/**
	 * 纯 OCR 识别：检测 → 排序 → 裁剪 → 识别。
	 *
	 * <p>PDF 解析失败时由 engine 内部包为 {@link java.io.UncheckedIOException} 抛出。
	 *
	 * @param imgBytes 图片或 PDF 字节
	 * @return 识别结果列表（按阅读顺序排列，PDF 多页平铺）
	 */
	public List<PPOcrV6Result> run(byte[] imgBytes) {
		return engine.run(imgBytes);
	}

	/**
	 * 纯 OCR 识别：检测 → 排序 → 裁剪 → 识别。
	 *
	 * <p>内部读取全部流为 byte[] 后调用 {@code engine.run(byte[])}。
	 * 流由调用方负责关闭（{@code CollUtil.readAllBytes(InputStream)} 会读到 EOF 但不 close）。
	 *
	 * <p>流读取失败时包为 {@link java.io.UncheckedIOException} 抛出。
	 *
	 * @param in 图片或 PDF 输入流
	 * @return 识别结果列表（按阅读顺序排列，PDF 多页平铺）
	 */
	public List<PPOcrV6Result> run(InputStream in) {
		if (in == null) {
			throw new IllegalArgumentException("InputStream must not be null");
		}
		try {
			return engine.run(CollUtil.readAllBytes(in));
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	/**
	 * 纯 OCR 识别（按调用覆盖 DB 参数）：检测 → 排序 → 裁剪 → 识别。
	 *
	 * <p>{@code detParams} 为 {@code null} 时使用引擎默认参数；非 null 时本次调用临时构造后处理，
	 * 不修改引擎共享状态，线程安全。详见 {@link PPOcrV6Engine#run(String, DbDetParams)}。
	 *
	 * @param imagePath 图片或 PDF 路径
	 * @param detParams DB 参数；{@code null} 表示使用引擎默认
	 * @return 识别结果列表（按阅读顺序排列）
	 */
	public List<PPOcrV6Result> run(String imagePath, DbDetParams detParams) {
		if (imagePath == null || imagePath.isEmpty()) {
			throw new IllegalArgumentException("imagePath must not be empty");
		}
		return run(CollUtil.pathOf(imagePath), detParams);
	}

	/**
	 * 纯 OCR 识别（按调用覆盖 DB 参数）：检测 → 排序 → 裁剪 → 识别。
	 *
	 * @param imageFile 图片或 PDF 文件
	 * @param detParams DB 参数；{@code null} 表示使用引擎默认
	 * @return 识别结果列表（按阅读顺序排列）
	 */
	public List<PPOcrV6Result> run(File imageFile, DbDetParams detParams) {
		if (imageFile == null) {
			throw new IllegalArgumentException("imageFile must not be null");
		}
		return run(imageFile.toPath(), detParams);
	}

	/**
	 * 纯 OCR 识别（按调用覆盖 DB 参数）：检测 → 排序 → 裁剪 → 识别。
	 *
	 * <p>兼容非默认文件系统（如 ZIP / JIMFS / 内存 FS）：优先走 native 文件读取，
	 * 不支持的 FileSystem 自动退回 {@code Files.readAllBytes}。
	 *
	 * @param imagePath 图片或 PDF 路径
	 * @param detParams DB 参数；{@code null} 表示使用引擎默认
	 * @return 识别结果列表（按阅读顺序排列）
	 * @throws UncheckedIOException 读取字节时发生 IO 异常
	 */
	public List<PPOcrV6Result> run(Path imagePath, DbDetParams detParams) {
		return engine.run(imagePath, detParams);
	}

	/**
	 * 纯 OCR 识别（按调用覆盖 DB 参数）：检测 → 排序 → 裁剪 → 识别。
	 *
	 * <p>PDF 解析失败时由 engine 内部包为 {@link java.io.UncheckedIOException} 抛出。
	 *
	 * @param imgBytes  图片或 PDF 字节
	 * @param detParams DB 参数；{@code null} 表示使用引擎默认
	 * @return 识别结果列表（按阅读顺序排列，PDF 多页平铺）
	 */
	public List<PPOcrV6Result> run(byte[] imgBytes, DbDetParams detParams) {
		return engine.run(imgBytes, detParams);
	}

	/**
	 * 纯 OCR 识别（按调用覆盖 DB 参数）：检测 → 排序 → 裁剪 → 识别。
	 *
	 * <p>内部读取全部流为 byte[] 后调用 {@code engine.run(byte[], DbDetParams)}。
	 * 流由调用方负责关闭（{@code CollUtil.readAllBytes(InputStream)} 会读到 EOF 但不 close）。
	 *
	 * <p>流读取失败时包为 {@link java.io.UncheckedIOException} 抛出。
	 *
	 * @param in        图片或 PDF 输入流
	 * @param detParams DB 参数；{@code null} 表示使用引擎默认
	 * @return 识别结果列表（按阅读顺序排列，PDF 多页平铺）
	 */
	public List<PPOcrV6Result> run(InputStream in, DbDetParams detParams) {
		if (in == null) {
			throw new IllegalArgumentException("InputStream must not be null");
		}
		try {
			return engine.run(CollUtil.readAllBytes(in), detParams);
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	// ==================================================================
	// 结构化解析器：每个解析器自带 5 种入参的 parse(...) 重载
	// ==================================================================

	/**
	 * 通用查表入口：按 {@code Class} 取出已注册的解析器。
	 *
	 * <p>采用懒加载策略：首次访问时通过 {@link AppContext#getBean(Class)} 实时查找并缓存，
	 * 避免在构造期通过 {@link AppContext#getBeansOfType} 收集子类的竞态问题（详见构造器 javadoc）。
	 *
	 * <p>类型不匹配时直接抛 {@link ClassCastException}（由 {@link Class#cast(Object)} 触发）；
	 * 未注册时抛 {@link IllegalArgumentException}。
	 *
	 * @param type 解析器类型（不为 null）
	 * @param <T>  解析器类型参数
	 * @return 已绑定的解析器实例
	 * @throws IllegalArgumentException 未注册该类型
	 */
	public <T extends BaseStructuredParser<?>> T get(Class<T> type) {
		if (type == null) {
			throw new IllegalArgumentException("type must not be null");
		}
		BaseStructuredParser<?> structuredParser = this.parsers.get(type);
		if (structuredParser != null) {
			return type.cast(structuredParser);
		}
		BaseStructuredParser<?> parser = this.parsers.get(type);
		if (parser == null) {
			parser = this.appContext.getBean(type);
			if (parser == null) {
				// AppContext#getBean 在未注册时也会返回 null，此处统一包装成 IAE
				throw new IllegalArgumentException("No parser registered: " + type.getName());
			} else {
				// 缓存以避免重复查找；并发场景下用 putIfAbsent 避免覆盖并发结果
				this.parsers.putIfAbsent(type, parser);
			}
		}
		return type.cast(parser);
	}

	/**
	 * 获取行驶证结构化解析器。
	 *
	 * @return 行驶证解析器实例（已绑定当前 engine）
	 */
	public VehicleLicenseParser vehicleLicense() {
		return get(VehicleLicenseParser.class);
	}

	/**
	 * 获取身份证结构化解析器（正反面自动判定）。
	 *
	 * @return 身份证解析器实例（已绑定当前 engine）
	 */
	public IdCardParser idCard() {
		return get(IdCardParser.class);
	}

	/**
	 * 获取银行卡结构化解析器。
	 *
	 * @return 银行卡解析器实例（已绑定当前 engine）
	 */
	public BankCardParser bankCard() {
		return get(BankCardParser.class);
	}

	/**
	 * 获取驾驶证结构化解析器。
	 *
	 * @return 驾驶证解析器实例（已绑定当前 engine）
	 */
	public DriverLicenseParser driverLicense() {
		return get(DriverLicenseParser.class);
	}

	/**
	 * 获取营业执照结构化解析器。
	 *
	 * @return 营业执照解析器实例（已绑定当前 engine）
	 */
	public BusinessLicenseParser businessLicense() {
		return get(BusinessLicenseParser.class);
	}

	/**
	 * 获取增值税发票结构化解析器。
	 *
	 * @return 发票解析器实例（已绑定当前 engine）
	 */
	public InvoiceParser invoice() {
		return get(InvoiceParser.class);
	}

	/**
	 * 获取火车票结构化解析器。
	 *
	 * @return 火车票解析器实例（已绑定当前 engine）
	 */
	public TrainTicketParser trainTicket() {
		return get(TrainTicketParser.class);
	}

	/**
	 * 获取出租车票结构化解析器。
	 *
	 * @return 出租车票解析器实例（已绑定当前 engine）
	 */
	public TaxiReceiptParser taxiReceipt() {
		return get(TaxiReceiptParser.class);
	}

	/**
	 * 获取户口本结构化解析器。
	 *
	 * @return 户口本解析器实例（已绑定当前 engine）
	 */
	public HouseholdRegisterParser householdRegister() {
		return get(HouseholdRegisterParser.class);
	}

	/**
	 * 获取结婚证结构化解析器。
	 *
	 * @return 结婚证解析器实例（已绑定当前 engine）
	 */
	public MarriageCertificateParser marriageCertificate() {
		return get(MarriageCertificateParser.class);
	}

	/**
	 * 获取拼多多福袋结构化解析器。
	 *
	 * @return 拼多多福袋解析器实例（已绑定当前 engine）
	 */
	public PddLuckyBagParser pddLuckyBag() {
		return get(PddLuckyBagParser.class);
	}

	/**
	 * 创建通用结构化解析器（声明式 schema 入口）。
	 *
	 * <p>用于新增单据类型：写一份 {@link OcrFieldSchema} 描述"字段名 → 标签 / 正则 /
	 * 校验规则"即可抽取字段，无需再实现一个解析器类。存量 11 个强类型解析器不受影响，
	 * 两者并行存在。
	 *
	 * @param schema 字段声明，不可为 null
	 * @return 通用解析器实例（已绑定当前 engine）
	 * @throws IllegalArgumentException schema 为 null
	 */
	public OcrStructuredParser generic(OcrFieldSchema schema) {
		if (schema == null) {
			throw new IllegalArgumentException("schema must not be null");
		}
		return new OcrStructuredParser(engine, schema);
	}
}
