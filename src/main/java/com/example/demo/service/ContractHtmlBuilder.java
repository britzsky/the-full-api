package com.example.demo.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;

import org.jsoup.Jsoup;
import org.jsoup.helper.W3CDom;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.util.HtmlUtils;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder.FontStyle;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;

// 근로계약서 양식 HTML(templates/contract/labor_contract.html)에 조항 목록(DB)과 계약서 1건의 값을 채워 넣는 클래스
// 앱 전자계약 화면 표시에 쓰고, 서명 PDF 생성에도 같은 양식을 쓴다.
public final class ContractHtmlBuilder {

	private static final String TEMPLATE_PATH = "templates/contract/labor_contract.html";
	private static volatile String template;
	private static final String DISPATCH_DIR = "templates/contract/";
	private static final class DispatchResources {
		private static final String TEMPLATE = readTemplate(DISPATCH_DIR + "labor_contract_dispatch.html");
		private static final String CLAUSES = readTemplate(DISPATCH_DIR + "dispatch_clauses.json");
	}

	static boolean isDispatch(Map<String, Object> row) {
		return "파출".equals(row.get("member_type"));
	}

	// 임금 단위가 시급인 계약서인지 확인 (dispatch_terms JSON의 wage_unit, 직원 계약서는 시급제일 때만 저장됨)
	private static boolean isHourly(Map<String, Object> row) {
		if (row.get("dispatch_terms") == null) return false;
		JsonElement unit = JsonParser.parseString(String.valueOf(row.get("dispatch_terms"))).getAsJsonObject().get("wage_unit");
		return unit != null && "시".equals(unit.getAsString());
	}

	static String defaultDispatchClauses() {
		return DispatchResources.CLAUSES;
	}

	// 앞서 저장된 양식에서 기본 문구와 일치하는 줄만 원본 표기로 맞춘다.
	static String restoreDispatchClauseLayout(String clausesJson) {
		var clauses = JsonParser.parseString(clausesJson).getAsJsonArray();
		for (JsonElement item : clauses) {
			JsonObject clause = item.getAsJsonObject();
			String body = clause.get("body").getAsString()
					.replaceAll("(?m)^\\h*[※*]\\h*만 65세 미만 고용보험비 0\\.9% 공제\\h*\\n?", "")
					.replace("1. 근무일 / 휴일 : {{work_cycle}} {{week_work_days}}일 근무, 주휴일 매주 {{weekly_holiday}}요일",
							"1. 근무일 / 휴일 : 매주 {{week_work_days}}일{{daily_work}} 근무, 주휴일 매주 {{weekly_holiday}}요일")
					.replace("까지\n    (휴게시간 오전 {{break_am_minutes}}분, 오후 {{break_pm_minutes}}분)",
							"까지(휴게시간 {{break_minutes}})")
					.replace("1주일에 12시간 한도로 근로시간을 연장할 수 있다.",
							"1주일에 12시간 한도로 근로시간을\n    연장할 수 있다.")
					.replace("1. 임금\n    1) 시·일·월급 구분 : {{wage_unit}}급 {{base_pay}}원",
							"1. 임     금\n    1) 시     간 : {{wage_unit}} 급 : {{base_pay}}원")
					.replace("시     간 : {{wage_unit}} 급 : {{base_pay}}원",
							"{{wage_hour}}     간 : {{wage_unit}} 급 : {{base_pay}} 원")
					.replace("수당 월 {{allowance_pay1}}원", "수당 월 {{allowance_pay1}} 원")
					.replace("수당 월 {{allowance_pay2}}원", "수당 월 {{allowance_pay2}} 원")
					.replace("2) 상여금 : {{bonus}}", "2) 상 여 금 : {{bonus}}")
					.replace("{{allowance_name1}} 수당 월 {{allowance_pay1}}원, {{allowance_name2}} 수당 월 {{allowance_pay2}}원",
							"({{allowance_name1}})수당 월 {{allowance_pay1}}원, ({{allowance_name2}})수당 월 {{allowance_pay2}}원")
					.replace("2. 지급일 : {{pay_cycle}} {{pay_day}} (휴일의 경우는 전일 지급)",
							"2. 지 급 일 : {{pay_cycle}} {{pay_day}}(휴일의 경우는 전일 지급)")
					.stripTrailing();
			clause.addProperty("body", body);
		}
		return clauses.toString();
	}

	// 조항 본문에서 학교 거래처 계약서에만 넣을 줄 앞에 쓰는 표시 (ERP ContractForm.js SCHOOL_TOKEN과 같은 값)
	private static final String SCHOOL_TOKEN = "{{학교}}";

