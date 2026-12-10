package com.example.demo.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.databind.JsonNode;

// 실제 입고한 품목코드의 웰스토리 대·중분류 조회
final class WelstoryReceiptClassLookup {

	private static final Logger log = LoggerFactory.getLogger(WelstoryReceiptClassLookup.class);

	private static final int CYCLE_DAYS = 21;
	private static final int MAX_PROBES = 10;
	private static final int MAX_ITEM_CODES = 2000;

	// 대표 사업장별 최근 조회 순기와 적용 기간 저장
	private final Map<String, PricePeriod> knownPeriods = new ConcurrentHashMap<>();

	// 지정 품목 응답의 대분류명과 중분류명
	record ItemClass(String major, String middle) {
	}

	// 웰스토리 순기 번호와 공급사가 응답한 적용 기간
	private record PricePeriod(int year, int group, LocalDate from, LocalDate to) {
		boolean includes(LocalDate date) {
			return !date.isBefore(from) && !date.isAfter(to);
		}
	}

	// 서비스의 인증·기록 처리를 사용하는 동일한 공급사 API 호출 계약
	@FunctionalInterface
	interface Request {
		JsonNode post(String path, Map<String, Object> header, Map<String, Object> body);
	}

	// 입고 품목코드의 중복 제거, 순기 확인과 품목코드별 분류 조회
	Map<String, ItemClass> load(String soldTo, LocalDate deliveryDate, List<String> receiptItemCodes, Request request) {
		List<String> itemCodes = receiptItemCodes.stream().distinct().toList();
		if (itemCodes.isEmpty() || itemCodes.stream().anyMatch(String::isBlank))
			throw new IllegalStateException("웰스토리 입고 품목코드 누락");

		// 순기 적용 기간 확인에 쓰는 소량의 입고 품목코드
		List<String> probeCodes = itemCodes.subList(0, Math.min(itemCodes.size(), 20));
		PricePeriod period = findPeriod(soldTo, deliveryDate, probeCodes, request);
		Map<String, ItemClass> classes = new HashMap<>();
		for (int start = 0; start < itemCodes.size(); start += MAX_ITEM_CODES) {
			List<String> batch = itemCodes.subList(start, Math.min(start + MAX_ITEM_CODES, itemCodes.size()));
			fetchBatch(soldTo, period, batch, request, classes);
		}
		// 분류를 하나도 못 받으면 조회 자체의 문제로 보고 해당 일자 매입 확정 보류
		if (classes.isEmpty())
			throw new IllegalStateException("웰스토리 지정 품목 분류 누락: " + itemCodes);
		// 일부 품목만 빠진 경우는 기록만 남기고 해당 품목은 월별 기본 요율 적용
		List<String> missing = itemCodes.stream().filter(code -> !classes.containsKey(code)).toList();
		if (!missing.isEmpty())
			log.warn("[WelstoryClass] 분류 없는 품목 기본 요율 적용 soldTo={} date={} items={}", soldTo, deliveryDate, missing);
		return classes;
	}

	// 대표 사업장별 저장 순기 우선 사용과 입고일 기준 응답 적용 기간 확인
	private PricePeriod findPeriod(String soldTo, LocalDate date, List<String> probeCodes, Request request) {
		PricePeriod known = knownPeriods.get(soldTo);
		if (known != null && known.includes(date))
			return known;

		int year = date.getYear();
		// 21일 단위의 조회 출발점과 직전 확인 순기를 기준으로 한 후보 보정
		int group = date.getDayOfYear() / CYCLE_DAYS + 1;
		if (known != null && known.year() == year) {
			long offset = java.time.temporal.ChronoUnit.DAYS.between(known.from(), date);
			group = known.group() + (int) Math.floorDiv(offset, CYCLE_DAYS);
		}
		Set<String> tried = new HashSet<>();
		// 응답이 없던 순기 번호, 앞으로 가다 다시 만나면 그해 마지막 순기를 넘은 것으로 판단
		Set<String> missing = new HashSet<>();
		boolean forward = false;
		for (int i = 0; i < MAX_PROBES; i++) {
			if (group < 1) {
				year--;
				group = 20;
			}
			if (forward && missing.contains(year + "-" + group)) {
				year++;
				group = 1;
				forward = false;
			}
			if (!tried.add(year + "-" + group))
				break;
			PricePeriod candidate = probe(soldTo, year, group, probeCodes, request);
			if (candidate == null) {
				missing.add(year + "-" + group);
				if (forward) {
					year++;
					group = 1;
					forward = false;
				} else {
					group--;
				}
			} else if (candidate.includes(date)) {
				knownPeriods.put(soldTo, candidate);
				return candidate;
			} else {
				forward = candidate.to().isBefore(date);
				group += forward ? 1 : -1;
			}
		}
		throw new IllegalStateException("웰스토리 입고일의 순기 미확인: " + date);
	}

