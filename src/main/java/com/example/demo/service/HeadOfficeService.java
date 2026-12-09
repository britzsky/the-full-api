package com.example.demo.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.demo.mapper.HeadOfficeMapper;
import com.example.demo.mapper.OperateMapper;

@Service
public class HeadOfficeService {

	// 개인구매(FR) 후첨 또는 2차 결재를 진행할 수 없을 때 안내 문구를 전달하는 예외 (매핑 없음/영수증 미첨부/반영 오류)
	public static class PersonPurchaseTallyException extends RuntimeException {
		public PersonPurchaseTallyException(String message) {
			super(message);
		}
	}

	HeadOfficeMapper headOfficeMapper;
	OperateMapper operateMapper;
	AccountService accountService;

	public HeadOfficeService(HeadOfficeMapper userMapper, OperateMapper operateMapper, AccountService accountService) {
		this.headOfficeMapper = userMapper;
		this.operateMapper = operateMapper;
		this.accountService = accountService;
	}

	// 본사 -> 주간식단 저장
	public int WeekMenuSave(Map<String, Object> paramMap) {
		return headOfficeMapper.WeekMenuSave(paramMap);
	};

	// 본사 -> 주간식단 목록 조회
	public List<Map<String, Object>> WeekMenuList(Map<String, Object> paramMap) {
		return headOfficeMapper.WeekMenuList(paramMap);
	}

	// 본사 -> 주간식단 오늘 조회
	public List<Map<String, Object>> WeekMenuTodayList(Map<String, Object> paramMap) {
		return headOfficeMapper.WeekMenuTodayList(paramMap);
	}

	// 본사 -> 이벤트 저장
	public int EventSave(Map<String, Object> paramMap) {
		return headOfficeMapper.EventSave(paramMap);
	};

	// 본사 -> 이벤트 목록 조회
	public List<Map<String, Object>> EventList(Map<String, Object> paramMap) {
		return headOfficeMapper.EventList(paramMap);
	}

	// 본사 관리 -> 공유물 예약: 조회 기간(from_dt~to_dt)과 겹치는 예약 목록 조회
	public List<Map<String, Object>> SharedReservationList(Map<String, Object> paramMap) {
		return headOfficeMapper.SharedReservationList(paramMap);
	}

	// 본사 관리 -> 공유물 예약: 운행일지 직전 km 조회 (같은 차량이면서 이 예약 시작 이전에 끝난 가장 최근 운행)
	public Map<String, Object> SharedLastDriveKm(Map<String, Object> paramMap) {
		return headOfficeMapper.SharedLastDriveKm(paramMap);
	}

	// 본사 관리 -> 공유물 예약: 등록·수정·삭제·운행일지 저장
	// 기존 건은 신청자 본인만, 삭제는 운행일지가 없을 때만, 저장 전 같은 공유물 시간 겹침을 막고
	// 차량 운행일지가 있으면 주행 후 km를 법인차량 관리의 예약 종료일 기록에 반영한다.
	@Transactional(rollbackFor = Exception.class)
	public void SharedReservationSave(Map<String, Object> paramMap) {
		String userId = text(paramMap.get("user_id"));
		// 예약·운행일지 모두 로그인 아이디가 있어야 저장 (신청자·수정 권한 기준)
		if (userId.isEmpty())
			throw new IllegalArgumentException("로그인 정보가 없습니다. 다시 로그인해 주세요.");
		Object reservationId = paramMap.get("reservation_id");
		// 수정·운행일지 저장이면 저장 전 기존 행 (신규 예약이면 null)
		Map<String, Object> saved = null;
		if (reservationId != null && !text(reservationId).isEmpty()) {
			saved = headOfficeMapper.SharedReservationDetail(Map.of("reservation_id", reservationId));
			if (saved == null)
				throw new IllegalArgumentException("예약을 찾을 수 없습니다.");
			if (!text(saved.get("reg_user_id")).equals(userId)) {
				throw new IllegalArgumentException("본인이 등록한 예약만 수정·삭제할 수 있습니다.");
			}
			if ("Y".equals(paramMap.get("del_yn"))) {
				if (saved.get("after_km") != null)
					throw new IllegalArgumentException("운행일지가 등록된 예약은 삭제할 수 없습니다.");
				saved.put("del_yn", "Y");
				headOfficeMapper.SharedReservationSave(saved);
				return;
			}
		} else {
			paramMap.put("reservation_id", null);
			paramMap.put("reg_user_id", userId);
			paramMap.put("reg_user_name", paramMap.get("user_name_login"));
		}
		paramMap.put("del_yn", "N");

		for (String key : List.of("title", "user_name", "resource_type", "resource_key", "start_dt", "end_dt")) {
			if (text(paramMap.get(key)).isEmpty())
				throw new IllegalArgumentException("필수 항목을 입력해 주세요.");
		}
		String startDt = text(paramMap.get("start_dt"));
		String endDt = text(paramMap.get("end_dt"));
		if (startDt.compareTo(endDt) >= 0)
			throw new IllegalArgumentException("종료 시각은 시작 시각보다 늦어야 합니다.");

		// 사용예상인원·운행일지 km·비용(원) 칸은 숫자·쉼표 붙은 숫자 문자열 모두 받아 정수로 맞춘다 (빈 값은 null)
		for (String key : List.of("people_cnt", "before_km", "after_km", "commute_km", "business_km",
				"fuel_cost", "toll_cost", "etc_cost")) {
			paramMap.put(key, toKm(paramMap.get(key)));
		}
		Integer afterKm = (Integer) paramMap.get("after_km");
		boolean vehicleReservation = "CAR".equals(paramMap.get("resource_type"));
		if (afterKm != null) {
			if (!vehicleReservation)
				throw new IllegalArgumentException("법인차량 예약에만 운행일지를 등록할 수 있습니다.");
			Integer beforeKm = (Integer) paramMap.get("before_km");
			if (beforeKm == null)
				throw new IllegalArgumentException("주행 전 계기판 거리를 입력해 주세요.");
			if (afterKm < beforeKm)
				throw new IllegalArgumentException("주행 후 계기판 거리는 주행 전보다 작을 수 없습니다.");
			if (paramMap.get("commute_km") == null && paramMap.get("business_km") == null) {
				throw new IllegalArgumentException("출퇴근용 또는 일반 업무용 중 하나는 입력해 주세요.");
			}
			// 출퇴근용 + 일반 업무용(빈 칸은 0) 합계가 주행거리와 같아야 함
			Integer commuteKm = (Integer) paramMap.get("commute_km");
			Integer businessKm = (Integer) paramMap.get("business_km");
			int sum = (commuteKm == null ? 0 : commuteKm) + (businessKm == null ? 0 : businessKm);
			if (sum != afterKm - beforeKm) {
				throw new IllegalArgumentException("출퇴근용과 일반 업무용을 더한 거리(" + sum + "km)가 주행거리("
						+ (afterKm - beforeKm) + "km)와 같아야 합니다.");
			}
		}

		Map<String, Object> overlap = headOfficeMapper.SharedReservationOverlap(paramMap);
		if (overlap != null && !overlap.isEmpty()) {
			throw new IllegalArgumentException("같은 시간에 이미 예약이 있습니다. (" + overlap.get("start_dt") + "~"
					+ overlap.get("end_dt") + " " + overlap.get("title") + ", " + overlap.get("user_name") + ")");
		}
		headOfficeMapper.SharedReservationSave(paramMap);

		if (afterKm != null) {
			headOfficeMapper.SharedDriveLogSave(paramMap);
			// 계기판 사진을 바꿔 저장하면 법인차량 관리의 이전 사진 기록을 지운다.
			if (saved != null) {
				for (String key : List.of("before_image", "after_image")) {
					String oldImage = text(saved.get(key));
					if (!oldImage.isEmpty() && !oldImage.equals(text(paramMap.get(key)))) {
						headOfficeMapper.SharedCarImageDelete(Map.of("exterior_image", oldImage));
					}
				}
			}
		}

		// 예약 시각만 수정해도 연결된 운행일지의 km를 해당 종료일에 반영한다.
		Integer mileage = afterKm;
		if (mileage == null && saved != null)
			mileage = toKm(saved.get("after_km"));
		if (vehicleReservation && mileage != null) {
			headOfficeMapper.SharedCarMileageUpsert(Map.of("car_number", paramMap.get("resource_key"),
					"service_dt", endDt.substring(0, 10), "mileage", mileage, "user_id", userId));
		}
	}

