package com.example.demo.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import com.example.demo.service.AccountService;

// 출근부 저장 API가 셀을 모아 한 번에 일괄 저장하고, 손익 재계산은 거래처·월 단위로 저장 뒤에 한 번씩 호출하는지 확인하는 테스트
class AccountRecordSaveTests {

	// 출근부 저장 요청의 셀 한 칸(직원×일자)을 만드는 함수
	private Map<String, Object> cell(String accountId, int day) {
		Map<String, Object> row = new HashMap<>();
		row.put("account_id", accountId);
		row.put("member_id", "M1");
		row.put("record_year", 2026);
		row.put("record_month", 11);
		row.put("record_date", day);
		return row;
	}

	// 근무유형(type)이 들어간 상용 셀을 만드는 함수 (대장 반영 대상)
	private Map<String, Object> typedCell(int day, int type) {
		Map<String, Object> row = cell("A", day);
		row.put("type", type);
		row.put("position_type", "2");
		row.put("position", "조리원");
		return row;
	}

	private Map<String, List<Map<String, Object>>> payload(List<Map<String, Object>> normal,
			List<Map<String, Object>> dis) {
		Map<String, List<Map<String, Object>>> payload = new HashMap<>();
		payload.put("normalRecords", normal);
		payload.put("disRecords", dis);
		payload.put("recRecords", new ArrayList<>());
		return payload;
	}

	@Test
	void 셀을_모아_한번에_저장하고_손익재계산은_거래처월별로_저장후에_호출된다() {
		AccountService accountService = mock(AccountService.class);
		when(accountService.AccountRecordBulkSave(anyList(), anyList(), anyList(), anyList(), anyList(), anyList()))
				.thenReturn(5);
		when(accountService.processProfitLossV2(anyMap())).thenReturn(1);

		AccountController controller = new AccountController(accountService, null, null, null, null);

		// A 업장 상용 셀 3개 + B 업장 상용 셀 1개 + A 업장 파출 셀 1개
		List<Map<String, Object>> normal = new ArrayList<>(List.of(cell("A", 1), cell("A", 2), cell("A", 3), cell("B", 1)));
		List<Map<String, Object>> dis = new ArrayList<>(List.of(cell("A", 4)));

		String result = controller.AccountMemberRecordSave(payload(normal, dis));

		assertTrue(result.contains("\"code\":200"));
		// 셀 단건 저장 없이 일괄 저장 1번 (상용 4건, 파출 1건)
		verify(accountService, never()).AccountMemberRecordSave(anyMap());
		verify(accountService, never()).AccountDispatchRecordSave(anyMap());
		verify(accountService).AccountRecordBulkSave(argThat(l -> l.size() == 4), argThat(List::isEmpty),
				argThat(l -> l.size() == 1), anyList(), anyList(), anyList());
		verify(accountService, times(2)).processProfitLossV2(anyMap());
		verify(accountService).processProfitLossV2(argThat(m -> "A".equals(m.get("account_id"))
				&& Integer.valueOf(2026).equals(m.get("record_year"))
				&& Integer.valueOf(11).equals(m.get("record_month"))));
		verify(accountService).processProfitLossV2(argThat(m -> "B".equals(m.get("account_id"))));

		// 일괄 저장이 끝난 뒤에 재계산이 시작되어야 함
		InOrder order = inOrder(accountService);
		order.verify(accountService).AccountRecordBulkSave(anyList(), anyList(), anyList(), anyList(), anyList(),
				anyList());
		order.verify(accountService, times(2)).processProfitLossV2(anyMap());
	}

	@SuppressWarnings("unchecked")
	@Test
	void 같은_직원_일자가_두번_오면_마지막_셀의_대장만_남는다() {
		AccountService accountService = mock(AccountService.class);
		when(accountService.AccountRecordBulkSave(anyList(), anyList(), anyList(), anyList(), anyList(), anyList()))
				.thenReturn(1);

		AccountController controller = new AccountController(accountService, null, null, null, null);

		// 1일 연차(9) → 같은 1일 반차(10), 2일 결근(4: 대장 없음)
		List<Map<String, Object>> normal = new ArrayList<>(List.of(typedCell(1, 9), typedCell(1, 10), typedCell(2, 4)));
		controller.AccountMemberRecordSave(payload(normal, new ArrayList<>()));

		ArgumentCaptor<List<Map<String, Object>>> deleteKeys = ArgumentCaptor.forClass(List.class);
		ArgumentCaptor<List<Map<String, Object>>> annualRows = ArgumentCaptor.forClass(List.class);
		ArgumentCaptor<List<Map<String, Object>>> overRows = ArgumentCaptor.forClass(List.class);
		verify(accountService).AccountRecordBulkSave(anyList(), anyList(), anyList(), deleteKeys.capture(),
				annualRows.capture(), overRows.capture());

		// 대장 삭제는 직원+일자 키별 1번씩 (1일, 2일)
		assertEquals(2, deleteKeys.getValue().size());
		// 1일 연차대장은 마지막 셀(반차 -0.5) 1건만
		assertEquals(1, annualRows.getValue().size());
		assertEquals(-0.5, annualRows.getValue().get(0).get("days"));
		assertEquals("2026-11-01", annualRows.getValue().get(0).get("ledger_dt"));
		assertTrue(overRows.getValue().isEmpty());
		verify(accountService, never()).AccountAnnualLeaveLedgerSave(any());
	}
}