	// 학교 전용 줄 정리: 학교 계약서는 표시만 지워 일반 문구로 넣고, 그 외 거래처 계약서는 그 줄을 뺀다
	static String applySchoolLines(String clausesJson, boolean school) {
		if (!clausesJson.contains(SCHOOL_TOKEN)) return clausesJson;
		var clauses = JsonParser.parseString(clausesJson).getAsJsonArray();
		for (JsonElement item : clauses) {
			JsonObject clause = item.getAsJsonObject();
			String body = java.util.Arrays.stream(clause.get("body").getAsString().split("\n", -1))
					.filter(line -> school || !line.contains(SCHOOL_TOKEN))
					.map(line -> line.replace(SCHOOL_TOKEN, ""))
					.collect(java.util.stream.Collectors.joining("\n"));
			clause.addProperty("body", body);
		}
		return clauses.toString();
	}

	// 앱 서명칸에서 보낸 서명 이미지 형식 (PNG data URL)
	private static final java.util.regex.Pattern SIGN_IMAGE_PATTERN = java.util.regex.Pattern
			.compile("data:image/png;base64,[A-Za-z0-9+/=]+");

	// PDF 생성 라이브러리 자체 로그(폰 전용 CSS 무시·폰트 로딩 안내 등)를 콘솔(stderr)에 찍지 않음
	static {
		com.openhtmltopdf.util.XRLog.setLoggingEnabled(false);
	}

	private ContractHtmlBuilder() {
	}

	// 계약서 1건(ContractDetail·AppContractDetail 조회 결과)과 조항 목록
	// JSON(tb_contract_template.clauses)으로 양식 HTML 완성
	public static String build(Map<String, Object> row, String clausesJson) {
		boolean dispatch = isDispatch(row);
		String html = dispatch
				? DispatchResources.TEMPLATE.replace("{{clauses}}", dispatchSections(clausesJson))
				: loadTemplate().replace("{{clauses}}", clauseRows(clausesJson));
		// 시급제 직원 계약서: 제7조 임금표 자리에 시급 한 줄을 넣고, 제3조의 1개월 소정근로시간은 표시하지 않음
		if (!dispatch && isHourly(row)) {
			html = html.replace(PAY_TABLE, "<div class=\"ln\">&nbsp;&nbsp;&nbsp;시급 : {{base_pay}}원</div>")
					.replaceAll(",?\\s*1개월\\s*\\{\\{month_work_hours\\}\\}\\s*시간", "");
		}

		if (dispatch) html = html.replace("{{intro_name}}", underline(text(row.get("name")), 5));
		html = html.replace("{{name}}", text(row.get("name")));
		html = html.replace("{{rrn}}", text(row.get("rrn")));
		html = html.replace("{{address}}", text(row.get("address")));
		if (!dispatch) html = html.replace("{{contract_period}}", contractPeriod(row));

		// 제3조·제4조 시간 값 (소수점 끝 0 제거)
		for (String key : new String[] { "day_work_hours", "month_work_hours", "week_work_days", "break_hours",
				"ot_hours", "night_hours", "holiday_hours", "probation_months" }) {
			html = html.replace("{{" + key + "}}", dispatchValue(dispatch, number(row.get(key)), 2));
		}
		String startTime = text(row.get("start_time"));
		String endTime = text(row.get("end_time"));
		html = html.replace("{{start_time}}", dispatch ? dispatchClock(startTime) : startTime);
		html = html.replace("{{end_time}}", dispatch ? dispatchClock(endTime) : endTime);
		html = html.replace("{{break_times}}", breakTimes(row));
		html = html.replace("{{job_name}}", text(row.get("job_name")));
		html = html.replace("{{work_place}}", text(row.get("work_place")));

		// 제7조 임금표 금액 (천 단위 콤마, 0·빈 값은 엑셀 양식처럼 '-')
		for (String key : new String[] { "total_pay", "base_pay", "meal_pay", "car_pay", "child_pay",
				"annual_leave_pay", "ot_pay", "holiday_pay", "night_pay" }) {
			String formatted = money(row.get(key));
			html = html.replace("{{" + key + "}}", dispatch ? underline("-".equals(formatted) ? "" : formatted, 6) : formatted);
		}

		// 작성일자 (yyyy-MM-dd, 비어 있으면 빈칸, 앱 서명 화면에서 날짜를 바꿔 넣을 수 있게 칸마다 id 부여)
		String[] date = text(row.get("contract_dt")).split("-");
		html = html.replace("{{contract_year}}", dateSlot(dispatch, "cd_y", date.length == 3 ? date[0] : dispatch ? "20" : "", 4));
		html = html.replace("{{contract_month}}", dateSlot(dispatch, "cd_m", date.length == 3 ? String.valueOf(Integer.parseInt(date[1])) : "", 2));
		html = html.replace("{{contract_day}}", dateSlot(dispatch, "cd_d", date.length == 3 ? String.valueOf(Integer.parseInt(date[2])) : "", 2));

		// 근로자 서명 이미지 (서명 PDF 생성 때만 들어옴, PNG data URL 형식만 허용)
		String signImage = row.get("sign_image") == null ? "" : String.valueOf(row.get("sign_image"));
		html = html.replace("{{sign_img}}", SIGN_IMAGE_PATTERN.matcher(signImage).matches()
				? "<img src=\"" + signImage + "\" alt=\"서명\">"
				: "");

		// 사용자(甲) 회사 정보와 인감 (직원 구분 cor_type 2 = 개인 더채움, 그 외·파출 = 법인 주식회사 더채움)
		boolean personal = !dispatch && "2".equals(text(row.get("cor_type")));
		html = html.replace("{{corp_name}}", personal ? "더채움" : "주식회사 더채움");
		html = html.replace("{{corp_addr}}", personal
				? "인천광역시 계양구 장제로927번길 4, 3층(방축동)"
				: dispatch ? "경기도 수원시 권선구 금호로 210, 401, 501, 502호" : "경기도 수원시 권선구 금호로 210, 401,501,502호");
		html = html.replace("{{corp_bizno}}", personal ? "175-05-00954" : "875-87-02456");
		html = html.replace("{{seal_img}}", "<img src=\"" + sealImage(personal
				? "templates/contract/seal_personal.png"
				: "templates/contract/seal_corp.png") + "\" alt=\"인감\">");

		// 전자서명 일시 (서명 완료 건만 양식 아래에 표시)
		String signDt = text(row.get("sign_dt"));
		html = html.replace("{{sign_info}}", signDt.isEmpty() ? ""
				: "<div class=\"signinfo\">전자서명 일시 : " + signDt + "</div>");

		return dispatch ? fillDispatchTerms(html, row) : html;
	}

