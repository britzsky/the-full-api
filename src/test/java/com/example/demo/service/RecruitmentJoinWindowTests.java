package com.example.demo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.example.demo.mapper.OperateMapper;

class RecruitmentJoinWindowTests {
    private final OperateMapper mapper = mock(OperateMapper.class);
    private final OperateService service = new OperateService(mapper, null, null);

    @Test
    void 업무일에는다음업무일전까지의입사자를포함한다() {
        when(mapper.HolidayList(anyMap())).thenAnswer(call -> {
            Map<String, Object> month = call.getArgument(0);
            return Integer.valueOf(2030).equals(month.get("year"))
                    && Integer.valueOf(1).equals(month.get("month"))
                    ? List.of(Map.of("holiday_date", "2030-01-01"), Map.of("holiday_date", "2030-01-07"))
                    : List.of();
        });
        assertEquals(Map.of("join_start", "2029-12-28", "join_end", "2029-12-30"),
                service.recruitmentJoinWindow(LocalDate.parse("2029-12-28")));
        assertEquals(Map.of("join_start", "2029-12-31", "join_end", "2030-01-01"),
                service.recruitmentJoinWindow(LocalDate.parse("2029-12-31")));
        assertEquals(Map.of("join_start", "2030-01-02", "join_end", "2030-01-02"),
                service.recruitmentJoinWindow(LocalDate.parse("2030-01-02")));
        assertEquals(Map.of("join_start", "2030-01-04", "join_end", "2030-01-07"),
                service.recruitmentJoinWindow(LocalDate.parse("2030-01-04")));
    }

    @Test
    void 주말과공휴일에는알림기간이없다() {
        when(mapper.HolidayList(anyMap())).thenReturn(List.of(Map.of("holiday_date", "2030-01-01")));
        assertEquals(Map.of(), service.recruitmentJoinWindow(LocalDate.parse("2029-12-29")));
        assertEquals(Map.of(), service.recruitmentJoinWindow(LocalDate.parse("2030-01-01")));
    }
}
