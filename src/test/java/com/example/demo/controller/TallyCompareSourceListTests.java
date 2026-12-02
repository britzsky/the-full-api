package com.example.demo.controller;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.example.demo.service.AccountService;

// 집계표 비교용 화면 기준 금액 조회 API가 요청값을 서비스로 넘기고 결과를 JSON 배열로 돌려주는지 확인하는 테스트
class TallyCompareSourceListTests {

	@Test
	void 요청값을_그대로_넘기고_결과를_JSON으로_돌려준다() {
		AccountService accountService = mock(AccountService.class);
		Map<String, Object> row = new HashMap<>();
		row.put("key", "1003");
		row.put("day", 5);
		row.put("amount", 120000);
		when(accountService.TallyCompareSourceList(anyMap())).thenReturn(List.of(row));

		AccountController controller = new AccountController(accountService, null, null, null, null);

		Map<String, Object> param = new HashMap<>(
				Map.of("account_id", "A1", "year", "2026", "month", "11", "screen", "headoffice"));
		String json = controller.TallyCompareSourceList(param);

		assertTrue(json.contains("\"key\":\"1003\""));
		verify(accountService).TallyCompareSourceList(
				argThat(m -> "headoffice".equals(m.get("screen")) && "A1".equals(m.get("account_id"))));
	}
}