	// 지정 품목 한 행에서 확인한 순기 시작일·종료일 추출
	private PricePeriod probe(String soldTo, int year, int group, List<String> codes, Request request) {
		Map<String, Object> body = periodBody(soldTo, year, group, codes);
		for (String contYn : List.of("Y", "N")) {
			JsonNode response = request.post("payer-soldto-item-price",
					Map.of("pageRow", 1, "contYn", contYn, "nextKey", ""), body).path("dataBody");
			String result = text(response, "resCd");
			if ("E1103".equals(result) || "EE120".equals(result))
				continue;
			requireSuccess(response, "순기 확인");
			JsonNode row = response.path("data").path(0);
			if (row.isMissingNode())
				continue;
			try {
				LocalDate from = periodDate(text(row, "periodFromDt"));
				LocalDate to = periodDate(text(row, "periodToDt"));
				if (to.isBefore(from))
					throw new IllegalStateException("웰스토리 순기 종료일이 시작일보다 빠름");
				return new PricePeriod(year, group, from, to);
			} catch (DateTimeParseException e) {
				throw new IllegalStateException("웰스토리 순기 적용 기간 누락", e);
			}
		}
		return null;
	}

	// 요청한 품목코드의 대·중분류만 수집하고 추가 페이지와 응답 불일치 확인
	private void fetchBatch(String soldTo, PricePeriod period, List<String> codes, Request request,
			Map<String, ItemClass> classes) {
		Map<String, Object> body = periodBody(soldTo, period.year(), period.group(), codes);
		Set<String> requested = new HashSet<>(codes);
		Set<String> pageKeys = new HashSet<>();
		String nextKey = "";
		do {
			JsonNode response = request.post("payer-soldto-item-price",
					Map.of("pageRow", codes.size(), "contYn", "Y", "nextKey", nextKey), body);
			JsonNode data = response.path("dataBody");
			// 첫 페이지 미조회 코드 수신 시 contYn=N 조건으로 재조회
			String result = text(data, "resCd");
			if (nextKey.isEmpty() && ("E1103".equals(result) || "EE120".equals(result))) {
				response = request.post("payer-soldto-item-price",
						Map.of("pageRow", codes.size(), "contYn", "N", "nextKey", ""), body);
				data = response.path("dataBody");
			}
			requireSuccess(data, "지정 품목 조회");
			for (JsonNode row : data.path("data")) {
				String code = text(row, "itemCode");
				String major = text(row, "classA");
				if (!requested.contains(code) || major.isEmpty())
					continue;
				ItemClass itemClass = new ItemClass(major, text(row, "classB"));
				ItemClass previous = classes.putIfAbsent(code, itemClass);
				if (previous != null && !previous.equals(itemClass))
					throw new IllegalStateException("웰스토리 품목의 분류 응답 불일치: " + code);
			}
			if (classes.keySet().containsAll(requested))
				return;

			JsonNode header = response.path("dataHeader");
			nextKey = "Y".equals(text(header, "contYn")) ? text(header, "nextKey") : "";
			if (!nextKey.isEmpty() && !pageKeys.add(nextKey))
				throw new IllegalStateException("웰스토리 지정 품목 조회의 다음 페이지 키 반복");
		} while (!nextKey.isEmpty());
	}

	private static void requireSuccess(JsonNode body, String operation) {
		String result = text(body, "resCd");
		if (!"S0000".equals(result))
			throw new IllegalStateException("웰스토리 " + operation + " 실패: " + result + " " + text(body, "resMsg"));
	}

	private static Map<String, Object> periodBody(String soldTo, int year, int group, List<String> codes) {
		return Map.of("soldTo", soldTo, "periodGroupYear", Integer.toString(year),
				"periodGroup", String.format(Locale.ROOT, "%02d", group), "itemCodes", codes);
	}

	// 공급사 응답의 YYYYMMDD 및 YYYY-MM-DD 순기 날짜 변환
	private static LocalDate periodDate(String value) {
		return LocalDate.parse(value, value.length() == 8 ? DateTimeFormatter.BASIC_ISO_DATE : DateTimeFormatter.ISO_LOCAL_DATE);
	}

	private static String text(JsonNode source, String key) {
		return source.path(key).asText("").strip();
	}
}