	// 파출 양식은 각 조항을 제목과 본문으로 나누어 문단으로 표시한다.
	private static final java.util.regex.Pattern DISPATCH_LABEL_LINE =
			java.util.regex.Pattern.compile("^([ \\t]*)([^:]{1,45}?)\\s*:\\s+(.*)$");

	private static String dispatchSections(String clausesJson) {
		StringBuilder sections = new StringBuilder();
		for (JsonElement item : JsonParser.parseString(clausesJson).getAsJsonArray()) {
			JsonObject clause = item.getAsJsonObject();
			sections.append("<section class=\"clause\"><h2>").append(text(clause.get("title").getAsString()))
					.append("</h2>");
			String[] lines = clause.get("body").getAsString().split("\n", -1);
			Map<String, Double> shortest = new java.util.HashMap<>();
			Map<String, Double> widths = new java.util.HashMap<>();
			var labels = new java.util.regex.Matcher[lines.length];
			double[] labelWidths = new double[lines.length];
			for (int i = 0; i < lines.length; i++) {
				var match = DISPATCH_LABEL_LINE.matcher(lines[i]);
				if (match.matches()) {
					String label = match.group(2).replace("{{wage_hour}}", "시");
					if (label.contains("{{")) continue;
					labels[i] = match;
					labelWidths[i] = labelEm(label);
					shortest.merge(match.group(1), labelWidths[i], Math::min);
				}
			}
			// 긴 항목 하나가 짧은 항목의 콜론을 멀리 밀지 않도록 한다.
			for (int i = 0; i < lines.length; i++) {
				var match = labels[i];
				if (match == null) continue;
				String indent = match.group(1);
				if (labelWidths[i] - shortest.get(indent) > 3) {
					labels[i] = null;
				} else {
					widths.merge(indent, labelWidths[i], Math::max);
				}
			}
			for (int i = 0; i < lines.length; i++) {
				var match = labels[i];
				sections.append("<div class=\"ln\">");
				if (match == null) {
					sections.append(HtmlUtils.htmlEscape(lines[i]));
				} else {
					sections.append(HtmlUtils.htmlEscape(match.group(1)))
							.append("<span class=\"label\" style=\"width:")
							.append(widths.get(match.group(1)) + 0.25).append("em\">")
							.append(HtmlUtils.htmlEscape(match.group(2))).append("</span>: ")
							.append(HtmlUtils.htmlEscape(match.group(3)));
				}
				sections.append("</div>");
			}
			sections.append("</section>");
		}
		return sections.toString();
	}

	private static String dispatchValue(boolean dispatch, String value, int width) {
		return dispatch ? underline(value, width) : value;
	}

	private static String underline(String value, int width) {
		return "<span class=\"blank\" style=\"min-width:" + width + "em\">"
				+ (value.isEmpty() ? "&nbsp;" : value) + "</span>";
	}

	private static String slot(String value, int width) {
		return "<span class=\"slot\" style=\"min-width:" + width + "em\">" + value + "</span>";
	}

	private static String dateSlot(boolean dispatch, String id, String value, int width) {
		String field = "<span id=\"" + id + "\">" + value + "</span>";
		return dispatch ? slot(field, width) : field;
	}

	private static String dispatchClock(String time) {
		String[] parts = time.split(":");
		return underline(parts.length > 1 ? parts[0] : "", 2) + "시 "
				+ underline(parts.length > 1 ? parts[1] : "", 2) + "분";
	}

	private static String markedChoice(String label, boolean selected) {
		return "<span class=\"choice\">" + label + "(<span class=\"mark\">"
				+ (selected ? "●" : "&nbsp;") + "</span>)</span>";
	}