	// 본사 관리 -> 공유물 관리: 사용 중인 회의실·휴게실 목록 조회
	public List<Map<String, Object>> SharedResourceList(Map<String, Object> paramMap) {
		return headOfficeMapper.SharedResourceList(paramMap);
	}

	// 본사 관리 -> 공유물 관리: 모달의 회의실·휴게실 목록(rows)을 화면 순서대로 저장
	// 삭제 표시(del_yn=Y) 행은 남은 예약이 없을 때만 저장하고, 새 행은 resource_id 없이 등록한다.
	@SuppressWarnings("unchecked")
	@Transactional(rollbackFor = Exception.class)
	public void SharedResourceSave(Map<String, Object> paramMap) {
		String userId = text(paramMap.get("user_id"));
		int sortNo = 0;
		for (Map<String, Object> row : (List<Map<String, Object>>) paramMap.get("rows")) {
			boolean delete = "Y".equals(row.get("del_yn"));
			String name = text(row.get("resource_name"));
			if (!List.of("ROOM", "REST").contains(text(row.get("resource_type")))) {
				throw new IllegalArgumentException("분류를 선택해 주세요.");
			}
			if (name.isEmpty())
				throw new IllegalArgumentException("공유물 이름을 입력해 주세요.");
			if (delete && headOfficeMapper.SharedResourceFutureCount(row) > 0) {
				throw new IllegalArgumentException(name + "에 오늘 이후 예약이 있어 삭제할 수 없습니다.");
			}
			row.put("resource_name", name);
			row.put("del_yn", delete ? "Y" : "N");
			row.put("sort_no", delete ? 0 : ++sortNo);
			row.put("user_id", userId);
			headOfficeMapper.SharedResourceSave(row);
		}
	}

	// 요청 값을 앞뒤 공백 없는 문자열로 바꾼다 (null은 빈 문자열)
	private static String text(Object value) {
		return value == null ? "" : String.valueOf(value).trim();
	}

	// km 입력값(숫자 또는 "12,410" 같은 문자열)을 정수로 바꾼다 (빈 값은 null)
	private static Integer toKm(Object value) {
		String s = text(value).replace(",", "");
		if (s.isEmpty())
			return null;
		return (int) Math.round(Double.parseDouble(s));
	}

	// 본사 -> 인원카운팅 목록 조회
	public List<Map<String, Object>> PeopleCountingList(Map<String, Object> paramMap) {
		return headOfficeMapper.PeopleCountingList(paramMap);
	}

	// 본사 -> 손익표 저장
	public int ProfitLossTableSave(Map<String, Object> paramMap) {
		return headOfficeMapper.ProfitLossTableSave(paramMap);
	}

	// 본사 -> 인건비 엑셀 일괄 저장
	public int PersonCostExcelSave(Map<String, Object> paramMap) {
		return headOfficeMapper.PersonCostExcelSave(paramMap);
	}

	// 본사 -> 손익표 인건비 조회
	public Map<String, Object> getProfitLossPersonCost(Map<String, Object> paramMap) {
		return headOfficeMapper.getProfitLossPersonCost(paramMap);
	}

	// 본사 -> 인건비 변경 히스토리 저장
	public int savePersonCostHistory(Map<String, Object> paramMap) {
		return headOfficeMapper.savePersonCostHistory(paramMap);
	}

	// 본사 -> 손익표 목록 조회
	public List<Map<String, Object>> ProfitLossTableList(Map<String, Object> paramMap) {
		return headOfficeMapper.ProfitLossTableList(paramMap);
	}

	// 본사 -> 손익표 엑셀 다운
	public List<Map<String, Object>> ExcelDownProfitLossTableList(Map<String, Object> paramMap) {
		return headOfficeMapper.ExcelDownProfitLossTableList(paramMap);
	}

	// 본사 -> 손익표 월별 엑셀 다운
	public List<Map<String, Object>> ExcelDownMonthProfitLossTableList(Map<String, Object> paramMap) {
		return headOfficeMapper.ExcelDownMonthProfitLossTableList(paramMap);
	}

	// 본사 -> 손익표 합계 저장
	public void ProfitLossTotalSave(Map<String, Object> paramMap) {
		headOfficeMapper.ProfitLossTotalSave(paramMap);
	}

