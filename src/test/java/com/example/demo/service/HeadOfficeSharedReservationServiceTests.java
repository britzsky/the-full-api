package com.example.demo.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.util.*;
import com.example.demo.mapper.HeadOfficeMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

// 본사 공유물 예약 저장 규칙(겹침·본인 확인·삭제 제한·운행일지 검사·차량 km 반영)을 검증합니다.
class HeadOfficeSharedReservationServiceTests {
    private final HeadOfficeMapper mapper = mock(HeadOfficeMapper.class);
    private final HeadOfficeService service = new HeadOfficeService(mapper, null, null);

    // 회의실 신규 예약 요청 기본값
    private Map<String, Object> room() {
        return new HashMap<>(Map.of("resource_type", "ROOM", "resource_key", "ROOM_BIG", "title", "주간회의",
                "start_dt", "2026-12-07 09:00", "end_dt", "2026-12-07 10:00", "user_name", "이원우",
                "user_id", "ww1", "user_name_login", "이원우"));
    }

    // 운행일지를 붙인 차량 예약 요청
    private Map<String, Object> car(Object before, Object after) {
        Map<String, Object> p = room();
        p.put("resource_type", "CAR");
        p.put("resource_key", "31수8526");
        p.put("end_dt", "2026-12-07 16:50");
        p.put("before_km", before);
        p.put("after_km", after);
        p.put("business_km", 0);
        return p;
    }

    @Test
    void 새예약을저장한다() {
        Map<String, Object> p = room();
        service.SharedReservationSave(p);
        verify(mapper).SharedReservationSave(p);
        assertEquals("ww1", p.get("reg_user_id"));
        assertEquals("이원우", p.get("reg_user_name"));
        verify(mapper, never()).SharedDriveLogSave(anyMap());
        verify(mapper, never()).SharedCarMileageUpsert(anyMap());
    }

    // 화면에서 비운 숫자 칸("")은 정수 칸 저장 오류가 나지 않도록 null로 저장한다.
    @Test
    void 비운사용예상인원은null로저장한다() {
        Map<String, Object> p = room();
        p.put("people_cnt", "");
        service.SharedReservationSave(p);
        assertNull(p.get("people_cnt"));
    }

