package com.example.demo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

class DispatchContractHtmlTests {

	@Test
	void dispatchUsesCorporateDetailsAndFitsOnOnePage() throws Exception {
		Map<String, Object> row = Map.of(
				"member_type", "파출", "cor_type", 2, "name", "예시 근로자",
				"work_place", "예시 요양원", "contract_dt", "2026-12-02",
				"contract_start_dt", "2026-12-02", "contract_end_dt", "2026-12-31",
				"base_pay", 180000, "dispatch_terms", "{\"phone\":\"010-0000-0000\",\"break_pm_minutes\":\"120\"}");

		String html = ContractHtmlBuilder.build(row, ContractHtmlBuilder.defaultDispatchClauses());
		assertTrue(html.contains("주식회사 더채움"));
		assertTrue(html.contains("제 5 조"));
		assertTrue(html.contains("010-0000-0000"));
		assertTrue(html.contains("120</span>분"));
		assertTrue(html.contains("180,000</span> 원"));
		assertTrue(html.matches("(?s).*시     간</span>: [(] <span class=\"circled\"[^>]*><img[^>]*>일</span>, 월 [)] 급.*"));
		assertTrue(html.contains("없음(<span class=\"mark\">●</span>)"));
		assertTrue(html.contains("있음(<span class=\"mark\">&nbsp;</span>)"));
		assertTrue(html.contains("class=\"blank\""));
		assertFalse(html.contains("시·일·월급 구분"));
		assertFalse(html.contains("공제"));
		assertTrue(html.contains("2026-12-02</span>부터 "));
		assertTrue(html.contains("2026-12-31</span>까지 ("));
		assertTrue(html.contains("id=\"cd_y\">2026</span>"));
		assertFalse(html.contains("{{"));

		try (PDDocument pdf = PDDocument.load(ContractHtmlBuilder.toPdf(html))) {
			assertEquals(1, pdf.getNumberOfPages());
			String text = new PDFTextStripper().getText(pdf);
			assertTrue(text.contains("근로계약서"));
			assertTrue(text.contains("없음"));
			assertTrue(text.contains("있음"));
			List<TextPosition> glyphs = new ArrayList<>();
			new PDFTextStripper() {
				@Override
				protected void processTextPosition(TextPosition position) {
					glyphs.add(position);
					super.processTextPosition(position);
				}
			}.getText(pdf);
			StringBuilder letters = new StringBuilder();
			glyphs.forEach(position -> letters.append(position.getUnicode()));
			int companySign = letters.indexOf("(인)");
			int workerSign = letters.indexOf("(인)", companySign + 1);
			assertTrue(companySign >= 0 && workerSign > companySign);
			assertEquals(glyphs.get(companySign).getXDirAdj(), glyphs.get(workerSign).getXDirAdj(), 1);
			assertTrue(glyphs.get(workerSign).getYDirAdj() > glyphs.get(companySign).getYDirAdj());
		}
	}

	@Test
	void restoresOldDefaultLinesWithinEditedClauses() {
		String saved = "[{\"title\":\"수정한 제목\",\"body\":\"1. 임금\\n    1) 시·일·월급 구분 : {{wage_unit}}급 {{base_pay}}원\\n    ※ 만 65세 미만 고용보험비 0.9% 공제\\n사용자 문구\"}]";
		String restored = ContractHtmlBuilder.restoreDispatchClauseLayout(saved);
		assertTrue(restored.contains("수정한 제목"));
		assertTrue(restored.contains("사용자 문구"));
		assertTrue(restored.contains("{{wage_hour}}     간"));
		assertFalse(restored.contains("공제"));
	}

	@Test
	void printsThePaperBlanksAndDefaultMarks() {
		String html = ContractHtmlBuilder.build(Map.of("member_type", "파출", "contract_kind", "계약직"),
				ContractHtmlBuilder.defaultDispatchClauses());
		assertTrue(html.contains("&nbsp;</span>부터 "));
		assertTrue(html.contains("&nbsp;</span>까지 ("));
		assertTrue(html.contains("시     간</span>: ( 일, 월 ) 급"));
		assertTrue(html.contains("id=\"cd_y\">20</span>"));
		assertTrue(html.matches("(?s).*<span class=\"circled\"[^>]*><img[^>]*>매월</span>[(]매주 또는 매일[)].*"));
	}

	@Test
	void hourlyWageUsesPlainTextAndLongLabelsDoNotWidenOtherRows() {
		String html = ContractHtmlBuilder.build(Map.of("member_type", "파출", "base_pay", 20000,
				"dispatch_terms", "{\"wage_unit\":\"시\"}"), ContractHtmlBuilder.defaultDispatchClauses());
		assertFalse(html.matches("(?s).*<span class=\"circled\"[^>]*><img[^>]*>시</span>.*"));
		assertTrue(html.contains("시     간</span>: ( 일, 월 ) 급"));
		var sections = Jsoup.parse(html).select("section.clause");
		var workLabels = sections.get(1).select(".label");
		assertEquals(2, workLabels.size());
		assertEquals(workLabels.get(0).attr("style"), workLabels.get(1).attr("style"));
		assertTrue(sections.get(3).select(".label").stream().noneMatch(label -> label.text().contains("기타급여")));
	}

	// 휴게시간 표시: 따로 입력한 계약서는 값이 같아도 오전·오후를 나눠 표시
	@Test
	void separatelyEnteredBreaksStaySeparateEvenWhenEqual() {
		String merged = ContractHtmlBuilder.build(Map.of("member_type", "파출",
				"dispatch_terms", "{\"break_am_minutes\":\"60\",\"break_pm_minutes\":\"60\"}"),
				ContractHtmlBuilder.defaultDispatchClauses());
		assertTrue(merged.contains("오전, 오후 각각"));

		String separate = ContractHtmlBuilder.build(Map.of("member_type", "파출",
				"dispatch_terms", "{\"break_am_minutes\":\"60\",\"break_pm_minutes\":\"60\",\"separate_breaks\":\"Y\"}"),
				ContractHtmlBuilder.defaultDispatchClauses());
		assertFalse(separate.contains("오전, 오후 각각"));
		assertTrue(separate.contains("60</span>분, 오후 "));
	}

	@Test
	void openEndedDispatchContractPrintsTheStartDateWithoutAnEmptyEndDate() {
		String html = ContractHtmlBuilder.build(Map.of("member_type", "파출", "contract_kind", "정규직",
				"contract_start_dt", "2026-12-02"), ContractHtmlBuilder.defaultDispatchClauses());
		assertTrue(html.contains("2026-12-02</span>부터 (기간의 정함 없음)"));
	}

	@Test
	void employeeRetainsTheExistingCompanyAndTable() {
		String html = ContractHtmlBuilder.build(Map.of("member_type", "직원", "cor_type", 2), "[]");
		assertTrue(html.contains("table class=\"ct\""));
		assertTrue(html.contains("인천광역시 계양구"));
		assertFalse(html.contains("class=\"dispatch\""));
	}
}