	// 선택 표시 타원 크기 (em): 너비는 글자 수 + 좌우 여백, 높이는 글자 높이보다 조금 크게
	private static final double CIRCLE_HEIGHT_EM = 1.25;
	private static final double CIRCLE_PX_PER_EM = 60;
	private static final Map<Integer, String> ELLIPSE_IMAGES = new java.util.concurrent.ConcurrentHashMap<>();

	// PDF 글꼴(Noto Sans KR) 한글 한 글자 폭(em)
	private static final double HANGUL_ADVANCE_EM = 0.92;

	// 글자 수가 많을수록 타원 양 끝이 좁아져 글자 폭에 비례한 여백을 더 둠
	private static double circleWidthEm(int length) {
		return Math.round((length * HANGUL_ADVANCE_EM * 1.15 + 0.6) * 100) / 100.0;
	}

	// 타원 안에서 글자를 가운데 두는 왼쪽 여백
	private static double circlePaddingEm(int length) {
		return Math.round((circleWidthEm(length) - length * HANGUL_ADVANCE_EM) / 2 * 100) / 100.0;
	}

	// 글자 수별 타원 테두리 PNG (PDF 렌더러가 CSS 타원 테두리를 어긋나게 그려 이미지로 그림)
	private static String ellipseImage(int length) {
		return ELLIPSE_IMAGES.computeIfAbsent(length, n -> {
			int width = (int) Math.round(circleWidthEm(n) * CIRCLE_PX_PER_EM);
			int height = (int) Math.round(CIRCLE_HEIGHT_EM * CIRCLE_PX_PER_EM);
			float stroke = (float) (CIRCLE_PX_PER_EM / 13);
			java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(width, height,
					java.awt.image.BufferedImage.TYPE_INT_ARGB);
			java.awt.Graphics2D g = image.createGraphics();
			g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(java.awt.RenderingHints.KEY_STROKE_CONTROL, java.awt.RenderingHints.VALUE_STROKE_PURE);
			g.setColor(new java.awt.Color(0x55, 0x55, 0x55));
			g.setStroke(new java.awt.BasicStroke(stroke));
			g.draw(new java.awt.geom.Ellipse2D.Double(stroke / 2, stroke / 2, width - stroke, height - stroke));
			g.dispose();
			try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
				ImageIO.write(image, "png", out);
				return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		});
	}

	private static String circledChoice(String value, String... options) {
		return java.util.Arrays.stream(options)
				.map(label -> label.equals(value)
						? "<span class=\"circled\" style=\"width: " + circleWidthEm(label.length()) + "em; padding-left: "
								+ circlePaddingEm(label.length()) + "em\"><img alt=\"\" style=\"width: "
								+ circleWidthEm(label.length()) + "em\" src=\"" + ellipseImage(label.length()) + "\">" + label + "</span>"
						: label)
				.collect(java.util.stream.Collectors.joining(", "));
	}

	private static String dispatchPeriod(Map<String, Object> row, String count, String unit) {
		String start = underline(text(row.get("contract_start_dt")), 8) + "부터 ";
		String end = text(row.get("contract_end_dt"));
		if (end.isEmpty() && !"계약직".equals(row.get("contract_kind"))) {
			return start + "(기간의 정함 없음)";
		}
		return start + underline(end, 8) + "까지 ("
				+ underline(count, 3) + " " + circledChoice(unit, "일", "주", "월") + ")";
	}