    @Test
    void 겹치는예약이있으면막는다() {
        when(mapper.SharedReservationOverlap(anyMap())).thenReturn(Map.of("title", "회의",
                "start_dt", "2026-12-07 09:00", "end_dt", "2026-12-07 10:00", "user_name", "김"));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> service.SharedReservationSave(room()));
        assertTrue(e.getMessage().contains("이미 예약이 있습니다"));
        verify(mapper, never()).SharedReservationSave(anyMap());
    }

    @Test
    void 종료가시작보다늦지않으면막는다() {
        Map<String, Object> p = room();
        p.put("end_dt", "2026-12-07 09:00");
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> service.SharedReservationSave(p));
        assertEquals("종료 시각은 시작 시각보다 늦어야 합니다.", e.getMessage());
    }

    @Test
    void 다른사람예약은수정할수없다() {
        when(mapper.SharedReservationDetail(anyMap())).thenReturn(new HashMap<>(Map.of("reservation_id", 5, "reg_user_id", "kim")));
        Map<String, Object> p = room();
        p.put("reservation_id", 5);
        p.put("user_id", "lee");
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> service.SharedReservationSave(p));
        assertEquals("본인이 등록한 예약만 수정·삭제할 수 있습니다.", e.getMessage());
    }

    @Test
    void 운행일지가있는예약은삭제할수없다() {
        when(mapper.SharedReservationDetail(anyMap())).thenReturn(new HashMap<>(Map.of("reservation_id", 5, "reg_user_id", "ww1", "after_km", 12410)));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.SharedReservationSave(new HashMap<>(Map.of("reservation_id", 5, "user_id", "ww1", "del_yn", "Y"))));
        assertEquals("운행일지가 등록된 예약은 삭제할 수 없습니다.", e.getMessage());
        verify(mapper, never()).SharedReservationSave(anyMap());
    }

    @Test
    void 삭제는기존행에삭제표시만해서저장한다() {
        Map<String, Object> saved = new HashMap<>(Map.of("reservation_id", 5, "reg_user_id", "ww1", "title", "주간회의", "del_yn", "N"));
        when(mapper.SharedReservationDetail(anyMap())).thenReturn(saved);
        service.SharedReservationSave(new HashMap<>(Map.of("reservation_id", 5, "user_id", "ww1", "del_yn", "Y")));
        ArgumentCaptor<Map<String, Object>> row = ArgumentCaptor.forClass(Map.class);
        verify(mapper).SharedReservationSave(row.capture());
        assertEquals("Y", row.getValue().get("del_yn"));
        assertEquals("주간회의", row.getValue().get("title"));
        verify(mapper, never()).SharedReservationOverlap(anyMap());
    }

    @Test
    void 주행후km가주행전보다작으면막는다() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> service.SharedReservationSave(car(12410, 12400)));
        assertEquals("주행 후 계기판 거리는 주행 전보다 작을 수 없습니다.", e.getMessage());
    }

    @Test
    void 출퇴근용업무용이모두비면막는다() {
        Map<String, Object> p = car(12340, 12410);
        p.remove("business_km");
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> service.SharedReservationSave(p));
        assertEquals("출퇴근용 또는 일반 업무용 중 하나는 입력해 주세요.", e.getMessage());
    }

    // 운행일지 계기판 사진을 바꿔 저장하면 법인차량 관리에 남은 이전 사진 기록을 지운다 (같은 사진 두 장 방지)
    @Test
    void 계기판사진을바꾸면이전사진기록을지운다() {
        when(mapper.SharedReservationDetail(anyMap())).thenReturn(new HashMap<>(Map.of("reservation_id", 4,
                "reg_user_id", "ww1", "before_image", "/image/car/old_before.jpg", "after_image", "/image/car/same_after.jpg")));
        Map<String, Object> p = car(12340, 12410);
        p.put("reservation_id", 4);
        p.put("business_km", 70);
        p.put("before_image", "/image/car/new_before.jpg");
        p.put("after_image", "/image/car/same_after.jpg");
        service.SharedReservationSave(p);
        verify(mapper).SharedCarImageDelete(Map.of("exterior_image", "/image/car/old_before.jpg"));
        verify(mapper, never()).SharedCarImageDelete(Map.of("exterior_image", "/image/car/same_after.jpg"));
    }

    // 예약·운행일지 저장 모두 로그인 아이디(user_id)가 없으면 저장하지 않는다
    @Test
    void 아이디가없으면예약과운행일지를저장하지않는다() {
        for (Map<String, Object> p : List.of(room(), car(12340, 12410))) {
            p.put("user_id", "");
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> service.SharedReservationSave(p));
            assertEquals("로그인 정보가 없습니다. 다시 로그인해 주세요.", e.getMessage());
        }
        verify(mapper, never()).SharedReservationSave(anyMap());
    }

    // 출퇴근용 + 일반 업무용 합계는 주행거리(주행 후 − 주행 전)와 같아야 한다
    @Test
    void 출퇴근용업무용합계가주행거리와다르면막는다() {
        Map<String, Object> p = car(12340, 12410);
        p.put("commute_km", 30);
        p.put("business_km", 30);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> service.SharedReservationSave(p));
        assertEquals("출퇴근용과 일반 업무용을 더한 거리(60km)가 주행거리(70km)와 같아야 합니다.", e.getMessage());
    }

    // 운행일지 유류비·통행료·기타 비용은 쉼표 붙은 금액도 정수로 저장하고 빈 칸은 null
    @Test
    void 운행비용은정수로저장하고빈칸은null() {
        Map<String, Object> p = car(12340, 12410);
        p.put("business_km", 70);
        p.put("fuel_cost", "52,000");
        p.put("toll_cost", 3500);
        p.put("etc_cost", "");
        service.SharedReservationSave(p);
        assertEquals(52000, p.get("fuel_cost"));
        assertEquals(3500, p.get("toll_cost"));
        assertNull(p.get("etc_cost"));
    }

    @Test
    void 주행거리0km는허용하고차량km를반영한다() {
        Map<String, Object> p = car("12410", 12410);
        when(mapper.SharedReservationSave(same(p))).thenAnswer(invocation -> {
            p.put("reservation_id", 12);
            return 1;
        });

        service.SharedReservationSave(p);

        var order = inOrder(mapper);
        order.verify(mapper).SharedReservationSave(same(p));
        order.verify(mapper).SharedDriveLogSave(argThat(row -> Objects.equals(row.get("reservation_id"), 12)));
        verify(mapper).SharedCarMileageUpsert(Map.of("car_number", "31수8526", "service_dt", "2026-12-07",
                "mileage", 12410, "user_id", "ww1"));
    }

    @Test
    void 예약정보만수정하면운행일지사진을보존한다() {
        Map<String, Object> p = car(null, null);
        p.put("reservation_id", 4);
        when(mapper.SharedReservationDetail(anyMap())).thenReturn(new HashMap<>(Map.of(
                "reservation_id", 4, "reg_user_id", "ww1", "after_km", 12410,
                "before_image", "/image/car/before.jpg", "after_image", "/image/car/after.jpg")));

        service.SharedReservationSave(p);

        verify(mapper).SharedReservationSave(p);
        verify(mapper, never()).SharedDriveLogSave(anyMap());
        verify(mapper, never()).SharedCarImageDelete(anyMap());
    }

    @Test
    void 매퍼XML에공유물예약쿼리가있다() throws Exception {
        org.apache.ibatis.session.Configuration config = new org.apache.ibatis.session.Configuration();
        String resource = "mybatis-mapper/HeadOfficeMapper.xml";
        try (java.io.InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(input);
            new org.apache.ibatis.builder.xml.XMLMapperBuilder(input, config, resource, config.getSqlFragments()).parse();
        }
        for (String name : List.of("SharedReservationList", "SharedReservationOverlap", "SharedReservationDetail",
                "SharedReservationSave", "SharedDriveLogSave", "SharedCarMileageUpsert", "SharedResourceList", "SharedResourceSave",
                "SharedResourceFutureCount", "SharedCarImageDelete")) {
            assertTrue(config.hasStatement("com.example.demo.mapper.HeadOfficeMapper." + name), name);
        }
    }

    // 공유물 관리 저장 요청 한 행 (회의실·휴게실)
    private Map<String, Object> place(Object id, String type, String name, String delYn) {
        Map<String, Object> row = new HashMap<>();
        row.put("resource_id", id);
        row.put("resource_type", type);
        row.put("resource_name", name);
        row.put("del_yn", delYn);
        return row;
    }

    private Map<String, Object> places(Map<String, Object>... rows) {
        return new HashMap<>(Map.of("user_id", "ww1", "rows", new ArrayList<>(List.of(rows))));
    }

    @Test
    void 공유물목록을화면순서대로저장한다() {
        Map<String, Object> big = place(1, "ROOM", "대회의실", "N");
        Map<String, Object> added = place(null, "REST", " 휴게실 ", "N");
        service.SharedResourceSave(places(big, added));
        verify(mapper).SharedResourceSave(big);
        verify(mapper).SharedResourceSave(added);
        assertEquals(1, big.get("sort_no"));
        assertEquals(2, added.get("sort_no"));
        assertEquals("휴게실", added.get("resource_name"));
        assertEquals("ww1", added.get("user_id"));
    }

    @Test
    void 공유물이름이비면막는다() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.SharedResourceSave(places(place(null, "ROOM", " ", "N"))));
        assertEquals("공유물 이름을 입력해 주세요.", e.getMessage());
        verify(mapper, never()).SharedResourceSave(anyMap());
    }

    @Test
    void 남은예약이있는공유물은삭제를막는다() {
        when(mapper.SharedResourceFutureCount(anyMap())).thenReturn(2);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.SharedResourceSave(places(place(3, "ROOM", "소회의실B", "Y"))));
        assertEquals("소회의실B에 오늘 이후 예약이 있어 삭제할 수 없습니다.", e.getMessage());
        verify(mapper, never()).SharedResourceSave(anyMap());
    }

    @Test
    void 예약이없는공유물은삭제표시로저장한다() {
        Map<String, Object> rest = place(4, "REST", "휴게실", "Y");
        service.SharedResourceSave(places(rest));
        verify(mapper).SharedResourceSave(rest);
        assertEquals(0, rest.get("sort_no"));
    }
}