	// 본사 -> 회계관리 목록 조회
	public List<Map<String, Object>> AccountManagermentTableList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = headOfficeMapper.AccountManagermentTableList(paramMap);
		return resultList;
	}

	// 본사 -> 회계관리 -> 손익표 합계/예산/소모품 예산 누계를 한 번에 갱신
	@Transactional(rollbackFor = Exception.class) // 전체 업무 트랜잭션 관리
	public int processProfitLoss(Map<String, Object> param) {

		int result = 0;

		// 손익표 합계 + 예산 동시 저장 호출
		param.put("result", 0); // OUT 값 초기화
		headOfficeMapper.ProfitLossTotalSave(param);

		// OUT 값 확인
		result = (int) param.get("result");
		if (result != 1) {
			throw new RuntimeException("ProfitLossTotalSave 저장 실패");
		}

		// 예산 합계 저장 호출
		param.put("result", 0); // OUT 값 초기화
		operateMapper.BudgetTotalSave(param);

		// OUT 값 확인
		result = (int) param.get("result");
		if (result != 1) {
			throw new RuntimeException("BudgetTotalSave 저장 실패");
		}

		// 소모품 예산 누계 저장 (ProfitLossTotalSave로 etc_cost 확정 후 실행)
		param.put("result", 0);
		operateMapper.SuppliesBudgetSave(param);
		result = (int) param.get("result");
		if (result != 1) {
			throw new RuntimeException("❌ SuppliesBudgetSave 프로시저 실패");
		}

		return 1; // 전체 성공
	}

	// 본사 -> 회계관리 -> 구매맵핑
	public List<Map<String, Object>> AccountMappingPurchaseList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = headOfficeMapper.AccountMappingPurchaseList(paramMap);
		return resultList;
	}

	// 본사 -> 회계관리 -> 구매맵핑(날짜별 상세)
	public List<Map<String, Object>> AccountMappingPurchaseDetailList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = headOfficeMapper.AccountMappingPurchaseDetailList(paramMap);
		return resultList;
	}

	// 본사 -> 적립금 관리 -> 거래처별 적립금 사용 내역 조회
	public List<Map<String, Object>> ReserveFundUseList(Map<String, Object> paramMap) {
		return headOfficeMapper.ReserveFundUseList(paramMap);
	}

	// 본사 -> 적립금 관리 -> 적립금 사용 내역 등록/수정/삭제(upsert)
	public int ReserveFundUseSave(Map<String, Object> paramMap) {
		return headOfficeMapper.ReserveFundUseSave(paramMap);
	}

	// 본사 -> 전자결재 관리 -> 전자결재 문서타입 목록 조회
	public List<Map<String, Object>> HeadOfficeElectronicPaymentTypeList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = headOfficeMapper.HeadOfficeElectronicPaymentTypeList(paramMap);
		return resultList;
	}

	// 본사 -> 전자결재 관리 -> 결재 문서 목록 조회
	public List<Map<String, Object>> HeadOfficeElectronicPaymentList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = headOfficeMapper.HeadOfficeElectronicPaymentList(paramMap);
		return resultList;
	}

	// 본사 -> 전자결재 관리 -> 구매요청 품의서 메인 저장(전자결재 main table)
	public int HeadOfficeElectronicPaymentSave(Map<String, Object> paramMap) {
		return headOfficeMapper.HeadOfficeElectronicPaymentSave(paramMap);
	};

	// 본사 -> 전자결재 관리 -> 구매요청 품의서 품목 저장(구매요청 item table)
	public int HeadOfficePurchaseRequestSave(Map<String, Object> paramMap) {
		return headOfficeMapper.HeadOfficePurchaseRequestSave(paramMap);
	};

	// 본사 -> 전자결재 관리 -> 결재 문서 메인 저장
	public int ElectronicPaymentSave(Map<String, Object> paramMap) {
		return headOfficeMapper.ElectronicPaymentSave(paramMap);
	}

	// 본사 -> 전자결재 관리 -> 문서번호 기준 구매요청 품목 삭제
	public int HeadOfficePurchaseRequestDeleteByPaymentId(Map<String, Object> paramMap) {
		return headOfficeMapper.HeadOfficePurchaseRequestDeleteByPaymentId(paramMap);
	}

	// 본사 -> 전자결재 관리 -> 품목 일괄 저장(반복)
	public int HeadOfficePurchaseRequestBulkSave(Map<String, Object> paramMap) {
		return headOfficeMapper.HeadOfficePurchaseRequestBulkSave(paramMap);
	}

	// 본사 -> 전자결재 관리 -> 문서번호 기준 기안서 본문 삭제
	public int HeadOfficeDraftDeleteByPaymentId(Map<String, Object> paramMap) {
		return headOfficeMapper.HeadOfficeDraftDeleteByPaymentId(paramMap);
	}

	// 본사 -> 전자결재 관리 -> 기안서 본문 저장
	public int HeadOfficeDraftSave(Map<String, Object> paramMap) {
		return headOfficeMapper.HeadOfficeDraftSave(paramMap);
	}

	// 본사 -> 전자결재 관리 -> 문서번호 기준 지출결의서 본문 삭제
	public int HeadOfficePaymentDocDeleteByPaymentId(Map<String, Object> paramMap) {
		return headOfficeMapper.HeadOfficePaymentDocDeleteByPaymentId(paramMap);
	}

	// 본사 -> 전자결재 관리 -> 지출결의서 본문 저장
	public int HeadOfficePaymentDocSave(Map<String, Object> paramMap) {
		return headOfficeMapper.HeadOfficePaymentDocSave(paramMap);
	}

	// 본사 -> 전자결재 관리 -> 첨부파일 목록 조회
	public List<Map<String, Object>> ElectronicPaymentFileList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = headOfficeMapper.ElectronicPaymentFileList(paramMap);
		return resultList;
	}

	// 본사 -> 전자결재 관리 -> 첨부파일 삭제
	public int ElectronicPaymentFileDelete(Map<String, Object> paramMap) {
		return headOfficeMapper.ElectronicPaymentFileDelete(paramMap);
	}

	// 본사 -> 전자결재 관리 -> 첨부파일 최대 image_order + 1 반환
	public int GetNextElectronicPaymentImageOrder(String paymentId) {
		Map<String, Object> paramMap = new java.util.HashMap<>();
		paramMap.put("payment_id", paymentId);
		Integer maxOrder = headOfficeMapper.GetMaxElectronicPaymentImageOrder(paramMap);
		return maxOrder == null ? 1 : maxOrder + 1;
	}

	// 본사 -> 전자결재 관리 -> 첨부파일 저장
	public void SaveElectronicPaymentFile(Map<String, Object> paramMap) {
		headOfficeMapper.SaveElectronicPaymentFile(paramMap);
	}

	// 본사 -> 전자결재 관리 -> 내문서/결재대기 목록 조회
	public List<Map<String, Object>> ElectronicPaymentManageList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = headOfficeMapper.ElectronicPaymentManageList(paramMap);
		return resultList;
	}

	// 본사 -> 전자결재 관리 -> 문서 메인 조회
	public Map<String, Object> ElectronicPaymentManageMain(Map<String, Object> paramMap) {
		return headOfficeMapper.ElectronicPaymentManageMain(paramMap);
	}

	// 본사 -> 전자결재 관리 -> 문서 품목 조회
	public List<Map<String, Object>> ElectronicPaymentManageItems(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = headOfficeMapper.ElectronicPaymentManageItems(paramMap);
		return resultList;
	}

	// 본사 -> 전자결재 관리 -> 결재/반려 저장 (팀장→결재자→대표 순으로 시도)
	// - 개인구매(FR) 2차 결재 시 후첨된 품목을 개인구매 매입집계·집계표에 반영한다.
	// - 거래처에 개인구매(1008) 연결이 없거나 영수증이 빠진 품목이 있으면 결재를 롤백하고 안내한다.
	@Transactional(rollbackFor = Exception.class)
	public int ElectronicPaymentManageSignSave(Map<String, Object> paramMap) {
		// [자동반려] 머리말은 월말 자동 반려 스케줄러 전용이라 결재자가 직접 입력하는 의견에는 쓸 수 없다.
		Object comment = paramMap.get("comment");
		if (comment != null && String.valueOf(comment).trim().startsWith("[자동반려]"))
			throw new PersonPurchaseTallyException("의견은 [자동반려]로 시작할 수 없습니다.");

		int iResult = headOfficeMapper.ElectronicPaymentManageTmSignSave(paramMap);
		if (iResult > 0)
			return iResult;

		iResult = headOfficeMapper.ElectronicPaymentManageCeoSignSave(paramMap);
		if (iResult > 0)
			return iResult;

		iResult = headOfficeMapper.ElectronicPaymentManagePayerSignSave(paramMap);
		if (iResult > 0 && "4".equals(String.valueOf(paramMap.get("action_status")))) {
			Map<String, Object> main = headOfficeMapper.ElectronicPaymentFrTallyMain(paramMap);
			if (main != null && "FR".equals(String.valueOf(main.get("doc_type")))) {
				// 상신한 달이 지난 개인구매는 2차 결재 불가 (마감된 달의 집계표에 반영되는 것을 막음)
				String regMonth = String.valueOf(main.get("reg_month"));
				if (!regMonth.equals(LocalDate.now(ZoneId.of("Asia/Seoul")).toString().substring(0, 7)))
					throw new PersonPurchaseTallyException(
							"상신한 달(" + regMonth + ")이 지난 개인구매 문서는 결재할 수 없습니다. 반려 처리해 주세요.");
				checkPersonPurchaseMapping(main);
				List<Map<String, Object>> items = headOfficeMapper.ElectronicPaymentFrReceiptItemList(paramMap);
				for (Map<String, Object> item : items) {
					if (item.get("sale_id") == null || String.valueOf(item.get("sale_id")).trim().isEmpty())
						throw new PersonPurchaseTallyException(
								"구매일자와 영수증이 첨부되지 않은 품목이 있습니다. 기안자가 후첨한 뒤 결재해 주세요.");
				}
				reflectPersonPurchaseTally(main, items);
			}
		}
		return iResult;
	}

	// 현장 -> 구매요청 -> 1차 결재가 끝난 개인구매(FR) 문서의 품목들에 구매일자·구매자·영수증을 일괄 후첨한다.
	// - 품목에 saleDate/buyer/receipt_image/sale_id 저장(이후 수정 불가), 매입집계 반영은 2차 결재 시 처리
	// - 이미 최종 결재된 문서는 2차 결재 시점이 지났으므로 후첨 즉시 매입집계에 반영
	// - 한 품목이라도 실패하면 전체 롤백 (일부만 저장되지 않음)
	@Transactional(rollbackFor = Exception.class)
	public void PersonPurchaseReceiptSaveAll(Map<String, Object> paramMap, List<Map<String, Object>> rows) {
		Map<String, Object> main = headOfficeMapper.ElectronicPaymentFrTallyMain(paramMap);
		if (main == null || !"FR".equals(String.valueOf(main.get("doc_type"))))
			throw new PersonPurchaseTallyException("개인구매 문서를 찾을 수 없습니다.");
		if (!String.valueOf(paramMap.get("user_id")).equals(String.valueOf(main.get("reg_user_id"))))
			throw new PersonPurchaseTallyException("본인이 상신한 문서만 영수증을 첨부할 수 있습니다.");
		String status = String.valueOf(main.get("status"));
		boolean finalApproved = "4".equals(status);
		if (!finalApproved && (!"4".equals(String.valueOf(main.get("tm_sign"))) || "3".equals(status)))
			throw new PersonPurchaseTallyException("1차 결재가 완료된 후에 구매일자와 영수증을 첨부할 수 있습니다.");
		// 후첨은 상신한 달 말일 23:59까지만 가능 (월 마감 후 지난달 매입이 들어가는 것을 막음)
		LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));
		String regMonth = String.valueOf(main.get("reg_month"));
		if (!regMonth.equals(today.toString().substring(0, 7)))
			throw new PersonPurchaseTallyException("상신한 달(" + regMonth + ")이 지나 구매일자와 영수증을 첨부할 수 없습니다.");
		checkPersonPurchaseMapping(main);

		// 이미 최종 결재된 문서에서 즉시 매입집계에 반영할 품목
		List<Map<String, Object>> reflectItems = new ArrayList<>();

		for (Map<String, Object> row : rows) {
			Map<String, Object> itemParam = new HashMap<>(row);
			itemParam.put("payment_id", paramMap.get("payment_id"));

			Map<String, Object> item = headOfficeMapper.ElectronicPaymentFrReceiptItem(itemParam);
			if (item == null)
				throw new PersonPurchaseTallyException("품목을 찾을 수 없습니다. 화면을 새로고침해 주세요.");
			if (item.get("sale_id") != null && !String.valueOf(item.get("sale_id")).trim().isEmpty())
				throw new PersonPurchaseTallyException(
						"'" + item.get("item_name") + "' 품목은 이미 저장되었습니다. 화면을 새로고침해 주세요.");

			// 구매일자는 상신한 달 안에서 오늘까지만 허용
			LocalDate saleDate;
			try {
				saleDate = LocalDate.parse(String.valueOf(row.get("saleDate")));
			} catch (RuntimeException e) {
				throw new PersonPurchaseTallyException("'" + item.get("item_name") + "' 품목의 구매일자 형식이 올바르지 않습니다.");
			}
			if (!regMonth.equals(saleDate.toString().substring(0, 7)) || saleDate.isAfter(today))
				throw new PersonPurchaseTallyException(
						"'" + item.get("item_name") + "' 품목의 구매일자는 " + regMonth + "월 안에서 오늘까지만 입력할 수 있습니다.");

			try {
				if (headOfficeMapper.ElectronicPaymentFrReceiptItemSave(itemParam) == 0)
					throw new IllegalStateException("품목 후첨 정보 저장 실패: " + row.get("item_idx"));
			} catch (RuntimeException e) {
				e.printStackTrace();
				throw new PersonPurchaseTallyException(
						"구매일자와 영수증 저장 중 오류가 발생해 저장이 취소되었습니다. 관리자에게 문의해 주세요.");
			}

			Map<String, Object> reflectItem = new HashMap<>(item);
			reflectItem.putAll(row);
			reflectItems.add(reflectItem);
		}

		if (finalApproved)
			reflectPersonPurchaseTally(main, reflectItems);
	}

	// 후첨이 끝난 개인구매(FR) 품목을 개인구매 매입집계에 반영하고 집계표·손익표·예산을 재합산한다.
	// - 품목마다 매입집계 master 1행 저장 후 구매일자별로 한 번씩 재합산
	// - 결제수단·부가세·과세구분은 비워 두고 회계팀이 개인구매 관리에서 입력
	private void reflectPersonPurchaseTally(Map<String, Object> main, List<Map<String, Object>> items) {
		String accountId = String.valueOf(main.get("account_id"));
		String userId = String.valueOf(main.get("reg_user_id"));
		// 재합산할 구매일자 → 그 날짜로 저장한 sale_id (같은 날짜는 한 번만 재합산)
		Map<String, Object> saleIdByDate = new java.util.LinkedHashMap<>();

		try {
			for (Map<String, Object> item : items) {
				String saleDate = String.valueOf(item.get("saleDate"));

				Map<String, Object> tally = new HashMap<>();
				tally.put("account_id", accountId);
				tally.put("sale_id", item.get("sale_id"));
				tally.put("type", 1008);
				tally.put("saleDate", saleDate);
				tally.put("total", toLong(item.get("qty")) * toLong(item.get("price")));
				tally.put("discount", 0);
				tally.put("vat", 0);
				tally.put("taxFree", 0);
				tally.put("tax", 0);
				tally.put("totalCash", 0);
				tally.put("totalCard", 0);
				tally.put("receipt_image", item.get("receipt_image"));
				tally.put("note", item.get("item_name"));
				tally.put("use_name", item.get("use_name"));
				tally.put("user_id", userId);
				tally.put("receipt_type", "UNKNOWN");
				// 후첨 때 입력한 구매자, 구매자 없이 저장된 이전 품목은 기안자 이름
				Object buyer = item.get("buyer");
				tally.put("buyer", buyer == null || String.valueOf(buyer).trim().isEmpty()
						? main.get("user_name")
						: String.valueOf(buyer).trim());
				accountService.AccountPurchaseSave(tally);

				saleIdByDate.put(saleDate, item.get("sale_id"));
			}

			// 구매일자별 거래처·개인구매 타입 하루치 집계표/손익표/예산 재합산
			for (Map.Entry<String, Object> entry : saleIdByDate.entrySet()) {
				LocalDate date = LocalDate.parse(entry.getKey());
				Map<String, Object> syncParam = new HashMap<>();
				syncParam.put("account_id", accountId);
				syncParam.put("sale_id", entry.getValue());
				syncParam.put("type", 1008);
				syncParam.put("saleDate", entry.getKey());
				syncParam.put("year", date.getYear());
				syncParam.put("month", date.getMonthValue());
				syncParam.put("user_id", userId);
				accountService.TallySheetPaymentSave(syncParam);
			}
		} catch (RuntimeException e) {
			e.printStackTrace();
			throw new PersonPurchaseTallyException(
					"개인구매 관리 반영 중 오류가 발생해 처리가 취소되었습니다. 관리자에게 문의해 주세요.");
		}
	}

	// 기안자 거래처에 개인구매(1008) 매핑이 없으면 본사 연결을 안내하는 예외를 던진다.
	private void checkPersonPurchaseMapping(Map<String, Object> main) {
		Object mappingCnt = main.get("mapping_cnt");
		if (mappingCnt == null || Integer.parseInt(String.valueOf(mappingCnt)) == 0) {
			throw new PersonPurchaseTallyException(
					"해당 거래처에 개인구매 연결이 되어 있지 않습니다. 본사에 개인구매 연결을 요청해 주세요.");
		}
	}

	// 숫자/문자 혼합 값을 long으로 변환 (비어 있으면 0)
	private long toLong(Object value) {
		if (value == null)
			return 0L;
		String text = String.valueOf(value).replace(",", "").trim();
		if (text.isEmpty())
			return 0L;
		return (long) Double.parseDouble(text);
	}

	// 본사 -> 전자결재 관리 -> 구매요청품목 저장
	public int ElectronicPaymentItemBuyYnSave(Map<String, Object> paramMap) {
		return headOfficeMapper.ElectronicPaymentItemBuyYnSave(paramMap);
	}

	// 본사 -> 전자결재 관리 -> 구매요청품목 예산포함여부/구매진행여부 저장
	public int ElectronicPaymentItemPurchaseInfoSave(Map<String, Object> paramMap) {
		return headOfficeMapper.ElectronicPaymentItemPurchaseInfoSave(paramMap);
	}

	// 본사 -> 전자결재 알림 목록 조회
	public List<Map<String, Object>> ElectronicPaymentNotificationList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = headOfficeMapper.ElectronicPaymentNotificationList(paramMap);
		return resultList;
	}

	// 본사 -> 전자결재 알림 읽음 처리
	public int ElectronicPaymentNotificationReadSave(Map<String, Object> paramMap) {
		return headOfficeMapper.ElectronicPaymentNotificationReadSave(paramMap);
	}

	// 본사 -> 전자결재 관리 -> 부서별 목록 조회
	public List<Map<String, Object>> HeadOfficeDepartmentList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = headOfficeMapper.HeadOfficeDepartmentList(paramMap);
		return resultList;
	}

	// 본사 -> 전자결재 관리 -> 부서별 전체 사용자 조회
	public List<Map<String, Object>> HeadOfficeUserListByDepartment(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = headOfficeMapper.HeadOfficeUserListByDepartment(paramMap);
		return resultList;
	}

	// 본사 -> 일정관리 -> 영업팀/운영팀/급식사업부 일정 조회
	public List<Map<String, Object>> HeadOfficeScheduleList(Map<String, Object> paramMap) {
		return headOfficeMapper.HeadOfficeScheduleList(paramMap);
	}

	// 본사 -> 일정관리 -> user_ids 배열로 이름 목록 조회
	public String SelectMultiUserNames(String[] userIds) {
		return headOfficeMapper.SelectMultiUserNames(userIds);
	}

	// 본사 -> 공지사항 -> 목록 조회
	public List<Map<String, Object>> NoticeList(Map<String, Object> paramMap) {
		return headOfficeMapper.NoticeList(paramMap);
	}

	// 본사 -> 공지사항 -> 상세 조회 (본사·현장 화면에서 글을 열 때마다 조회자 기록을 남긴 뒤 조회)
	public Map<String, Object> NoticeDetail(Map<String, Object> paramMap) {
		Object loginUserId = paramMap.get("login_user_id");
		if (loginUserId != null && !String.valueOf(loginUserId).trim().isEmpty()) {
			headOfficeMapper.NoticeViewLogSave(paramMap);
		}
		return headOfficeMapper.NoticeDetail(paramMap);
	}

	// 본사 -> 게시판 -> 유머 피드 카드가 화면에 보였을 때 조회 기록 저장
	public int NoticeViewLog(Map<String, Object> paramMap) {
		return headOfficeMapper.NoticeViewLogSave(paramMap);
	}

	// 본사 -> 공지사항 -> 등록/수정 (upsert)
	public int NoticeSave(Map<String, Object> paramMap) {
		return headOfficeMapper.NoticeSave(paramMap);
	}

	// 본사 -> 공지사항 -> 삭제
	public int NoticeDelete(Map<String, Object> paramMap) {
		return headOfficeMapper.NoticeDelete(paramMap);
	}

	// 본사 -> 공지사항 -> 첨부파일 목록 조회
	public List<Map<String, Object>> NoticeFileList(Map<String, Object> paramMap) {
		return headOfficeMapper.NoticeFileList(paramMap);
	}

	// 본사 -> 공지사항 -> 첨부파일 저장
	public void NoticeFileSave(Map<String, Object> paramMap) {
		headOfficeMapper.NoticeFileSave(paramMap);
	}

	// 본사 -> 공지사항 -> 첨부파일 삭제
	public int NoticeFileDelete(Map<String, Object> paramMap) {
		return headOfficeMapper.NoticeFileDelete(paramMap);
	}

	// 본사 -> 공지사항 -> 첨부파일 image_order 최대값 + 1 반환
	public int GetNextNoticeFileOrder(int noticeIdx) {
		Map<String, Object> paramMap = new java.util.HashMap<>();
		paramMap.put("notice_idx", noticeIdx);
		Integer maxOrder = headOfficeMapper.GetMaxNoticeFileOrder(paramMap);
		return maxOrder == null ? 1 : maxOrder + 1;
	}

	// 본사 -> 게시판 -> 첨부 이미지 설명 수정 (파일 1건)
	public int NoticeFileCaptionUpdate(Map<String, Object> paramMap) {
		return headOfficeMapper.NoticeFileCaptionUpdate(paramMap);
	}

	// 본사 -> 게시판 -> 첨부파일 순서 변경 (orders 순서대로 image_order 1부터 재부여)
	public int NoticeFileReorder(Map<String, Object> paramMap) {
		return headOfficeMapper.NoticeFileReorder(paramMap);
	}

	// 본사 -> 게시판 -> 게시글 댓글 목록 조회
	public List<Map<String, Object>> NoticeCommentList(Map<String, Object> paramMap) {
		return headOfficeMapper.NoticeCommentList(paramMap);
	}

	// 본사 -> 게시판 -> 게시글 댓글 등록
	public int NoticeCommentSave(Map<String, Object> paramMap) {
		return headOfficeMapper.NoticeCommentSave(paramMap);
	}

	// 본사 -> 게시판 -> 게시글 댓글 삭제 (본인 댓글만, 원댓글이면 달린 답글도 함께 삭제)
	// 반환값: 삭제된 댓글·답글 수 (0이면 본인 댓글이 아니거나 이미 삭제됨)
	@Transactional(rollbackFor = Exception.class)
	public int NoticeCommentDelete(Map<String, Object> paramMap) {
		int iResult = headOfficeMapper.NoticeCommentDelete(paramMap);
		if (iResult > 0) {
			iResult += headOfficeMapper.NoticeCommentReplyDelete(paramMap);
		}
		return iResult;
	}

	// 본사 -> 게시판 -> 게시글 댓글 수정 (본인 댓글만)
	public int NoticeCommentUpdate(Map<String, Object> paramMap) {
		return headOfficeMapper.NoticeCommentUpdate(paramMap);
	}

	// 본사 -> 게시판 -> 댓글 좋아요 토글: 이미 눌렀으면 취소, 아니면 등록·복구
	// 반환값: true = 좋아요 상태, false = 취소 상태, null = 없거나 삭제된 댓글
	public Boolean NoticeCommentLikeToggle(Map<String, Object> paramMap) {
		if (headOfficeMapper.NoticeCommentLikeCancel(paramMap) > 0) {
			return false;
		}
		return headOfficeMapper.NoticeCommentLikeSave(paramMap) > 0 ? true : null;
	}

	// 본사 -> 게시판 -> 반응 토글: 이미 누른 반응이면 취소(del_yn='Y'), 아니면 등록·복구(del_yn='N')
	// 반환값: true = 반응이 등록된 상태, false = 취소된 상태
	public boolean NoticeReactionToggle(Map<String, Object> paramMap) {
		if (headOfficeMapper.NoticeReactionCancel(paramMap) > 0) {
			return false;
		}
		headOfficeMapper.NoticeReactionSave(paramMap);
		return true;
	}

	// 인사 -> 교육 -> 목록 조회
	public List<Map<String, Object>> EducationList(Map<String, Object> paramMap) {
		return headOfficeMapper.EducationList(paramMap);
	}

	// 인사 -> 교육 -> 상세 조회
	public Map<String, Object> EducationDetail(Map<String, Object> paramMap) {
		return headOfficeMapper.EducationDetail(paramMap);
	}

	// 인사 -> 교육 -> 등록/수정 (upsert)
	public int EducationSave(Map<String, Object> paramMap) {
		return headOfficeMapper.EducationSave(paramMap);
	}

	// 인사 -> 교육 -> 삭제
	public int EducationDelete(Map<String, Object> paramMap) {
		return headOfficeMapper.EducationDelete(paramMap);
	}

	// 인사 -> 교육 -> 첨부파일 목록 조회
	public List<Map<String, Object>> EducationFileList(Map<String, Object> paramMap) {
		return headOfficeMapper.EducationFileList(paramMap);
	}

	// 인사 -> 교육 -> 첨부파일 저장
	public void EducationFileSave(Map<String, Object> paramMap) {
		headOfficeMapper.EducationFileSave(paramMap);
	}

	// 인사 -> 교육 -> 첨부파일 삭제
	public int EducationFileDelete(Map<String, Object> paramMap) {
		return headOfficeMapper.EducationFileDelete(paramMap);
	}

	// 인사 -> 교육 -> 첨부파일 image_order 최대값 + 1 반환
	public int GetNextEducationFileOrder(int educationIdx) {
		Map<String, Object> paramMap = new java.util.HashMap<>();
		paramMap.put("education_idx", educationIdx);
		Integer maxOrder = headOfficeMapper.GetMaxEducationFileOrder(paramMap);
		return maxOrder == null ? 1 : maxOrder + 1;
	}

	// ── 인사 평가 ──────────────────────────────────────────────────────────

	// 인사 -> 평가 폼 초기화용 타입 목록 (EvaluationFormInit 단건 사용)
	public List<Map<String, Object>> EvaluationFormTypes() {
		return headOfficeMapper.EvaluationFormTypes();
	}

	// 인사 -> 평가 폼 초기화용 전체 사용자 목록 (dept_name 포함, EvaluationFormInit 단건 사용)
	public List<Map<String, Object>> EvaluationFormUsers() {
		return headOfficeMapper.EvaluationFormUsers();
	}

	// 인사 -> 평가 설정 -> 평가 타입(문서종류) 목록 조회
	public List<Map<String, Object>> EvaluationTypeList() {
		return headOfficeMapper.EvaluationTypeList();
	}

	// 인사 -> 평가 설정 -> 평가 타입 신규 등록/수정 (doc_id 없으면 신규, 있으면 수정)
	public int EvaluationTypeSave(Map<String, Object> paramMap) {
		String docId = String.valueOf(paramMap.getOrDefault("doc_id", "")).trim();
		if (docId.isEmpty())
			return headOfficeMapper.EvaluationTypeInsert(paramMap);
		return headOfficeMapper.EvaluationTypeUpdate(paramMap);
	}

	// 인사 -> 평가 설정 -> 평가 타입 삭제(del_yn=Y)
	public int EvaluationTypeDelete(Map<String, Object> paramMap) {
		return headOfficeMapper.EvaluationTypeDelete(paramMap);
	}

	// 인사 -> 평가 -> 목록 조회 (세션 기준 집계, 관리자·팀장·사용자 권한별 조건을 paramMap에 주입)
	public List<Map<String, Object>> EvaluationList(Map<String, Object> paramMap) {
		return headOfficeMapper.EvaluationList(paramMap);
	}

	// 인사 -> 평가 -> 상세 조회 (단일 세션의 KPI 전체 항목을 행별로 반환)
	public List<Map<String, Object>> EvaluationDetail(Map<String, Object> paramMap) {
		return headOfficeMapper.EvaluationDetail(paramMap);
	}

	// 인사 -> 평가 -> 수정 시 평가기간(start_time, end_time) 세션 일괄 UPDATE
	public int EvaluationUpdatePeriod(Map<String, Object> paramMap) {
		return headOfficeMapper.EvaluationUpdatePeriod(paramMap);
	}

	// 인사 -> 평가 -> 헤더 저장 (세션 1건)
	public int EvaluationSave(Map<String, Object> paramMap) {
		return headOfficeMapper.EvaluationSave(paramMap);
	}

	// 인사 -> 평가 -> KPI 행 저장 (tb_hr_evaluation_kpi)
	public int EvaluationKpiSave(Map<String, Object> paramMap) {
		return headOfficeMapper.EvaluationKpiSave(paramMap);
	}

	// 인사 -> 평가 -> doc_type + 오늘 날짜 기준 저장된 문서 수 조회 (document_id 시퀀스 계산용)
	public int EvaluationCountByDocTypeAndDate(String docType) {
		return headOfficeMapper.EvaluationCountByDocTypeAndDate(docType);
	}

	// 인사 -> 평가 -> 삭제 (KPI 행 먼저 삭제 후 헤더 소프트삭제)
	public int EvaluationDelete(Map<String, Object> paramMap) {
		headOfficeMapper.EvaluationKpiDeleteByEvalIdx(paramMap);
		return headOfficeMapper.EvaluationDelete(paramMap);
	}

	// 인사 -> 평가 -> 첨부파일 목록 조회
	public List<Map<String, Object>> EvaluationFileList(Map<String, Object> paramMap) {
		return headOfficeMapper.EvaluationFileList(paramMap);
	}

	// 인사 -> 평가 -> 첨부파일 저장
	public void EvaluationFileSave(Map<String, Object> paramMap) {
		headOfficeMapper.EvaluationFileSave(paramMap);
	}

	// 인사 -> 평가 -> 첨부파일 삭제
	public int EvaluationFileDelete(Map<String, Object> paramMap) {
		return headOfficeMapper.EvaluationFileDelete(paramMap);
	}

	// 인사 -> 평가 -> 첨부파일 image_order 최대값 + 1 반환
	public int GetNextEvaluationFileOrder(int evaluationIdx) {
		Map<String, Object> paramMap = new java.util.HashMap<>();
		paramMap.put("evaluation_idx", evaluationIdx);
		Integer maxOrder = headOfficeMapper.GetMaxEvaluationFileOrder(paramMap);
		return maxOrder == null ? 1 : maxOrder + 1;
	}

	// 인사 -> 평가 -> 실적 업데이트 (팀장확인 전에만 작성자가 실적 수정 가능, tm_sign/hr_sign 무관)
	public void EvaluationPerformanceUpdate(Map<String, Object> paramMap) {
		@SuppressWarnings("unchecked")
		List<Map<String, Object>> items = (List<Map<String, Object>>) paramMap.get("items");
		if (items == null)
			return;
		for (Map<String, Object> item : items) {
			headOfficeMapper.EvaluationPerformanceUpdate(item);
		}
	}

	// 인사 -> 평가 -> 팀장확인 처리 (같은 부서 팀장이 확인 후 단일 세션 전체 업데이트, tm_sign='4')
	public int EvaluationTeamLeaderConfirm(Map<String, Object> paramMap) {
		return headOfficeMapper.EvaluationTeamLeaderConfirm(paramMap);
	}

	// 인사 -> 평가 -> 실장 확인 처리 (department=8 포함 dept 4·5 문서 대상)
	public int EvaluationHpLeaderConfirm(Map<String, Object> paramMap) {
		return headOfficeMapper.EvaluationHpLeaderConfirm(paramMap);
	}

	// 인사 -> 평가 -> 인사팀장 확인 처리 (인사팀장이 확인 후 단일 세션 전체 업데이트, hr_sign='4')
	public int EvaluationHrLeaderConfirm(Map<String, Object> paramMap) {
		return headOfficeMapper.EvaluationHrLeaderConfirm(paramMap);
	}

	// 인사 -> 평가 -> 대표 확인 처리 (ceo_sign='4')
	public int EvaluationCeoLeaderConfirm(Map<String, Object> paramMap) {
		return headOfficeMapper.EvaluationCeoLeaderConfirm(paramMap);
	}

	// 인사 -> 평가 -> 알림 목록 (팀장결재요청 / 인사팀장결재요청 / 확인완료 조건 반환)
	public List<Map<String, Object>> EvaluationNotificationList(Map<String, Object> paramMap) {
		return headOfficeMapper.EvaluationNotificationList(paramMap);
	}

	// 인사 -> 평가 -> 알림 읽음 처리 (reg_read_dt / tm_read_dt / payer_read_dt 업데이트)
	public int EvaluationNotificationReadSave(Map<String, Object> paramMap) {
		return headOfficeMapper.EvaluationNotificationReadSave(paramMap);
	}

	// 인사 -> 평가 -> 수정(upsert) 시 첨부파일 notice_idx를 새 idx로 재연결
	public void MigrateEvaluationFiles(int oldIdx, int newIdx) {
		Map<String, Object> paramMap = new java.util.HashMap<>();
		paramMap.put("old_idx", oldIdx);
		paramMap.put("new_idx", newIdx);
		headOfficeMapper.MigrateEvaluationFiles(paramMap);
	}

	// 인사 -> 평가 -> KPI 작성 on,off 조회
	public List<Map<String, Object>> SelectKPIOnOff(Map<String, Object> paramMap) {
		return headOfficeMapper.SelectKPIOnOff(paramMap);
	}

	// 인사 -> 평가 -> KPI 작성 on,off 저장
	public int SaveKPIOnOff(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = headOfficeMapper.SaveKPIOnOff(paramMap);

		return iResult;
	}

	// ERP 만족도 -> 문항 목록 조회
	public List<Map<String, Object>> ErpSurveyQuestionList(Map<String, Object> paramMap) {
		return headOfficeMapper.ErpSurveyQuestionList(paramMap);
	}

	// ERP 만족도 -> 문항 저장 (기존 문항 삭제 후 재등록)
	@Transactional
	public int ErpSurveyQuestionSave(Map<String, Object> paramMap) {
		headOfficeMapper.ErpSurveyQuestionDeleteByQuarter(paramMap);
		@SuppressWarnings("unchecked")
		List<Map<String, Object>> questions = (List<Map<String, Object>>) paramMap.get("questions");
		if (questions == null || questions.isEmpty())
			return 0;
		int count = 0;
		for (Map<String, Object> q : questions) {
			Map<String, Object> row = new java.util.HashMap<>(paramMap);
			row.put("question_order", q.get("order"));
			row.put("question_text", q.get("text"));
			count += headOfficeMapper.ErpSurveyQuestionSave(row);
		}
		return count;
	}

	// ERP 만족도 -> 제출 여부 확인
	public Map<String, Object> ErpSurveyResponseCheck(Map<String, Object> paramMap) {
		return headOfficeMapper.ErpSurveyResponseCheck(paramMap);
	}

	// ERP 만족도 -> 응답 저장 (문항별 점수 + 추가 의견(선택))
	// comment는 별도 테이블 없이 tb_survey_response 컬럼에 저장하되, 제출 1건당 첫 번째 문항 행에만 채워 넣는다.
	@Transactional
	public int ErpSurveyResponseSave(Map<String, Object> paramMap) {
		@SuppressWarnings("unchecked")
		List<Map<String, Object>> answers = (List<Map<String, Object>>) paramMap.get("answers");
		if (answers == null || answers.isEmpty())
			return 0;

		Object commentObj = paramMap.get("comment");
		String comment = commentObj != null && !String.valueOf(commentObj).trim().isEmpty()
				? String.valueOf(commentObj).trim()
				: null;

		int count = 0;
		for (int i = 0; i < answers.size(); i++) {
			Map<String, Object> ans = answers.get(i);
			Map<String, Object> row = new java.util.HashMap<>(paramMap);
			row.put("question_idx", ans.get("question_idx"));
			row.put("score", ans.get("score"));
			row.put("comment", i == 0 ? comment : null); // 첫 행에만 저장, 나머지는 null
			count += headOfficeMapper.ErpSurveyResponseSave(row);
		}
		return count;
	}

	// ERP 만족도 -> 통계 조회 (문항별 + 전체 요약 + 추가 의견)
	public Map<String, Object> ErpSurveyStats(Map<String, Object> paramMap) {
		List<Map<String, Object>> questionStats = headOfficeMapper.ErpSurveyStats(paramMap);
		Map<String, Object> overall = headOfficeMapper.ErpSurveyOverallStats(paramMap);
		List<String> comments = headOfficeMapper.ErpSurveyCommentList(paramMap);
		Map<String, Object> result = new java.util.HashMap<>();
		result.put("questionStats", questionStats);
		result.put("totalRespondents", overall != null ? overall.get("total_respondents") : 0);
		result.put("overallAverage", overall != null ? overall.get("overall_average") : 0);
		result.put("comments", comments != null ? comments : new java.util.ArrayList<>());
		return result;
	}
}