	// 계약서에 저장한 파출 전용 값과 기존 파출 계약서에 쓰는 기본값으로 입력 자리를 채운다.
	private static String fillDispatchTerms(String html, Map<String, Object> row) {
		JsonObject terms = row.get("dispatch_terms") == null ? new JsonObject()
				: JsonParser.parseString(String.valueOf(row.get("dispatch_terms"))).getAsJsonObject();
		Map<String, String> defaults = Map.of(
				"phone", row.get("phone") == null ? "" : String.valueOf(row.get("phone")),
				"work_cycle", "매주", "wage_unit", "일", "bonus", "없음", "allowance", "없음",
				"pay_cycle", "매월", "pay_method", "을의 예금통장에 지급");
		String am = term(terms, defaults, "break_am_minutes");
		String pm = term(terms, defaults, "break_pm_minutes");
		String wageUnit = row.get("base_pay") == null && !terms.has("wage_unit")
				? "" : term(terms, defaults, "wage_unit");
		html = html.replace("{{wage_hour}}", "시");
		html = html.replace("{{daily_work}}", "(또는 " + circledChoice(
				"매일 단위".equals(term(terms, defaults, "work_cycle")) ? "매일단위" : "", "매일단위") + ")");
		// 오전·오후를 따로 입력한 계약서(separate_breaks = Y)는 값이 같아도 나눠서 표시
		html = html.replace("{{break_minutes}}", am.equals(pm) && !"Y".equals(term(terms, defaults, "separate_breaks"))
				? "오전, 오후 각각 " + underline(am, 3) + "분"
				: "오전 " + underline(am, 3) + "분, 오후 " + underline(pm, 3) + "분");
		html = html.replace("{{contract_period}}", dispatchPeriod(row,
				term(terms, defaults, "duration_count"), term(terms, defaults, "duration_unit")));
		for (String key : List.of("phone", "work_cycle", "weekly_holiday", "break_am_minutes",
				"break_pm_minutes", "wage_unit", "bonus", "allowance", "allowance_name1", "allowance_pay1",
				"allowance_name2", "allowance_pay2", "pay_cycle", "pay_day", "pay_method")) {
			String value = term(terms, defaults, key);
			String field = switch (key) {
				case "wage_unit" -> "( " + circledChoice(wageUnit, "일", "월") + " )";
				case "bonus", "allowance" -> markedChoice("없음", "없음".equals(value)) + "    "
						+ markedChoice("있음", "있음".equals(value));
				case "pay_method" -> markedChoice("“을”의 예금통장에 지급 ", defaults.get(key).equals(value))
						+ ", " + markedChoice("“을”에게 직접지급", "을에게 직접 지급".equals(value));
				case "pay_cycle" -> circledChoice(value, "매월") + "("
						+ circledChoice(value, "매주") + " 또는 " + circledChoice(value, "매일") + ")";
				case "pay_day" -> value.matches("[0-9]*일?")
						? underline(value.replace("일", ""), 3) + "일" : underline(value, 4);
				case "work_cycle" -> value;
				case "allowance_pay1", "allowance_pay2" -> underline(value.isEmpty() ? "" : money(value), 6);
				case "allowance_name1", "allowance_name2" -> slot(value, 5);
				case "phone" -> value;
				default -> underline(value, 3);
			};
			html = html.replace("{{" + key + "}}", field);
		}
		return html;
	}

	private static String term(JsonObject terms, Map<String, String> defaults, String key) {
		return text(terms.has(key) ? terms.get(key).getAsString() : defaults.getOrDefault(key, ""));
	}

	// 내용 아래 끝 목표 위치 (A4 297mm 중 아래 여백 7mm를 뺀 위치에서 약간 여유, 페이지 높이 대비 비율)
	private static final double FILL_TARGET = (297.0 - 7.0) / 297.0 - 0.006;

	// 완성된 양식 HTML을 A4 한 장에 꽉 차게 PDF로 변환
	// 조항 길이가 양식 탭에서 바뀔 수 있어 매번 그려 보고 맞춤: 넘치면 줄 간격 → 글자 크기 순으로 줄이고,
	// 남으면 줄 간격을 늘려 아래 빈 공간을 채움 (줄 수는 그대로라 내용 높이가 줄 간격에 비례해 늘어남)
	public static byte[] toPdf(String html) {
		if (html.contains("<main class=\"dispatch\">")) {
			return render(html, 13, 1.65);
		}
		double font = 10.5;
		double lineHeight = 1.5;
		byte[] pdf = render(html, font, lineHeight);
		double[] fit = measure(pdf);

		// 한 장을 넘으면 줄 간격(최소 1.2) → 글자 크기(최소 8.5px) 순으로 줄임
		while (fit[0] > 1 && (lineHeight > 1.2 + 1e-9 || font > 8.5 + 1e-9)) {
			if (lineHeight > 1.2 + 1e-9) {
				lineHeight -= 0.1;
			} else {
				font -= 0.5;
			}
			pdf = render(html, font, lineHeight);
			fit = measure(pdf);
		}
		if (fit[0] > 1 || fit[1] >= FILL_TARGET - 0.01) {
			return pdf;
		}

		// 줄 간격을 조금 늘려 본 높이 변화로 목표 줄 간격을 계산 (최대 2.6)
		double probe = lineHeight + 0.1;
		byte[] probePdf = render(html, font, probe);
		double[] probeFit = measure(probePdf);
		if (probeFit[0] > 1 || probeFit[1] <= fit[1]) {
			return pdf;
		}
		double slope = (probeFit[1] - fit[1]) / 0.1;
		double target = Math.min(2.6, lineHeight + (FILL_TARGET - fit[1]) / slope);
		// 계산값이 반올림 등으로 살짝 넘치면 조금씩 줄여 다시 그림
		for (int i = 0; i < 8 && target > probe; i++, target -= 0.01) {
			byte[] filled = render(html, font, target);
			if (measure(filled)[0] == 1) {
				return filled;
			}
		}
		return probePdf;
	}

	// 지정한 글자 크기·줄 간격으로 양식 HTML을 A4 PDF로 그림 (한글·한자는 resources/fonts의 Noto Sans KR)
	private static byte[] render(String html, double font, double lineHeight) {
		// PDF 전용 설정 (A4 용지, 표를 용지 가운데 정렬하고 위 2px 띄워 굵은 바깥 테두리가 여백에 잘리지 않게 함, 본고딕(Noto
		// Sans KR)이 맑은고딕보다 넓어 글자를 한 단계 줄여 양식 폭 안에 맞춤, 임금표 등 작은 표는 본문보다 1px 작게)
		String pdfHtml = html.replace("</head>", "<style>"
				+ "@page { size: A4; margin: 7mm 7mm; } body { padding: 2px 0 0; font-family: \"NotoSansKR\"; }"
				+ " table.ct { margin: 0 auto; font-size: " + font + "px; line-height: " + lineHeight + "; } .signinfo { margin: 6px auto 0; }"
				+ " .ct th, .ct td { padding: 2px 5px; }"
				+ " .ct .ttl { font-size: 20px; padding: 4px; } .ct .sign { padding: 9px 6px; }"
				+ " .sub { margin: 2px 0 2px 18px; } .sub th, .sub td { font-size: " + (font - 1) + "px; padding: 0 4px; } .sub td { min-width: 0; }"
				+ " .dispatch { width: auto; padding: 23px 15px 0; }"
				+ "</style></head>");
		try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			PdfRendererBuilder builder = new PdfRendererBuilder();
			builder.useFastMode();
			builder.useFont(() -> font("fonts/NotoSansKR-Regular.ttf"), "NotoSansKR", 400, FontStyle.NORMAL, true);
			builder.useFont(() -> font("fonts/NotoSansKR-Bold.ttf"), "NotoSansKR", 700, FontStyle.NORMAL, true);
			builder.withW3cDocument(new W3CDom().fromJsoup(Jsoup.parse(pdfHtml)), "/");
			builder.toStream(out);
			builder.run();
			return out.toByteArray();
		} catch (IOException e) {
			throw new UncheckedIOException("근로계약서 PDF를 만들지 못했습니다.", e);
		}
	}

	// 그린 PDF의 쪽수와 첫 쪽 내용 아래 끝 위치(페이지 높이 대비 비율)를 잼 (저해상도로 그려 흰색 아닌 마지막 줄을 찾음)
	private static double[] measure(byte[] pdf) {
		try (PDDocument document = PDDocument.load(pdf)) {
			java.awt.image.BufferedImage image = new PDFRenderer(document).renderImageWithDPI(0, 50);
			int bottom = 0;
			for (int y = image.getHeight() - 1; y >= 0 && bottom == 0; y--) {
				for (int x = 0; x < image.getWidth(); x++) {
					if ((image.getRGB(x, y) & 0xFFFFFF) != 0xFFFFFF) {
						bottom = y + 1;
						break;
					}
				}
			}
			return new double[] { document.getNumberOfPages(), (double) bottom / image.getHeight() };
		} catch (IOException e) {
			throw new UncheckedIOException("근로계약서 PDF 크기를 재지 못했습니다.", e);
		}
	}

	// 서명본 PDF를 페이지별 이미지로 바꿔 앱 WebView에서 보여줄 HTML로 만듦 (서명 완료 계약서 조회용)
	public static String pdfToHtml(byte[] pdf) {
		StringBuilder html = new StringBuilder("<!DOCTYPE html><html><head><meta charset=\"UTF-8\">"
				+ "<meta name=\"viewport\" content=\"width=760\"><title>근로계약서</title>"
				+ "<style>body { margin: 0; background: #fff; } img { display: block; width: 100%; }</style></head><body>");
		try (PDDocument document = PDDocument.load(pdf)) {
			PDFRenderer renderer = new PDFRenderer(document);
			for (int page = 0; page < document.getNumberOfPages(); page++) {
				ByteArrayOutputStream out = new ByteArrayOutputStream();
				ImageIO.write(renderer.renderImageWithDPI(page, 160), "png", out);
				html.append("<img alt=\"근로계약서\" src=\"data:image/png;base64,")
						.append(Base64.getEncoder().encodeToString(out.toByteArray()))
						.append("\">");
			}
		} catch (IOException e) {
			throw new UncheckedIOException("서명본 PDF를 이미지로 바꾸지 못했습니다.", e);
		}
		return html.append("</body></html>").toString();
	}

	// PDF에 넣을 글꼴 파일 열기
	private static InputStream font(String path) {
		try {
			return new ClassPathResource(path).getInputStream();
		} catch (IOException e) {
			throw new UncheckedIOException("글꼴 파일을 읽지 못했습니다: " + path, e);
		}
	}

	// 조항 목록 JSON [{title, body}]을 양식 표의 조항 행 HTML로 변환
	// 제목·본문은 HTML 이스케이프 후 줄마다 나누고, {{ot_table}}·{{pay_table}} 줄은 표로, {{sign}}은 서명
	// 표시로 바꾼다.
	// 본문의 {{name}}·{{work_place}} 같은 값 자리는 build()에서 계약서 값으로 바뀐다.
	static String clauseRows(String clausesJson) {
		List<Map<String, Object>> clauses = new Gson().fromJson(
				clausesJson == null || clausesJson.isBlank() ? "[]" : clausesJson,
				new TypeToken<List<Map<String, Object>>>() {
				}.getType());
		StringBuilder rows = new StringBuilder();
		for (Map<String, Object> clause : clauses) {
			String title = HtmlUtils.htmlEscape(String.valueOf(clause.getOrDefault("title", ""))).replace("\n", "<br>");
			rows.append("  <tr><th>").append(title).append("</th><td colspan=\"4\">");
			String[] lines = String.valueOf(clause.getOrDefault("body", "")).split("\n", -1);
			// 조항 안 가장 긴 항목명 폭(em) ("□ 항목 : 내용" 줄의 콜론 위치를 맞추는 기준)
			double labelWidth = 0;
			for (String line : lines) {
				java.util.regex.Matcher m = LABEL_LINE.matcher(line);
				if (m.matches() && !line.contains("{{sign}}")) labelWidth = Math.max(labelWidth, labelEm(m.group(1)));
			}
			for (String line : lines) {
				java.util.regex.Matcher labelMatch = LABEL_LINE.matcher(line);
				String trimmed = line.trim();
				if ("{{ot_table}}".equals(trimmed)) {
					rows.append(OT_TABLE);
				} else if ("{{pay_table}}".equals(trimmed)) {
					rows.append(PAY_TABLE);
				} else if (line.contains("{{sign}}")) {
					// 서명 자리가 있는 줄: 왼쪽 문구와 오른쪽 성명·서명칸을 테두리 없는 2칸 표로 나눔
					String text = HtmlUtils.htmlEscape(line.replace("{{sign}}", "").stripTrailing());
					rows.append("<table style=\"width:100%; border-collapse:collapse\"><tr>")
							.append("<td style=\"border:none; padding:0\"><div class=\"ln")
							.append(trimmed.startsWith("□") ? " b" : "").append("\">").append(text)
							.append("</div></td>")
							.append("<td style=\"border:none; padding:0 6px 0 0; text-align:right; white-space:nowrap\">")
							.append(SIGN_MARK).append("</td></tr></table>");
				} else if (labelWidth > 0 && labelMatch.matches()) {
					// "□ 항목" | ": 내용" 테두리 없는 2칸 표 (항목 칸 폭을 조항 안에서 같게 해 콜론 위치 정렬, 긴 내용은 콜론 뒤에 맞춰 줄바꿈)
					// 칸 폭 고정 (항목 칸 = 조항 안 가장 긴 항목명 + "□ " 여유 1.9em, 콜론 칸 = 0.8em, 나머지는 내용)
					// 항목 칸은 줄바꿈하지 않음 (휴대폰 글꼴은 한글·□ 폭이 넓어 "소정근로시/간"처럼 꺾이던 문제 방지)
					rows.append("<table style=\"width:100%; border-collapse:collapse; table-layout:fixed\"><tr>")
							.append("<td style=\"border:none; padding:0; vertical-align:top; white-space:pre; width:")
							.append(String.format(java.util.Locale.ROOT, "%.2f", labelWidth + 1.9)).append("em\">□ ")
							.append(HtmlUtils.htmlEscape(labelMatch.group(1))).append("</td>")
							.append("<td style=\"border:none; padding:0; vertical-align:top; white-space:nowrap; width:0.8em\">:</td>")
							.append("<td style=\"border:none; padding:0; vertical-align:top\"><div class=\"ln\">")
							.append(HtmlUtils.htmlEscape(labelMatch.group(2))).append("</div></td></tr></table>");
				} else {
					String text = HtmlUtils.htmlEscape(line);
					rows.append("<div class=\"ln").append(trimmed.startsWith("□") ? " b" : "").append("\">")
							.append(text.isEmpty() ? "&nbsp;" : text).append("</div>");
				}
			}
			rows.append("</td></tr>\n");
		}
		return rows.toString();
	}

	// "□ 항목 : 내용" 줄 판별 (항목명에 콜론·값 자리가 없고 12자 이내, 콜론 앞은 띄어쓰기)
	// ERP ContractForm.js LABEL_LINE과 같은 규칙
	private static final java.util.regex.Pattern LABEL_LINE = java.util.regex.Pattern.compile("^\\s*□\\s*([^:{}]{1,12}?)\\s+:\\s*(.*)$");

	// 항목명 표시 폭(em): 한글 1, 띄어쓰기 0.3, 영문·숫자 0.55
	private static double labelEm(String label) {
		double sum = 0;
		for (char ch : label.toCharArray()) {
			sum += ch == ' ' ? 0.3 : (ch >= 0x21 && ch <= 0x7e) ? 0.55 : 1;
		}
		return sum;
	}

	// 제4조 월평균 연장·야간·휴일근로시간 표
	private static final String OT_TABLE = "<table class=\"sub\" style=\"margin-left:90px\">"
			+ "<tr><th>월평균</th><th>연장근로</th><th>야간근로</th><th>휴일근로</th></tr>"
			// 값 칸 폭 고정 (소수점 6자리 값이어도 세 칸 너비가 같게)
			+ "<tr><th>근로시간</th><td class=\"c\" style=\"width:80px\">{{ot_hours}}</td><td class=\"c\" style=\"width:80px\">{{night_hours}}</td><td class=\"c\" style=\"width:80px\">{{holiday_hours}}</td></tr>"
			+ "</table>";

	// 제7조 월급여액 및 임금 구성항목 표
	private static final String PAY_TABLE = "<table class=\"sub\">"
			+ "<tr><th rowspan=\"2\">월 급여액</th><th colspan=\"4\">통상임금</th><th rowspan=\"2\">연차수당</th><th rowspan=\"2\">연장수당</th><th rowspan=\"2\">휴일수당</th><th rowspan=\"2\">야간수당</th></tr>"
			+ "<tr><th>기본급</th><th>식대보조비</th><th>차량유지비</th><th>육아수당</th></tr>"
			+ "<tr><td>{{total_pay}}</td><td>{{base_pay}}</td><td>{{meal_pay}}</td><td>{{car_pay}}</td><td>{{child_pay}}</td><td>{{annual_leave_pay}}</td><td>{{ot_pay}}</td><td>{{holiday_pay}}</td><td>{{night_pay}}</td></tr>"
			+ "</table>";

	// 제9조 근로자 성명과 서명 자리 (서명 이미지는 build()에서 채움)
	private static final String SIGN_MARK = "{{name}} &nbsp;&nbsp;&nbsp;&nbsp;<span class=\"signbox\">(서명 또는 날인){{sign_img}}</span>";

	// 제2조 계약기간 문구 (종료일 없으면 기간의 정함이 없는 계약, 있으면 기간제 기간 표시)
	private static String contractPeriod(Map<String, Object> row) {
		String start = text(row.get("contract_start_dt")).replace("-", ".");
		String end = text(row.get("contract_end_dt"));
		if (end.isEmpty()) {
			return "계약기간의 정함이 없는 ( &nbsp;&nbsp;" + start + "&nbsp;&nbsp; ) 부터로 정한다.";
		}
		return text(row.get("contract_start_dt")) + " ~ " + end;
	}

	// 일반 문자열 값 (HTML 이스케이프, null은 빈칸)
	// 제3조 휴게 시간대 (", ( 12시 00분 ~ 13시 00분 )" 형식, 2회면 두 구간, 입력이 없으면 빈 문자열)
	// 양식 본문 "총 {{break_hours}}시간{{break_times}}" 뒤에 붙도록 앞에 쉼표를 넣어 돌려준다
	private static String breakTimes(Map<String, Object> row) {
		StringBuilder sb = new StringBuilder();
		for (String n : new String[] { "1", "2" }) {
			String start = text(row.get("break_start" + n));
			String end = text(row.get("break_end" + n));
			if (start.isEmpty() || end.isEmpty()) continue;
			sb.append(", ( ").append(clock(start)).append(" ~ ").append(clock(end)).append(" )");
		}
		return sb.toString();
	}

	// "12:00" → "12시 00분"
	private static String clock(String hhmm) {
		String[] p = hhmm.split(":");
		return p.length == 2 ? p[0] + "시 " + p[1] + "분" : hhmm;
	}

	private static String text(Object value) {
		return value == null ? "" : HtmlUtils.htmlEscape(String.valueOf(value).trim());
	}

	// 시간·일수 값 (12.45333처럼 입력한 자리수 그대로, 8.00은 8로 표시)
	private static String number(Object value) {
		if (value == null || String.valueOf(value).trim().isEmpty()) {
			return "";
		}
		return new BigDecimal(String.valueOf(value).trim()).stripTrailingZeros().toPlainString();
	}

	// 금액 값 (천 단위 콤마, 0·빈 값은 '-')
	private static String money(Object value) {
		if (value == null || String.valueOf(value).trim().isEmpty()) {
			return "-";
		}
		BigDecimal amount = new BigDecimal(String.valueOf(value).trim());
		if (amount.signum() == 0) {
			return "-";
		}
		return new DecimalFormat("#,###").format(amount);
	}

	// 인감 PNG를 data URL로 바꿔 둔 캐시 (경로별 1회만 읽음)
	private static final Map<String, String> SEAL_CACHE = new java.util.concurrent.ConcurrentHashMap<>();

	// 인감 이미지 파일을 HTML·PDF에 바로 넣을 수 있는 data URL로 읽기
	private static String sealImage(String path) {
		return SEAL_CACHE.computeIfAbsent(path, p -> {
			try (InputStream in = new ClassPathResource(p).getInputStream()) {
				return "data:image/png;base64," + Base64.getEncoder().encodeToString(in.readAllBytes());
			} catch (IOException e) {
				throw new UncheckedIOException("인감 이미지를 읽지 못했습니다: " + p, e);
			}
		});
	}

	// 양식 파일은 처음 한 번만 읽어 둔다
	private static String loadTemplate() {
		if (template == null) {
			template = readTemplate(TEMPLATE_PATH);
		}
		return template;
	}

	private static String readTemplate(String path) {
		try (InputStream in = new ClassPathResource(path).getInputStream()) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException("근로계약서 양식 파일을 읽지 못했습니다: " + path, e);
		}
	}
}
