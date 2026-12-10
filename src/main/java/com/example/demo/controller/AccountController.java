package com.example.demo.controller;

import com.example.demo.service.OperateService;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.web.multipart.MultipartFile;

import com.example.demo.WebConfig;
import com.example.demo.dao.Coordinate;
import com.example.demo.service.AccountService;
import com.example.demo.service.GeocodingService;
import com.example.demo.service.HeadOfficeService;
import com.example.demo.service.S3FileStorageService;
import com.example.demo.utils.DateUtils;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

@RestController
public class AccountController {
	private static final String uploadDir = System.getProperty("java.io.tmpdir");

	private final OcrController ocrController;

	private final AccountService accountService;
	@Autowired
	private OperateService operateService;
	private final HeadOfficeService headOfficeService;
	private GeocodingService geocodingService;
	@Autowired
	private S3FileStorageService fileStorageService;

	private static final Logger log =
	        LoggerFactory.getLogger(AccountController.class);

	// tb_member_device_conflict_log.event_type: 대리출근 의심 이력을 감지한 시점
	private static final int DEVICE_CONFLICT_EVENT_CONFIRM = 1; // 본인확인(CommuteDeviceOwnerCheck) 단계에서 감지
	private static final int DEVICE_CONFLICT_EVENT_APPROVE = 2; // 기기승인(CommuteDeviceApprove) 단계에서 감지

	// ✅ CommuteDeviceApprove 동시요청(관리자 더블클릭, 같은 device_token에 대한 동시 승인 시도 등) 방지용
	//    device_token 단위 락. "이 device_token이 이미 승인되어 있는지" 확인부터 실제 승인까지를
	//    하나의 device_token에 대해서는 한 번에 하나씩만 처리되도록 묶는다.
	//    ⚠ 서버가 여러 인스턴스로 스케일아웃되면 JVM 내 락만으로는 부족하다 - 그때는 DB 트랜잭션 +
	//    SELECT ... FOR UPDATE 같은 DB 레벨 락으로 바꿔야 한다.
	private static final ConcurrentHashMap<String, Object> DEVICE_APPROVE_LOCKS = new ConcurrentHashMap<>();

	@Autowired
	public AccountController(
			AccountService accountService,
			HeadOfficeService headOfficeService,
			GeocodingService geocodingService,
			WebConfig webConfig,
			OcrController ocrController) {
		this.accountService = accountService;
		this.headOfficeService = headOfficeService;
		this.geocodingService = geocodingService;
		this.ocrController = ocrController;
	}

	/*
	 * method : AccountList
	 * comment : 거래처 조회
	 */
	@GetMapping("/Account/AccountList")
	public String AccountList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		int iAccountType = Integer.parseInt(paramMap.get("account_type").toString());
		Object delYnObj = paramMap.get("del_yn");
		if (delYnObj != null && !delYnObj.toString().trim().isEmpty()) {
			paramMap.put("del_yn", delYnObj.toString().trim().toUpperCase());
		}
		resultList = accountService.AccountList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계/현장/운영
	 * method : AccountStoredFileView
	 * comment : 집계표/매입마감/거래처 등록 첨부파일 미리보기/다운로드용 파일 스트림 조회
	 *           (302로 S3에 리다이렉트하면 fetch() 기반 zip 일괄다운로드/미리보기 blob 로드가
	 *            S3 CORS 설정 유무에 따라 실패하므로, 서버가 직접 스트리밍한다)
	 */
	@GetMapping("/Account/AccountStoredFileView")
	public ResponseEntity<?> AccountStoredFileView(@RequestParam("file_path") String filePathText) {
		try {
			return fileStorageService.streamObject(filePathText, false);
		} catch (Exception e) {
			return ResponseEntity.internalServerError().body(e.getClass().getName() + ": " + e.getMessage());
		}
	}

	/*
	 * method : AccountList
	 * comment : 거래처 조회
	 */
	@GetMapping("/Account/AccountListV2")
	public String AccountListV2(@RequestParam(required = false) Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		if (paramMap == null) {
			paramMap = new java.util.HashMap<>();
		}
		Object accountTypeObj = paramMap.get("account_type");
		if (accountTypeObj == null || accountTypeObj.toString().trim().isEmpty()) {
			paramMap.put("account_type", 0);
		}
		Object delYnObj = paramMap.get("del_yn");
		if (delYnObj != null && !delYnObj.toString().trim().isEmpty()) {
			paramMap.put("del_yn", delYnObj.toString().trim().toUpperCase());
		}
		resultList = accountService.AccountListV2(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * method : AccountDirectList
	 * comment : 신사업팀 -> 직영점 조회
	 */
	@GetMapping("/Account/AccountDirectList")
	public String AccountDirectList() {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountDirectList();

		return new Gson().toJson(resultList);
	}

	/*
	 * method : AccountUtilMemberList
	 * comment : 유틸 직원 조회
	 */
	@GetMapping("/Account/AccountUtilMemberList")
	public String AccountUtilMemberList(@RequestParam(required = false) Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountUtilMemberList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * method : AccountUtilMappingList
	 * comment : 유틸 직원 매핑 정보 조회
	 */
	@GetMapping("/Account/AccountUtilMappingList")
	public String AccountUtilMappingList(@RequestParam(required = false) Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountUtilMappingList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * method : AccountUtilMemberMappingSave
	 * comment : 유틸 직원 매핑 정보 저장
	 */
	@PostMapping("/Account/AccountUtilMemberMappingSave")
	private String AccountUtilMemberMappingSave(@RequestBody List<Map<String, Object>> paramList) {

		int iResult = 0;

		for (Map<String, Object> paramMap : paramList) {
			iResult += accountService.AccountUtilMemberMappingSave(paramMap);
		}

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * method : AccountUtilRecordAccountNameList
	 * comment : 유틸 출근부 -> 관리표(tb_account_managerment_table) 등록 거래처명 참고 목록
	 */
	@GetMapping("/Account/AccountUtilRecordAccountNameList")
	public String AccountUtilRecordAccountNameList() {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountUtilRecordAccountNameList();

		return new Gson().toJson(resultList);
	}

	/*
	 * method : AccountIntegrationHomeRecordMonthList
	 * comment : 통합 출근부 -> 특정 직원(member_id)이 해당 연/월(year, month)에
	 *           tb_account_record에 이미 재택근무(type=20)로 등록해 둔 거래처(account_id) 목록을 확인용으로 조회
	 *           ※ 통합(position_type=7) 직원의 실제 근무기록은 tb_account_util_record가 아니라
	 *              tb_account_record에 저장된다 (AccountRecordSheetList의 통합 직원 UNION 브랜치 참고)
	 */
	@GetMapping("/Account/AccountIntegrationHomeRecordMonthList")
	public String AccountIntegrationHomeRecordMonthList(@RequestParam(required = false) Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountIntegrationHomeRecordMonthList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * method : AccountIntegrationHomeRecordSave
	 * comment : 통합 출근부 -> 매핑 목록에 있는 업장 × 평일(공휴일 제외)마다 재택근무(type=20)를
	 *           tb_account_record에 일괄 등록(upsert). 재등록 시 해당 직원의 그 연/월 기존
	 *           재택근무(type=20)만 먼저 삭제한 뒤 다시 채운다(다른 근무기록은 건드리지 않음).
	 *           ※ 일반 출근부 저장(/Account/AccountRecordSave)은 연차/초과 대장, 손익 처리 등
	 *              부가 로직이 얽혀 있어 재사용하지 않고, tb_account_record insert만 별도로 수행한다.
	 */
	@PostMapping("/Account/AccountIntegrationHomeRecordSave")
	public String AccountIntegrationHomeRecordSave(@RequestBody Map<String, Object> payload) {

		List<Map<String, Object>> rows = (List<Map<String, Object>>) payload.get("rows");

		// 월 전체 재등록이므로 대상 업장에 그 달 잠금(주/월)이 하나라도 있으면 등록하지 않음
		String lockMessage = findMonthLockMessage(rows, "home");
		if (lockMessage != null) {
			return recordLockedResponse(lockMessage);
		}

		int savedCount = 0;
		List<Map<String, Object>> failedRows = new ArrayList<>();

		if (rows != null && !rows.isEmpty()) {
			// ✅ member_id + 연/월 조합별로 기존 재택근무(type=20)만 먼저 삭제(다른 근무기록은 유지)
			Map<String, Map<String, Object>> deleteParamsByKey = new java.util.LinkedHashMap<>();
			for (Map<String, Object> row : rows) {
				Object memberId = row.get("member_id");
				Object recordYear = row.get("record_year");
				Object recordMonth = row.get("record_month");
				String key = memberId + "_" + recordYear + "_" + recordMonth;
				if (!deleteParamsByKey.containsKey(key)) {
					Map<String, Object> deleteParam = new HashMap<>();
					deleteParam.put("member_id", memberId);
					deleteParam.put("record_year", recordYear);
					deleteParam.put("record_month", recordMonth);
					deleteParamsByKey.put(key, deleteParam);
				}
			}
			for (Map<String, Object> deleteParam : deleteParamsByKey.values()) {
				accountService.AccountRecordType20DeleteByMonth(deleteParam);
			}

			for (Map<String, Object> row : rows) {
				try {
					int iResult = accountService.AccountMemberRecordSave(row);	// tb_account_record upsert
					if (iResult > 0) {
						savedCount += 1;
					} else {
						failedRows.add(row);
					}
				} catch (Exception e) {
					failedRows.add(row);
				}
			}
		}

		JsonObject obj = new JsonObject();
		if (savedCount > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}
		obj.addProperty("savedCount", savedCount);
		obj.addProperty("failedCount", failedRows.size());

		return obj.toString();
	}

	/*
	 * method : AccountUtilRecordExcelSave
	 * comment : 유틸 출근부 -> 엑셀 업로드 일괄 등록(upsert)
	 *           PK(연/월/일자/거래처/직원)가 완전히 같은 행만 UPDATE되고,
	 *           거래처가 다르면 같은 날짜라도 별개 행으로 추가된다.
	 *           → 같은 직원이 같은 날 여러 거래처에 동시 배정되는 것을 허용한다.
	 *           ✅ 단, 재업로드 시 "거래처가 바뀐" 날짜는 upsert만으로 이전 행이 지워지지 않으므로,
	 *              업로드된 직원(member_id) 단위로 해당 연/월 기존 배정을 먼저 전부 삭제한 뒤
	 *              엑셀에 있는 값으로 다시 채운다(월 단위 전체 교체).
	 */
	@PostMapping("/Account/AccountUtilRecordExcelSave")
	public String AccountUtilRecordExcelSave(@RequestBody Map<String, Object> payload) {

		List<Map<String, Object>> rows = (List<Map<String, Object>>) payload.get("rows");

		// 월 전체 교체 업로드이므로 대상/기존 배정 업장에 그 달 잠금(주/월)이 하나라도 있으면 업로드하지 않음
		String lockMessage = findMonthLockMessage(rows, "util");
		if (lockMessage != null) {
			return recordLockedResponse(lockMessage);
		}

		int savedCount = 0;
		List<Map<String, Object>> failedRows = new ArrayList<>();

		if (rows != null && !rows.isEmpty()) {
			// ✅ 재업로드 시 이전 배정이 그대로 남지 않도록, 업로드 대상 직원의 해당 연/월 기존 행을 먼저 삭제
			java.util.Set<Object> memberIds = new java.util.LinkedHashSet<>();
			for (Map<String, Object> row : rows) {
				Object mid = row.get("member_id");
				if (mid != null) memberIds.add(mid);
			}
			if (!memberIds.isEmpty()) {
				Map<String, Object> deleteParam = new HashMap<>();
				deleteParam.put("record_year", rows.get(0).get("record_year"));
				deleteParam.put("record_month", rows.get(0).get("record_month"));
				deleteParam.put("member_ids", new ArrayList<>(memberIds));
				accountService.AccountUtilRecordDeleteByMonth(deleteParam);
			}

			for (Map<String, Object> row : rows) {
				try {
					int iResult = accountService.AccountUtilRecordSave(row);	// upsert 등록
					if (iResult > 0) {
						savedCount += 1;
					} else {
						failedRows.add(row);
					}
				} catch (Exception e) {
					failedRows.add(row);
				}
			}
		}

		JsonObject obj = new JsonObject();
		if (savedCount > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}
		obj.addProperty("savedCount", savedCount);
		obj.addProperty("failedCount", failedRows.size());

		return obj.toString();
	}

	/*
	 * part : 현장
	 * method : AccountTallySheetList
	 * comment : 거래처 -> 집계표 조회
	 */
	@GetMapping("/Account/AccountTallySheetList")
	public String AccountTallySheetList(@RequestParam Map<String, Object> paramMap) {
		int digits = 2; // 원하는 자릿수

		// String.format()을 사용하여 숫자 앞에 0 추가
		// 1. Map에서 "month" 값을 String으로 가져옵니다. (확실하게 String임을 가정)
		String monthString = paramMap.get("month").toString(); // 안전하게 toString() 호출

		// 2. String을 정수(int)로 변환합니다.
		int monthValue = Integer.parseInt(monthString); // 이 부분에서 d 타입에 맞는 정수가 됨

		// 3. String.format()을 사용하여 숫자 앞에 0 추가
		String formattedNumber = String.format("%0" + digits + "d", monthValue);

		paramMap.put("month", formattedNumber);

		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountTallySheetList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 현장
	 * method : AccountSave
	 * comment : 거래처 -> 집계표 저장
	 */
	@PostMapping("Account/AccountSave")
	public String AccountSave(@RequestParam Map<String, Object> paramMap) {

		JsonObject obj = new JsonObject();

		if (accountService.AccountSave(paramMap) > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 현장
	 * method : AccountRecordDispatchList
	 * comment : 거래처 -> 출근부 -> 파출직원 조회
	 */
	@GetMapping("Account/AccountRecordDispatchList")
	public String AccountRecordDispatchList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountRecordDispatchList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 현장
	 * method : AccountDispatchMemberHistoryList
	 * comment : 거래처 -> 출근부 -> 파출등록 이력 인원 조회
	 */
	@GetMapping("Account/AccountDispatchMemberHistoryList")
	public String AccountDispatchMemberHistoryList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountDispatchMemberHistoryList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 현장
	 * method : AccountRecordMemberList
	 * comment : 거래처 -> 출근부 -> 직원 조회
	 */
	@GetMapping("Account/AccountRecordMemberList")
	public String AccountRecordMemberList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountRecordMemberList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 현장
	 * method : AccountRecordMemberList
	 * comment : 거래처 -> 출근부 -> 출근현황 조회
	 */
	@GetMapping("Account/AccountRecordSheetList")
	public String AccountRecordSheetList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountRecordSheetList(paramMap);

		return new Gson().toJson(resultList);
	}

	@GetMapping("Account/AccountMemberRecordTime")
	public String AccountMemberRecordTime(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountMemberRecordTime(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 현장
	 * method : AccountMemberRecordSave
	 * comment : 거래처 -> 출근부 -> 출근부 정보 저장
	 */
	@PostMapping("Account/AccountRecordSave")
	public String AccountMemberRecordSave(@RequestBody Map<String, List<Map<String, Object>>> payload) {

		int iResult = 0;

		List<Map<String, Object>> normalRecords = payload.get("normalRecords");
		List<Map<String, Object>> disRecords = payload.get("disRecords");
		List<Map<String, Object>> recRecords = payload.get("recRecords");

		// 잠긴(마감) 기간이 하나라도 포함되면 전체 저장하지 않음
		String lockMessage = findRecordLockMessage(normalRecords, disRecords, recRecords);
		if (lockMessage != null) {
			return recordLockedResponse(lockMessage);
		}

		// 손익표/예산 재계산 대상 (거래처_연_월 단위로 모아서 저장이 끝난 뒤 한 번씩만 재계산)
		Map<String, Map<String, Object>> profitLossTargets = new java.util.LinkedHashMap<>();

		// 셀마다 쿼리를 따로 돌리지 않도록 저장할 행을 종류별로 모았다가 서비스에서 한 번에 저장한다.
		List<Map<String, Object>> norSaveRows = new ArrayList<>();
		List<Map<String, Object>> recSaveRows = new ArrayList<>();
		// 연차/초과 대장: 직원+일자 키별 삭제 대상, 그리고 그 키의 마지막 셀 기준으로 새로 넣을 대장 행
		Map<String, Map<String, Object>> ledgerDeleteKeys = new java.util.LinkedHashMap<>();
		Map<String, Map<String, Object>> annualLedgerRows = new java.util.LinkedHashMap<>();
		Map<String, Map<String, Object>> overLedgerRows = new java.util.LinkedHashMap<>();

		// ✅ 한 거래처에 상용(nor)/채용예정(rec) 인원이 같이 있으면 한 번의 저장에
		//    둘 다 섞여 들어올 수 있어, 하나를 고르지 않고 둘 다 각자 처리한다.
		processGeneralRecords(normalRecords, norSaveRows, ledgerDeleteKeys, annualLedgerRows, overLedgerRows,
				profitLossTargets);
		processGeneralRecords(recRecords, recSaveRows, ledgerDeleteKeys, annualLedgerRows, overLedgerRows,
				profitLossTargets);

		for (Map<String, Object> row : disRecords) {
			// 파출 지급 저장 시 연/월/일 누락 보정
			normalizeDispatchRecordDate(row);
			addProfitLossTarget(profitLossTargets, row);
		}

		// 상용/채용예정/파출 출근 기록과 연차·초과 대장을 한 트랜잭션으로 일괄 저장
		iResult += accountService.AccountRecordBulkSave(norSaveRows, recSaveRows, disRecords,
				new ArrayList<>(ledgerDeleteKeys.values()), new ArrayList<>(annualLedgerRows.values()),
				new ArrayList<>(overLedgerRows.values()));

		// 저장한 셀 전체의 변경 이력 기록
		saveRecordHistories(norSaveRows);
		saveRecordHistories(recSaveRows);
		saveRecordHistories(disRecords);

		// 출근/파출 저장이 모두 끝난 뒤 거래처·월별 손익표, 예산, 소모품 예산을 재계산
		// (프로시저가 원본 데이터로 그 달 값을 통째로 다시 계산하므로 셀마다 부를 필요가 없음)
		for (Map<String, Object> target : profitLossTargets.values()) {
			iResult += accountService.processProfitLossV2(target);
		}

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	// 출근부 저장: 상용/채용예정 목록을 공통 로직으로 정리해 저장 대상(saveRows)과
	// 연차/초과 대장 반영 대상을 모은다. 실제 DB 저장은 호출부에서 AccountRecordBulkSave로 한 번에 한다.
	// 같은 직원+일자 셀이 여러 번 오면 마지막 셀의 대장만 남는다(셀마다 삭제 후 등록하던 결과와 같음).
	// 손익 재계산은 profitLossTargets에 거래처/연/월만 모아두고 호출부에서 한 번에 처리한다.
	private void processGeneralRecords(List<Map<String, Object>> objRecords, List<Map<String, Object>> saveRows,
			Map<String, Map<String, Object>> ledgerDeleteKeys, Map<String, Map<String, Object>> annualLedgerRows,
			Map<String, Map<String, Object>> overLedgerRows, Map<String, Map<String, Object>> profitLossTargets) {
		for (Map<String, Object> row : objRecords) {

			System.out.println("==================  salary  + " + row.get("salary"));

			// 업장휴무는 화면에서 시간 입력칸을 열지 않으므로 직원의 기본 근무시간으로 저장한다.
			if (row.get("type") != null && "16".equals(String.valueOf(row.get("type")))) {
				if (row.get("start_time") == null || row.get("start_time").toString().trim().isEmpty()) {
					row.put("start_time", row.get("org_start_time"));
				}
				if (row.get("end_time") == null || row.get("end_time").toString().trim().isEmpty()) {
					row.put("end_time", row.get("org_end_time"));
				}
			}

			saveRows.add(row);
			addProfitLossTarget(profitLossTargets, row);

			if (row.get("type") != null) {

				Map<String, Object> annualMap = new HashMap<String, Object>();
				Map<String, Object> overMap = new HashMap<String, Object>();

				int iType = (int) row.get("type");
				int iPositionType = Integer.parseInt(row.get("position_type").toString());

				// 1. 연, 월, 일로 LocalDate 객체 생성
				LocalDate date = LocalDate.of((int) row.get("record_year"), (int) row.get("record_month"),
						(int) row.get("record_date"));

				// 2. 원하는 형식(YYYY-MM-DD)의 포맷터 정의
				// 'MM'과 'dd'는 각각 월과 일을 2자리 숫자로 표현하며, 필요시 0으로 채웁니다.
				DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
				DateTimeFormatter formatter2 = DateTimeFormatter.ofPattern("yyyy-MM");

				String ledgerDt = date.format(formatter); // 각 연차, 반차, 초과 등 부여 혹은 사용 날짜.
				String ledgerMonth = date.format(formatter2); // 대체근무 연차 부여 사용 기한.
				String position = row.get("position").toString(); // 초과 일 때, 영양사만 지급.

				// 타입이 annualMap/overMap을 안 타는 타입으로 바뀐 경우에도 기존 대장 데이터가 남지 않도록
				// annualMap/overMap 빌드 전에 무조건 삭제 먼저 처리
				Map<String, Object> deleteKeyMap = new HashMap<String, Object>();
				deleteKeyMap.put("member_id", row.get("member_id"));
				deleteKeyMap.put("ledger_dt", ledgerDt);
				deleteKeyMap.put("over_dt", ledgerDt);
				// 같은 직원+일자의 앞선 셀에서 모은 대장 행은 이 셀이 지우므로 버린다
				String ledgerKey = row.get("member_id") + "|" + ledgerDt;
				ledgerDeleteKeys.put(ledgerKey, deleteKeyMap);
				annualLedgerRows.remove(ledgerKey);
				overLedgerRows.remove(ledgerKey);

				// 초과근무 시간 사용이 있는 지 체크.
				if (iType == 1) {
					if (position.equals("영양사") || iPositionType == 1) {
						// ✅ 화면에서 출/퇴근 시간을 별도로 선택하지 않은 경우 start_time/end_time이
						//    빈 문자열로 전달될 수 있으므로, 이 경우 기본 근무시간(org_start_time/org_end_time)으로
						//    보정한다. (보정 시 시작/종료 시각 차이가 0이 되어 보상시간 사용으로 처리되지 않음)
						if (row.get("start_time") == null || row.get("start_time").toString().trim().isEmpty()) {
							row.put("start_time", row.get("org_start_time"));
						}
						if (row.get("end_time") == null || row.get("end_time").toString().trim().isEmpty()) {
							row.put("end_time", row.get("org_end_time"));
						}

						// 시각 파싱
						DateTimeFormatter minutFormatter = DateTimeFormatter.ofPattern("H:m");

						LocalTime startTime = LocalTime.parse(row.get("start_time").toString(), minutFormatter);
						LocalTime endTime = LocalTime.parse(row.get("end_time").toString(), minutFormatter);
						LocalTime orgStartTime = LocalTime.parse(row.get("org_start_time").toString(), minutFormatter);
						LocalTime orgEndTime = LocalTime.parse(row.get("org_end_time").toString(), minutFormatter);

						Duration startDuration = Duration.between(startTime, orgStartTime);
						Duration endDuration = Duration.between(endTime, orgEndTime);

						long startMinutes = startDuration.toMinutes(); // 결과: 90 (분)
						long endMinutes = endDuration.toMinutes(); // 결과: 90 (분)

						double decimalHours = startMinutes / 60.0;
						double decimalHours2 = endMinutes / 60.0;

						if (decimalHours != 0 || decimalHours2 != 0) {

							if (decimalHours != 0) {
								overMap.put("times", -decimalHours);
							}
							if (decimalHours2 != 0) {
								overMap.put("times", -decimalHours2);
							}

							overMap.put("member_id", row.get("member_id"));
							overMap.put("type", "U");
							overMap.put("over_dt", ledgerDt);
							overMap.put("reason", "보상시간 사용");
						}
					}
				}

				// 초과
				if (iType == 3) {
					overMap.put("member_id", row.get("member_id"));
					overMap.put("times", 0);
					overMap.put("type", "U");
					overMap.put("over_dt", ledgerDt);
					overMap.put("reason", "초과근무");

				}
				// 대체근무
				if (iType == 8) {
					annualMap.put("member_id", row.get("member_id"));
					annualMap.put("days", 0);
					annualMap.put("type", "U");
					annualMap.put("ledger_dt", ledgerDt);
					annualMap.put("reason", "대체근무");
				}
				// 연차
				if (iType == 9) {
					annualMap.put("member_id", row.get("member_id"));
					annualMap.put("days", -1);
					annualMap.put("type", "U");
					annualMap.put("ledger_dt", ledgerDt);
					annualMap.put("reason", "개인사정으로 인한 연차 사용");
				}
				// 반차
				if (iType == 10) {
					annualMap.put("member_id", row.get("member_id"));
					annualMap.put("days", -0.5);
					annualMap.put("type", "U");
					annualMap.put("ledger_dt", ledgerDt);
					annualMap.put("reason", "개인사정으로 인한 반차 사용");
				}
				// 대체휴무
				if (iType == 11) {
					annualMap.put("member_id", row.get("member_id"));
					annualMap.put("days", 0);
					annualMap.put("type", "U");
					annualMap.put("ledger_dt", ledgerDt);
					annualMap.put("reason", "대체휴무");
				}
				// 병가
				if (iType == 12) {
					annualMap.put("member_id", row.get("member_id"));
					annualMap.put("days", 0);
					annualMap.put("type", "U");
					annualMap.put("ledger_dt", ledgerDt);
					annualMap.put("reason", "병가");
				}
				// 출산휴가
				if (iType == 13) {
					annualMap.put("member_id", row.get("member_id"));
					annualMap.put("days", 0);
					annualMap.put("type", "U");
					annualMap.put("ledger_dt", ledgerDt);
					annualMap.put("reason", "출산휴가");
				}
				// 육아휴직
				if (iType == 14) {
					annualMap.put("member_id", row.get("member_id"));
					annualMap.put("days", 0);
					annualMap.put("type", "U");
					annualMap.put("ledger_dt", ledgerDt);
					annualMap.put("reason", "육아휴직");
				}
				// 하계휴가
				if (iType == 15) {
					annualMap.put("member_id", row.get("member_id"));
					annualMap.put("days", 0);
					annualMap.put("type", "U");
					annualMap.put("ledger_dt", ledgerDt);
					annualMap.put("reason", "하계휴가");
				}
				// 업장휴무
				if (iType == 16) {
					annualMap.put("member_id", row.get("member_id"));
					annualMap.put("days", 0);
					annualMap.put("type", "U");
					annualMap.put("ledger_dt", ledgerDt);
					annualMap.put("reason", "업장휴무");
				}
				// 경조사
				if (iType == 18) {
					annualMap.put("member_id", row.get("member_id"));
					annualMap.put("days", 0);
					annualMap.put("type", "U");
					annualMap.put("ledger_dt", ledgerDt);
					annualMap.put("reason", "경조사");
				}

				if (!annualMap.isEmpty()) {
					annualLedgerRows.put(ledgerKey, annualMap);
				}
				if (!overMap.isEmpty()) {
					overLedgerRows.put(ledgerKey, overMap);
				}
			}
		}
	}

	public static String formatNumbers(int year, int month, int day) {
		// C 스타일의 형식 지정자를 사용합니다.
		// %d: 10진수 정수
		// %02d: 2자리로 표현하며, 2자리보다 작으면 앞에 0으로 채웁니다.
		return String.format("%d-%02d-%02d", year, month, day);
	}

	// 출근부 저장 행의 거래처/연/월을 손익 재계산 대상에 한 번만 등록하는 메서드
	private void addProfitLossTarget(Map<String, Map<String, Object>> targets, Map<String, Object> row) {
		String key = row.get("account_id") + "_" + row.get("record_year") + "_" + row.get("record_month");
		targets.computeIfAbsent(key, k -> {
			Map<String, Object> target = new HashMap<String, Object>();
			target.put("account_id", row.get("account_id"));
			target.put("record_year", row.get("record_year"));
			target.put("record_month", row.get("record_month"));
			return target;
		});
	}

	// 파출 지급 저장 시 연/월/일 누락 보정
	private void normalizeDispatchRecordDate(Map<String, Object> row) {
		if (row == null)
			return;

		if (row.get("record_year") == null && row.get("year") != null) {
			row.put("record_year", row.get("year"));
		}
		if (row.get("record_month") == null && row.get("month") != null) {
			row.put("record_month", row.get("month"));
		}
		if (row.get("record_date") == null) {
			if (row.get("record_day") != null)
				row.put("record_date", row.get("record_day"));
			else if (row.get("day") != null)
				row.put("record_date", row.get("day"));
		}

		Object rd = row.get("record_date");
		if (rd != null) {
			String s = String.valueOf(rd).trim();
			if (s.matches("^\\d{4}[-/.]\\d{1,2}[-/.]\\d{1,2}.*$")) {
				LocalDate d = DateUtils.parseFlexibleDate(s);
				if (d != null) {
					row.put("record_year", d.getYear());
					row.put("record_month", d.getMonthValue());
					row.put("record_date", d.getDayOfMonth());
				}
			}
		}
	}

	// 출근부 저장(상용/파출/채용) 시 무엇으로/누가 바꿨는지 이력 테이블에 한 줄 남긴다.
	// 조회/집계에는 영향 없는 부가 기록이라 실패해도 본 저장은 그대로 성공 처리한다.
	private void saveRecordHistory(Map<String, Object> row) {
		try {
			Map<String, Object> historyMap = new HashMap<String, Object>();
			historyMap.put("account_id", row.get("account_id"));
			historyMap.put("member_id", row.get("member_id"));
			historyMap.put("record_year", row.get("record_year"));
			historyMap.put("record_month", row.get("record_month"));
			historyMap.put("record_date", row.get("record_date"));
			historyMap.put("gubun", row.get("gubun"));
			historyMap.put("type", row.get("type"));
			historyMap.put("start_time", row.get("start_time"));
			historyMap.put("end_time", row.get("end_time"));
			historyMap.put("salary", row.get("salary"));
			historyMap.put("note", row.get("note"));
			historyMap.put("pay_yn", row.get("pay_yn"));
			historyMap.put("user_id", row.get("user_id"));
			accountService.AccountRecordHistorySave(historyMap);
		} catch (Exception ignored) {
		}
	}

	// 출근부 저장한 셀들의 변경 이력을 500건씩 묶어 한 번에 기록한다.
	// 묶음 등록이 실패하면 그 묶음만 한 줄씩 다시 기록해, 문제 있는 행만 빠지게 한다.
	private void saveRecordHistories(List<Map<String, Object>> rows) {
		for (List<Map<String, Object>> chunk : AccountService.chunkRows(rows)) {
			try {
				accountService.AccountRecordHistoryBulkSave(chunk);
			} catch (Exception e) {
				chunk.forEach(this::saveRecordHistory);
			}
		}
	}

	/*
	 * part : 현장
	 * method : AccountMemberRecordSave
	 * comment : 거래처 -> 출근부 -> 파출직원 저장
	 */
	@PostMapping("Account/AccountDispatchMemberSave")
	public String AccountDispatchMemberSave(@RequestParam Map<String, Object> paramMap) {

		int iResult = 0;

		// ✅ member_id가 없을 때만 생성
		Object memberIdObj = paramMap.get("member_id");
		String memberId = memberIdObj == null ? "" : String.valueOf(memberIdObj).trim();

		if (memberId.isEmpty()) {
			memberId = accountService.NowDateKey();
			paramMap.put("member_id", memberId);
		}

		iResult = accountService.AccountDispatchMemberSave(paramMap);

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 영업
	 * method : AccountInfoList
	 * comment : 거래처 -> 거래처 상세 조회
	 */
	@GetMapping("Account/AccountInfoList")
	public String AccountInfoList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountInfoList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 영업
	 * method : AccountInfoList_2
	 * comment : 거래처 -> 거래처 상세 조회
	 */
	@GetMapping("Account/AccountInfoList_2")
	public String AccountInfoList_2(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountInfoList_2(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 영업
	 * method : AccountInfoList_3
	 * comment : 거래처 -> 거래처 상세 조회
	 */
	@GetMapping("Account/AccountInfoList_3")
	public String AccountInfoList_3(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountInfoList_3(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 영업
	 * method : AccountInfoList_4
	 * comment : 거래처 -> 거래처 상세 조회
	 */
	@GetMapping("Account/AccountInfoList_4")
	public String AccountInfoList_4(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountInfoList_4(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 영업
	 * method : AccountInfoList_5
	 * comment : 거래처 -> 거래처 상세 조회
	 */
	@GetMapping("Account/AccountInfoList_5")
	public String AccountInfoList_5(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountInfoList_5(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 영업
	 * method : AccountDietPriceYearList
	 * comment : 거래처 -> 거래처 상세 -> 선택 연도의 최신 식단가 조회 (없으면 빈 배열)
	 */
	@GetMapping("Account/AccountDietPriceYearList")
	public String AccountDietPriceYearList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = accountService.AccountDietPriceYearList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 영업
	 * method : AccountMemberRecordSave
	 * comment : 거래처 -> 거래처 상세 저장
	 */
	@SuppressWarnings("unchecked")
	@PostMapping("Account/AccountInfoSave")
	public String AccountInfoSave(@RequestBody(required = false) Map<String, Object> payload) {

		JsonObject obj = new JsonObject();

		if (payload == null) {
			obj.addProperty("code", 400);
			obj.addProperty("message", "요청 데이터가 비어 있습니다.");
			return obj.toString();
		}

		int iResult = 0;

		Map<String, Object> formData = (Map<String, Object>) payload.get("formData");
		Map<String, Object> payloadMap = new HashMap<>();

		if (formData != null) {
			// 1. 거래처 기본정보 먼저 저장 (ID 확보 등)
			iResult += accountService.AccountSave(formData);

			// 2. 주소값 가져오기 (formData에 저장된 필드명 확인 필요)
			String address = (String) formData.get("account_address");

			if (address != null && !address.isEmpty()) {
				// 3. API 호출하여 좌표 구하기
				Coordinate result = geocodingService.getCoordinates(address);

				if (result != null) {
					// Coordinate 클래스에 getX(), getY()가 있어야 빨간 줄이 사라집니다.
					formData.put("x_coordinate", result.getX());
					formData.put("y_coordinate", result.getY());

					iResult += accountService.AccountCoordinateSave(formData);
				}
			}
		}

		List<Map<String, Object>> priceData = (List<Map<String, Object>>) payload.get("priceData");
		List<Map<String, Object>> etcData = (List<Map<String, Object>>) payload.get("etcData");
		List<Map<String, Object>> managerData = (List<Map<String, Object>>) payload.get("managerData");
		List<Map<String, Object>> eventData = (List<Map<String, Object>>) payload.get("eventData");

		if (formData != null) {
			payloadMap.putAll(formData);
		}

		if (etcData != null) {
			for (Map<String, Object> row : etcData) {
				if (row != null)
					payloadMap.putAll(row);
			}

			// 초기투자비용 변경이력 처리
			for (Map<String, Object> row : etcData) {
				if (row == null) continue;

				Object newUpfrontObj = row.get("upfront_cost");
				int newUpfront = 0;
				if (newUpfrontObj != null && !newUpfrontObj.toString().isEmpty()) {
					try { newUpfront = Integer.parseInt(newUpfrontObj.toString()); } catch (Exception ignored) {}
				}

				// 이력 테이블에서 마지막 저장값 조회 (없으면 최초 insert)
				List<Map<String, Object>> upfrontHistoryList = accountService.AccountUpfrontHistoryList(payloadMap);
				boolean isFirstInsert = upfrontHistoryList.isEmpty();
				int savedUpfront = 0;
				if (!isFirstInsert) {
					Object savedObj = upfrontHistoryList.get(0).get("upfront_cost");
					if (savedObj != null && !savedObj.toString().isEmpty()) {
						try { savedUpfront = Integer.parseInt(savedObj.toString()); } catch (Exception ignored) {}
					}
				}

				if (newUpfront != savedUpfront) {
					payloadMap.put("before_upfront_cost", isFirstInsert ? null : savedUpfront);
					payloadMap.put("upfront_status", isFirstInsert ? "insert" : "update");
					accountService.AccountUpfrontHistorySave(payloadMap);
				}
			}
		}

		if (eventData != null) {
			for (Map<String, Object> row : eventData) {
				if (row != null)
					payloadMap.putAll(row);
			}
		}

		if (managerData != null) {
			for (Map<String, Object> row : managerData) {
				if (row != null)
					payloadMap.putAll(row);
			}
		}

		if (priceData != null) {
			for (Map<String, Object> row : priceData) {
				if (row != null) {
					payloadMap.putAll(row);

					Object priceObj = row.get("diet_price");
					int dietPrice = 0;

					if (priceObj != null && !priceObj.toString().isEmpty()) {
						dietPrice = Integer.parseInt(priceObj.toString());
					}

					Object beforePriceObj = row.get("before_diet_price");
					int beforeDietPrice = 0;

					if (beforePriceObj != null && !beforePriceObj.toString().isEmpty()) {
						beforeDietPrice = Integer.parseInt(beforePriceObj.toString());
					}

					List<Map<String, Object>> resultList = new ArrayList<>();
					resultList = accountService.AccountDietPriceHistoryList(payloadMap);

					for (Map<String, Object> dietRow : resultList) {

						Object dietPriceObj = dietRow.get("diet_price");
						int dietPrice2 = 0;

						if (dietPriceObj != null && !dietPriceObj.toString().isEmpty()) {
							dietPrice2 = Integer.parseInt(dietPriceObj.toString());
						}

						// 식단가와 내역의 식단가가 다르면 저장.
						if (dietPrice != dietPrice2) {
							iResult += accountService.AccountDietPriceHistorySave(payloadMap);
						}
					}
				}
			}
		}

		iResult += accountService.AccountInfoSave(payloadMap);

		// 연도별 식단가 이력 저장: 화면에서 선택한 연도의 식단가 항목(추가 식단가 포함)을 거래처 기준으로 저장
		// 거래처 정보 저장 뒤, 손익표 재계산(연도별 단가를 읽음) 앞에서 실행
		Object dietYearObj = payload.get("dietYearData");
		if (dietYearObj instanceof Map && formData != null) {
			Map<String, Object> dietYearData = new HashMap<>((Map<String, Object>) dietYearObj);
			Object priceYear = dietYearData.get("price_year");
			if (priceYear != null && !priceYear.toString().isEmpty()) {
				dietYearData.put("account_id", formData.get("account_id"));
				dietYearData.put("user_id", formData.get("user_id"));
				iResult += accountService.AccountDietPriceYearSave(dietYearData);
			}
		}

		// 마지막: 저장 성공 후 ProfitLossTotalSave 프로시저 호출 (현재 년/월 기준)
		if (iResult > 0) {
			String accountId = formData != null ? String.valueOf(formData.getOrDefault("account_id", "")) : "";
			if (!accountId.isEmpty()) {
				try {
					LocalDate now = LocalDate.now();
					Map<String, Object> profitParam = new HashMap<>();
					profitParam.put("year", now.getYear());
					profitParam.put("month", now.getMonthValue());
					profitParam.put("account_id", accountId);
					accountService.callProfitLossTotalSave(profitParam);
				} catch (Exception e) {
					System.err
							.println("[AccountInfoSave] ProfitLossTotalSave 실패: " + accountId + " / " + e.getMessage());
				}
			}
		}

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 영업
	 * method : AccountBusinessImgList
	 * comment : 거래처 -> 거래처 상세 이미지 조회
	 */
	@GetMapping("Account/AccountBusinessImgList")
	public String AccountBusinessImgList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountBusinessImgList(paramMap);

		return new Gson().toJson(resultList);
	}

	@PostMapping("Account/AccountBusinessImgUpload")
	public String uploadFiles(
			@RequestParam("account_id") String accountId,
			@RequestParam(value = "business_report", required = false) MultipartFile businessReport,
			@RequestParam(value = "business_regist", required = false) MultipartFile businessRegist,
			@RequestParam(value = "kitchen_drawing", required = false) MultipartFile kitchenDrawing,
			@RequestParam(value = "nutritionist_room_img", required = false) MultipartFile nutritionistRoomImg,
			@RequestParam(value = "chef_lounge_img", required = false) MultipartFile chefLoungeImg,
			@RequestParam(value = "meal_service_contract", required = false) MultipartFile meal_service_contract,
			@RequestParam(value = "daycare_meal_service_contract", required = false) MultipartFile daycareMealServiceContract)
			throws IOException {
		Map<String, Object> filePathMap = new HashMap<>();

		if (businessReport != null && !businessReport.isEmpty()) {
			String path = saveFile(accountId, "business_report", businessReport);
			filePathMap.put("business_report", path);
		}

		if (businessRegist != null && !businessRegist.isEmpty()) {
			String path = saveFile(accountId, "business_regist", businessRegist);
			filePathMap.put("business_regist", path);
		}

		if (kitchenDrawing != null && !kitchenDrawing.isEmpty()) {
			String path = saveFile(accountId, "kitchen_drawing", kitchenDrawing);
			filePathMap.put("kitchen_drawing", path);
		}

		if (nutritionistRoomImg != null && !nutritionistRoomImg.isEmpty()) {
			String path = saveFile(accountId, "nutritionist_room_img", nutritionistRoomImg);
			filePathMap.put("nutritionist_room_img", path);
		}

		if (chefLoungeImg != null && !chefLoungeImg.isEmpty()) {
			String path = saveFile(accountId, "chef_lounge_img", chefLoungeImg);
			filePathMap.put("chef_lounge_img", path);
		}

		if (meal_service_contract != null && !meal_service_contract.isEmpty()) {
			String path = saveFile(accountId, "meal_service_contract", meal_service_contract);
			filePathMap.put("meal_service_contract", path);
		}

		// 주간보호 함께 운영 거래처의 주간보호 위탁급식계약서
		if (daycareMealServiceContract != null && !daycareMealServiceContract.isEmpty()) {
			String path = saveFile(accountId, "daycare_meal_service_contract", daycareMealServiceContract);
			filePathMap.put("daycare_meal_service_contract", path);
		}

		filePathMap.put("account_id", accountId);

		accountService.insertOrUpdateFile(filePathMap);

		return filePathMap.toString();
	}

	private String saveFile(String accountId, String type, MultipartFile file) throws IOException {
		if (fileStorageService != null) {
			return fileStorageService.upload(file, accountId, type);
		}
		String staticPath = new File(uploadDir).getAbsolutePath();
		String basePath = staticPath + "/" + accountId + "/" + type + "/";
		Path dirPath = Paths.get(basePath);
		Files.createDirectories(dirPath); // 폴더 없으면 생성

		String originalFileName = file.getOriginalFilename();
		String uniqueFileName = UUID.randomUUID() + "_" + originalFileName;
		Path filePath = dirPath.resolve(uniqueFileName);

		file.transferTo(filePath.toFile()); // 파일 저장

		// 브라우저 접근용 경로 반환
		return "/image/" + accountId + "/" + type + "/" + uniqueFileName;
	}

	private String saveReceiptFile(String saleId, MultipartFile file) throws IOException {
		if (fileStorageService != null) {
			return fileStorageService.upload(file, "receipt", saleId);
		}

		// 프로젝트 루트 대신 static 폴더 경로 사용
		String staticPath = new File(uploadDir).getAbsolutePath();
		String basePath = staticPath + "/" + "receipt/" + saleId + "/";

		Path dirPath = Paths.get(basePath);
		Files.createDirectories(dirPath); // 폴더 없으면 생성

		String originalFileName = file.getOriginalFilename();
		String uniqueFileName = UUID.randomUUID() + "_" + originalFileName;
		Path filePath = dirPath.resolve(uniqueFileName);

		file.transferTo(filePath.toFile()); // 파일 저장

		// 브라우저 접근용 경로 반환
		return "/image/" + "receipt" + "/" + saleId + "/" + uniqueFileName;
	}

	/*
	 * part : 회계/현장/운영
	 * method : resolveStoredFilePath
	 * comment : DB image_path/receipt_image 경로를 실제 저장 파일 경로로 변환
	 */
	private Path resolveStoredFilePath(String imagePathText) {
		String normalizedPath = decodeUriPathRepeatedly(imagePathText).replace("\\", "/");
		String relativePath = normalizedPath;
		if (relativePath.startsWith("/")) {
			relativePath = relativePath.substring(1);
		}
		if (relativePath.startsWith("image/")) {
			relativePath = relativePath.substring("image/".length());
		}

		Path basePath = Paths.get(new File(uploadDir).getAbsolutePath()).normalize();
		Path filePath = basePath.resolve(relativePath).normalize();
		if (!filePath.startsWith(basePath)) {
			return null;
		}
		return filePath;
	}

	/*
	 * part : 회계/현장/운영
	 * method : decodeUriPathRepeatedly
	 * comment : 인코딩된 DB 경로를 최대 3회까지 복원
	 */
	private String decodeUriPathRepeatedly(String value) {
		String current = value == null ? "" : String.valueOf(value).trim();
		if (current.isEmpty())
			return "";

		for (int i = 0; i < 3; i++) {
			try {
				String next = URLDecoder.decode(current, StandardCharsets.UTF_8);
				if (next.equals(current))
					break;
				current = next;
			} catch (Exception e) {
				break;
			}
		}
		return current;
	}

	/*
	 * part : 회계
	 * method : AccountDeadlineBalanceList
	 * comment : 회계 -> 매출마감/미수잔액 조회
	 */
	@GetMapping("Account/AccountDeadlineBalanceList")
	public String AccountDeadlineBalanceList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountDeadlineBalanceList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : AccountDeadlineBalanceList
	 * comment : 회계 -> 매출마감/미수잔액 입금내역 조회
	 */
	@GetMapping("Account/AccountDepositHistoryList")
	public String AccountDepositHistoryList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountDepositHistoryList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : AccountDeadlineBalanceListBulk
	 * comment : 회계 -> 미납 품목 전용 마감잔액 범위 조회
	 */
	@GetMapping("Account/AccountDeadlineBalanceListBulk")
	public String AccountDeadlineBalanceListBulk(@RequestParam Map<String, Object> paramMap) {
		return new Gson().toJson(accountService.AccountDeadlineBalanceListBulk(paramMap));
	}

	/*
	 * part : 회계
	 * method : AccountDepositHistoryListBulk
	 * comment : 회계 -> 미납 품목 전용 입금내역 범위 조회
	 */
	@GetMapping("Account/AccountDepositHistoryListBulk")
	public String AccountDepositHistoryListBulk(@RequestParam Map<String, Object> paramMap) {
		return new Gson().toJson(accountService.AccountDepositHistoryListBulk(paramMap));
	}

	/*
	 * part : 회계
	 * method : AccountDeadlineBalanceSave
	 * comment : 회계 -> 매출마감/미수잔액 저장
	 */
	@PostMapping("Account/AccountDeadlineBalanceSave")
	private String AccountDeadlineBalanceSave(@RequestBody Map<String, Object> paramMap) {

		// 월의 총 일수 구함.
		LocalDate today = LocalDate.now();
		int lastDay = today.lengthOfMonth(); // 이 달의 마지막 일자 (28,29,30,31 중 하나)

		int iResult = 0;

		@SuppressWarnings("unchecked")
		List<Map<String, Object>> rows = (List<Map<String, Object>>) paramMap.get("rows");

		if (rows == null || rows.isEmpty()) {
			JsonObject obj = new JsonObject();
			obj.addProperty("code", 400);
			obj.addProperty("message", "데이터(rows)가 누락되었거나 비어있습니다.");
			return obj.toString();
		}

		for (Map<String, Object> param : rows) {
			// accountDataMap을 사용하여 로직 처리
			if (param.get("balance_price") != null || param.get("before_price") != null) {
				Map<String, Object> balanceMap = new HashMap<String, Object>();
				Map<String, Object> profitMap = new HashMap<String, Object>();
				balanceMap.put("balance_price", param.get("balance_price"));
				balanceMap.put("before_price", param.get("before_price"));
				balanceMap.put("account_id", param.get("account_id")); // account_id 정상 추출!

				// 총 미수잔액 저장
				iResult += accountService.AccountBalancePriceSave(balanceMap);
				iResult += accountService.processProfitLoss(param);

				if (iResult > 0) {
					// 한결일 때..
					if (param.get("account_id").toString().equals("20250819193455")) {
						Object objIntegrity = 0;
						int iIntegrity = 0;
						objIntegrity = param.getOrDefault("integrity_cost", 0);
						iIntegrity = (int) objIntegrity;

						profitMap.put("account_id", "20260122065002");
						profitMap.put("year", param.get("year"));
						profitMap.put("month", param.get("month"));

						int iIntegrity1 = 0;
						iIntegrity1 = accountService.AccountDeadlineBalanceIntegrityCost(profitMap);

						profitMap.put("account_id", "20250819193455");
						profitMap.put("integrity_cost", iIntegrity + iIntegrity1);

						iResult += accountService.processProfitLossV3(profitMap);
					}
					// 주간보호 업장 금액 세팅
					if (param.get("account_id").toString().equals("20260122065002")) { // 한결주간보호는 한결.
						profitMap.put("daycare_cost", param.getOrDefault("basic_cost", 0));
						profitMap.put("daycare_emp_cost", param.getOrDefault("employ_cost", 0));

						Object objIntegrity = 0;
						int iIntegrity = 0;
						objIntegrity = param.getOrDefault("integrity_cost", 0);
						iIntegrity = (int) objIntegrity;

						profitMap.put("account_id", "20250819193455");
						profitMap.put("year", param.get("year"));
						profitMap.put("month", param.get("month"));

						int iIntegrity1 = 0;
						iIntegrity1 = accountService.AccountDeadlineBalanceIntegrityCost(profitMap);

						profitMap.put("integrity_cost", iIntegrity + iIntegrity1);

						iResult += accountService.processProfitLossV3(profitMap);
					}
					// 어르신사랑일 때..
					if (param.get("account_id").toString().equals("20250819193504")) {
						Object objIntegrity = 0;
						int iIntegrity = 0;
						objIntegrity = param.getOrDefault("integrity_cost", 0);
						iIntegrity = (int) objIntegrity;

						profitMap.put("account_id", "20260122071337");
						profitMap.put("year", param.get("year"));
						profitMap.put("month", param.get("month"));

						int iIntegrity1 = 0;
						iIntegrity1 = accountService.AccountDeadlineBalanceIntegrityCost(profitMap);

						profitMap.put("account_id", "20250819193504");
						profitMap.put("integrity_cost", iIntegrity + iIntegrity1);

						iResult += accountService.processProfitLossV3(profitMap);
					}
					if (param.get("account_id").toString().equals("20260122071337")) { // 어르신사랑주간보호는 어르신사랑.
						profitMap.put("daycare_cost", param.getOrDefault("basic_cost", 0));
						profitMap.put("daycare_emp_cost", param.getOrDefault("employ_cost", 0));

						Object objIntegrity = 0;
						int iIntegrity = 0;
						objIntegrity = param.getOrDefault("integrity_cost", 0);
						iIntegrity = (int) objIntegrity;

						profitMap.put("account_id", "20250819193504");
						profitMap.put("year", param.get("year"));
						profitMap.put("month", param.get("month"));

						int iIntegrity2 = 0;
						iIntegrity2 = accountService.AccountDeadlineBalanceIntegrityCost(profitMap);

						profitMap.put("integrity_cost", iIntegrity + iIntegrity2);

						iResult += accountService.processProfitLossV3(profitMap);
					}
					// 어르신사랑(원주)일 때..
					if (param.get("account_id").toString().equals("20260831133722")) {
						Object objIntegrity = 0;
						int iIntegrity = 0;
						objIntegrity = param.getOrDefault("integrity_cost", 0);
						iIntegrity = (int) objIntegrity;

						profitMap.put("account_id", "20261103132839");
						profitMap.put("year", param.get("year"));
						profitMap.put("month", param.get("month"));

						int iIntegrity1 = 0;
						iIntegrity1 = accountService.AccountDeadlineBalanceIntegrityCost(profitMap);

						profitMap.put("account_id", "20260831133722");
						profitMap.put("integrity_cost", iIntegrity + iIntegrity1);

						iResult += accountService.processProfitLossV3(profitMap);
					}
					if (param.get("account_id").toString().equals("20261103132839")) { // 어르신사랑(원주) 주간보호는 어르신사랑(원주).
						profitMap.put("daycare_cost", param.getOrDefault("basic_cost", 0));
						profitMap.put("daycare_emp_cost", param.getOrDefault("employ_cost", 0));

						Object objIntegrity = 0;
						int iIntegrity = 0;
						objIntegrity = param.getOrDefault("integrity_cost", 0);
						iIntegrity = (int) objIntegrity;

						profitMap.put("account_id", "20260831133722");
						profitMap.put("year", param.get("year"));
						profitMap.put("month", param.get("month"));

						int iIntegrity2 = 0;
						iIntegrity2 = accountService.AccountDeadlineBalanceIntegrityCost(profitMap);

						profitMap.put("integrity_cost", iIntegrity + iIntegrity2);

						iResult += accountService.processProfitLossV3(profitMap);
					}
					// 청평설악일 때..
					if (param.get("account_id").toString().equals("20250819193603")) {
						Object objIntegrity = 0;
						int iIntegrity = 0;
						objIntegrity = param.getOrDefault("integrity_cost", 0);
						iIntegrity = (int) objIntegrity;

						profitMap.put("account_id", "20260122071857");
						profitMap.put("year", param.get("year"));
						profitMap.put("month", param.get("month"));

						int iIntegrity1 = 0;
						iIntegrity1 = accountService.AccountDeadlineBalanceIntegrityCost(profitMap);

						profitMap.put("account_id", "20250819193603");
						profitMap.put("integrity_cost", iIntegrity + iIntegrity1);

						iResult += accountService.processProfitLossV3(profitMap);
					}
					if (param.get("account_id").toString().equals("20260122071857")) { // 청평설악 주간보호는 청평설악.
						profitMap.put("daycare_cost", param.getOrDefault("basic_cost", 0));
						profitMap.put("daycare_emp_cost", param.getOrDefault("employ_cost", 0));

						Object objIntegrity = 0;
						int iIntegrity = 0;
						objIntegrity = param.getOrDefault("integrity_cost", 0);
						iIntegrity = (int) objIntegrity;

						profitMap.put("account_id", "20250819193603");
						profitMap.put("year", param.get("year"));
						profitMap.put("month", param.get("month"));

						int iIntegrity3 = 0;
						iIntegrity3 = accountService.AccountDeadlineBalanceIntegrityCost(profitMap);

						profitMap.put("integrity_cost", iIntegrity + iIntegrity3);

						iResult += accountService.processProfitLossV3(profitMap);
					}
					// 늘사랑(부천)일 때..
					if (param.get("account_id").toString().equals("20250919162439")) {
						Object objIntegrity = 0;
						int iIntegrity = 0;
						objIntegrity = param.getOrDefault("integrity_cost", 0);
						iIntegrity = (int) objIntegrity;

						profitMap.put("account_id", "20260122072114");
						profitMap.put("year", param.get("year"));
						profitMap.put("month", param.get("month"));

						int iIntegrity1 = 0;
						iIntegrity1 = accountService.AccountDeadlineBalanceIntegrityCost(profitMap);

						profitMap.put("account_id", "20250919162439");
						profitMap.put("integrity_cost", iIntegrity + iIntegrity1);

						iResult += accountService.processProfitLossV3(profitMap);
					}
					if (param.get("account_id").toString().equals("20260122072114")) { // 늘사랑(부천) 주간보호는 늘사랑부천.
						profitMap.put("daycare_cost", param.getOrDefault("basic_cost", 0));
						profitMap.put("daycare_emp_cost", param.getOrDefault("employ_cost", 0));

						Object objIntegrity = 0;
						int iIntegrity = 0;
						objIntegrity = param.getOrDefault("integrity_cost", 0);
						iIntegrity = (int) objIntegrity;

						profitMap.put("account_id", "20250919162439");
						profitMap.put("year", param.get("year"));
						profitMap.put("month", param.get("month"));

						int iIntegrity4 = 0;
						iIntegrity4 = accountService.AccountDeadlineBalanceIntegrityCost(profitMap);

						profitMap.put("integrity_cost", iIntegrity + iIntegrity4);

						iResult += accountService.processProfitLossV3(profitMap);
					}
					// 지안일 때..
					if (param.get("account_id").toString().equals("20250819193620")) {
						Object objIntegrity = 0;
						int iIntegrity = 0;
						objIntegrity = param.getOrDefault("integrity_cost", 0);
						iIntegrity = (int) objIntegrity;

						profitMap.put("account_id", "20260122072245");
						profitMap.put("year", param.get("year"));
						profitMap.put("month", param.get("month"));

						int iIntegrity1 = 0;
						iIntegrity1 = accountService.AccountDeadlineBalanceIntegrityCost(profitMap);

						profitMap.put("account_id", "20250819193620");
						profitMap.put("integrity_cost", iIntegrity + iIntegrity1);

						iResult += accountService.processProfitLossV3(profitMap);
					}
					if (param.get("account_id").toString().equals("20260122072245")) { // 지안 주간보호는 지안.
						profitMap.put("daycare_cost", param.getOrDefault("basic_cost", 0));
						profitMap.put("daycare_emp_cost", param.getOrDefault("employ_cost", 0));

						Object objIntegrity = 0;
						int iIntegrity = 0;
						objIntegrity = param.getOrDefault("integrity_cost", 0);
						iIntegrity = (int) objIntegrity;

						profitMap.put("account_id", "20250819193620");
						profitMap.put("year", param.get("year"));
						profitMap.put("month", param.get("month"));

						int iIntegrity5 = 0;
						iIntegrity5 = accountService.AccountDeadlineBalanceIntegrityCost(profitMap);

						profitMap.put("integrity_cost", iIntegrity + iIntegrity5);

						iResult += accountService.processProfitLossV3(profitMap);
					}
					// 사랑의일 때..
					if (param.get("account_id").toString().equals("20250819193632")) {
						Object objIntegrity = 0;
						int iIntegrity = 0;
						objIntegrity = param.getOrDefault("integrity_cost", 0);
						iIntegrity = (int) objIntegrity;

						profitMap.put("account_id", "20260122072732");
						profitMap.put("year", param.get("year"));
						profitMap.put("month", param.get("month"));

						int iIntegrity1 = 0;
						iIntegrity1 = accountService.AccountDeadlineBalanceIntegrityCost(profitMap);

						profitMap.put("account_id", "20250819193632");
						profitMap.put("integrity_cost", iIntegrity + iIntegrity1);

						iResult += accountService.processProfitLossV3(profitMap);
					}
					if (param.get("account_id").toString().equals("20260122072732")) { // 사랑의 주간보호는 사랑의.
						profitMap.put("daycare_cost", param.getOrDefault("basic_cost", 0));
						profitMap.put("daycare_emp_cost", param.getOrDefault("employ_cost", 0));

						Object objIntegrity = 0;
						int iIntegrity = 0;
						objIntegrity = param.getOrDefault("integrity_cost", 0);
						iIntegrity = (int) objIntegrity;

						profitMap.put("account_id", "20250819193632");
						profitMap.put("year", param.get("year"));
						profitMap.put("month", param.get("month"));

						int iIntegrity6 = 0;
						iIntegrity6 = accountService.AccountDeadlineBalanceIntegrityCost(profitMap);

						profitMap.put("integrity_cost", iIntegrity + iIntegrity6);

						iResult += accountService.processProfitLossV3(profitMap);
					}
				}
				// 사랑복지일 때..
				if (param.get("account_id").toString().equals("20250819193615")) {
					Object objIntegrity = 0;
					int iIntegrity = 0;
					objIntegrity = param.getOrDefault("integrity_cost", 0);
					iIntegrity = (int) objIntegrity;

					profitMap.put("account_id", "20260219024021");
					profitMap.put("year", param.get("year"));
					profitMap.put("month", param.get("month"));

					int iIntegrity1 = 0;
					iIntegrity1 = accountService.AccountDeadlineBalanceIntegrityCost(profitMap);

					profitMap.put("account_id", "20250819193615");
					profitMap.put("integrity_cost", iIntegrity + iIntegrity1);

					iResult += accountService.processProfitLossV3(profitMap);
				}
				if (param.get("account_id").toString().equals("20260219024021")) { // 사랑복지센터는 사랑복지요양원.
					profitMap.put("daycare_cost", param.getOrDefault("basic_cost", 0));
					profitMap.put("daycare_emp_cost", param.getOrDefault("employ_cost", 0));

					Object objIntegrity = 0;
					int iIntegrity = 0;
					objIntegrity = param.getOrDefault("integrity_cost", 0);
					iIntegrity = (int) objIntegrity;

					profitMap.put("account_id", "20250819193615");
					profitMap.put("year", param.get("year"));
					profitMap.put("month", param.get("month"));

					int iIntegrity6 = 0;
					iIntegrity6 = accountService.AccountDeadlineBalanceIntegrityCost(profitMap);

					profitMap.put("integrity_cost", iIntegrity + iIntegrity6);

					iResult += accountService.processProfitLossV3(profitMap);
				}

				if (param.get("account_id").toString().equals("20260122072529")) { // 인천강남일 때, 강남의 일반,직원,생계 각각 2로 세팅.
					profitMap.put("basic_cost2", param.getOrDefault("basic_cost", 0));
					profitMap.put("employ_cost2", param.getOrDefault("employ_cost", 0));
					profitMap.put("living_cost2", param.getOrDefault("living_cost", 0));

					profitMap.put("account_id", "20250819193630");
					profitMap.put("year", param.get("year"));
					profitMap.put("month", param.get("month"));

					iResult += accountService.processProfitLossV3(profitMap);
				}

				if (accountService.AccountDepositEmptyUse(param) != 0) {
					if (param.get("account_id") != null && param.get("year") != null && param.get("month") != null) {
						Map<String, Object> recalcMap = new HashMap<String, Object>();
						recalcMap.put("account_id", param.get("account_id"));
						recalcMap.put("year", param.get("year"));
						recalcMap.put("month", param.get("month"));
						iResult += accountService.AccountDepositHistoryRecalc(recalcMap);
					}
				}
			}

		}

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 회계
	 * method : AccountBalancePriceSave
	 * comment : 회계 -> 매출마감/미수잔액 총 미수금액 저장
	 */
	@PostMapping("Account/AccountBalancePriceSave")
	private String AccountBalancePriceSave(@RequestBody List<Map<String, Object>> paramList) {

		int iResult = 0;

		for (Map<String, Object> paramMap : paramList) {
			iResult += accountService.AccountBalancePriceSave(paramMap);
		}

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 회계
	 * method : AccountDepositHistorySave
	 * comment : 회계 -> 매출마감/미수잔액 입금내역 저장
	 */
	@PostMapping("Account/AccountDepositHistorySave")
	private String AccountDepositHistorySave(@RequestBody Map<String, Object> paramMap) {

		int iResult = 0;

		iResult += accountService.AccountDepositHistorySave(paramMap);
		iResult += accountService.AccountBalancePriceSave(paramMap);
		iResult += accountService.AccountDeadlineMonthBalanceUpdate(paramMap);

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 회계
	 * method : AccountDepositHistoryUpdate
	 * comment : 회계 -> 매출마감/미수잔액 입금내역 수정(입금일자, 비고)
	 */
	@PostMapping("Account/AccountDepositHistoryUpdate")
	private String AccountDepositHistoryUpdate(@RequestBody Map<String, Object> paramMap) {

		int iResult = 0;

		iResult += accountService.AccountDepositHistoryUpdate(paramMap);

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 회계
	 * method : AccountDeadlineDifferencePriceSearch
	 * comment : 회계 -> 타입별 차액 조회
	 */
	@GetMapping("Account/AccountDeadlineDifferencePriceSearch")
	public String AccountDeadlineDifferencePriceSearch(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountDeadlineDifferencePriceSearch(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : AccountDeadlineFilesList
	 * comment : 회계 -> 마감자료 조회
	 */
	@GetMapping("Account/AccountDeadlineFilesList")
	public String AccountDeadlineFilesList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountDeadlineFilesList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : AccountDeadlineFilesSave
	 * comment : 회계 -> 마감자료 저장
	 */
	@PostMapping("Account/AccountDeadlineFilesSave")
	private String AccountDeadlineFilesSave(@RequestParam("file") MultipartFile file,
			@RequestParam("account_id") String accountId,
			@RequestParam("year") String year,
			@RequestParam("month") String month,
			@RequestParam("file_yn") String file_yn) {

		Map<String, Object> paramMap = new HashMap<String, Object>();

		paramMap.put("account_id", accountId);
		paramMap.put("year", year);
		paramMap.put("month", month);
		paramMap.put("file_yn", file_yn);

		try {
			paramMap.put("deadline_file", saveFile(file, "deadline", "files", accountId));
		} catch (IOException e) {
			// TODO Auto-generated catch block
			e.printStackTrace();
		}

		int iResult = 0;

		iResult = accountService.AccountDeadlineFilesSave(paramMap);

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * method : saveFile
	 * comment : 거래처 파일업로드 공통
	 */
	private String saveFile(MultipartFile file, String type, String gubun, String folder) throws IOException {
		if (fileStorageService != null) {
			return fileStorageService.upload(file, type, gubun, folder);
		}

		String resultPath = "";

		// 프로젝트 루트 대신 static 폴더 경로 사용
		String staticPath = new File(uploadDir).getAbsolutePath();
		String basePath = staticPath + "/" + type + "/" + gubun + "/" + folder + "/";
		Path dirPath = Paths.get(basePath);
		Files.createDirectories(dirPath); // 폴더 없으면 생성

		String originalFileName = file.getOriginalFilename();
		String uniqueFileName = UUID.randomUUID() + "_" + originalFileName;
		Path filePath = dirPath.resolve(uniqueFileName);

		file.transferTo(filePath.toFile()); // 파일 저장

		// 브라우저 접근용 경로 반환
		resultPath = "/image/" + type + "/" + gubun + "/" + folder + "/" + uniqueFileName;

		return resultPath;
	}

	@DeleteMapping("Account/AccountDeadlineFilesDelete")
	public String deleteDeadlineFile(@RequestParam("account_id") String accountId,
			@RequestParam("year") String year,
			@RequestParam("month") String month,
			@RequestParam("filePath") String filePath,
			@RequestParam("file_yn") String file_yn) {
		JsonObject obj = new JsonObject();
		try {
			// ✅ 삭제할 파일 경로 구성
			Path filePath2 = Paths.get(uploadDir + filePath);
			File file = filePath2.toFile();
			if (fileStorageService != null) {
				if (!fileStorageService.exists(filePath)) {
					obj.addProperty("code", 404);
					obj.addProperty("message", "파일이 존재하지 않습니다: " + filePath);
					return obj.toString();
				}
				fileStorageService.delete(filePath);
				Map<String, Object> s3ParamMap = new HashMap<String, Object>();
				s3ParamMap.put("account_id", accountId);
				s3ParamMap.put("year", year);
				s3ParamMap.put("month", month);
				s3ParamMap.put("file_yn", file_yn);
				s3ParamMap.put("deadline_file", null);
				int s3Result = accountService.AccountDeadlineFilesSave(s3ParamMap);
				obj.addProperty("code", s3Result > 0 ? 200 : 500);
				obj.addProperty("message", s3Result > 0 ? "파일 삭제 성공" : "DB 파일 정보 삭제 실패");
				return obj.toString();
			}

			if (!file.exists()) {
				obj.addProperty("code", 404);
				obj.addProperty("message", "파일이 존재하지 않습니다: " + filePath2);
				return obj.toString();
			}

			boolean deleted = file.delete();

			Map<String, Object> paramMap = new HashMap<String, Object>();

			paramMap.put("account_id", accountId);
			paramMap.put("year", year);
			paramMap.put("month", month);
			paramMap.put("file_yn", file_yn);
			paramMap.put("deadline_file", null);

			int iResult = 0;

			iResult = accountService.AccountDeadlineFilesSave(paramMap);

			if (deleted && iResult > 0) {
				obj.addProperty("code", 200);
				obj.addProperty("message", "파일 삭제 성공");
			} else {
				obj.addProperty("code", 500);
				obj.addProperty("message", "파일 삭제 실패 (삭제 권한 또는 잠금 확인)");
			}

		} catch (Exception e) {
			obj.addProperty("code", 500);
			obj.addProperty("message", "서버 오류: " + e.getMessage());
		}

		return obj.toString();
	}

	/*
	 * part : 회계
	 * method : AccountPurchaseSave
	 * comment : 회계 -> 매입마감 저장
	 */
	@PostMapping("Account/AccountPurchaseSave")
	private String AccountPurchaseSave(@RequestBody List<Map<String, Object>> paramList) {

		int iResult = 0;

		for (Map<String, Object> paramMap : paramList) {
			System.out.println("[AccountPurchaseSave] sale_id=" + paramMap.get("sale_id") + " saleDate="
					+ paramMap.get("saleDate"));
			// 저장 전 기존 결제일자를 조회해서 저장 후 결제일자 변경 여부를 비교.
			Map<String, Object> oldPurchase = accountService.AccountPurchaseTallyTotalBySaleId(paramMap);
			String oldSaleDate = oldPurchase != null && oldPurchase.get("saleDate") != null
					? oldPurchase.get("saleDate").toString()
					: "";
			String newSaleDate = paramMap.get("saleDate") != null ? paramMap.get("saleDate").toString() : "";
			iResult += accountService.AccountPurchaseSave(paramMap);
			// 결제일자가 바뀐 경우 같은 값에서 saleDate만 이전 날짜로 바꿔 동일 프로시저를 한 번 더 태움.
			if (!oldSaleDate.isEmpty()
					&& !DateUtils.parseFlexibleDate(oldSaleDate).equals(DateUtils.parseFlexibleDate(newSaleDate))) {
				Map<String, Object> oldParamMap = new HashMap<>(paramMap);
				oldParamMap.put("saleDate", oldSaleDate);
				LocalDate oldDate = DateUtils.parseFlexibleDate(oldSaleDate);
				oldParamMap.put("year", oldDate.getYear());
				oldParamMap.put("month", oldDate.getMonthValue());
				iResult += accountService.TallySheetPaymentSave(oldParamMap);
			}
			// 여러 타입의 날짜형식을 매핑.
			LocalDate date = DateUtils.parseFlexibleDate(paramMap.get("saleDate").toString());
			// 손익표, 예산 적용을 위해 SaleDate 에서 연도와 월을 추출.
			int year = date.getYear(); // 2026
			int month = date.getMonthValue(); // 1~12
			paramMap.put("year", year);
			paramMap.put("month", month);
			iResult += accountService.TallySheetPaymentSave(paramMap);
		}

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 현장
	 * method : AccountTallyToPurchaseSave
	 * comment : 집계표 -> 집계표 수정 시, 매입마감도 반영
	 */
	@PostMapping(value = "/Account/AccountTallyToPurchaseSave", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
	public String AccountTallyToPurchaseSave(
			@RequestParam Map<String, String> params,
			@RequestPart(value = "file", required = false) MultipartFile file) {
		int iResult = 0;

		// ✅ String -> Object 맵으로 변환 (서비스에서 Object 기대하면)
		Map<String, Object> paramMap = new HashMap<>(params);

		// ✅ 프론트에서 보내는 필드명에 맞춰 날짜 파싱 (saleDate가 아니라 cell_date)
		String saleDateStr = String.valueOf(paramMap.get("saleDate"));
		if (saleDateStr == null || saleDateStr.trim().isEmpty() || "null".equalsIgnoreCase(saleDateStr)) {
			Object cellDate = paramMap.get("cell_date");
			if (cellDate != null)
				saleDateStr = String.valueOf(cellDate);
		}
		if (saleDateStr == null || saleDateStr.trim().isEmpty() || "null".equalsIgnoreCase(saleDateStr)) {
			Object cellDate = paramMap.get("cellDate");
			if (cellDate != null)
				saleDateStr = String.valueOf(cellDate);
		}
		paramMap.put("saleDate", saleDateStr);
		if (saleDateStr == null || saleDateStr.trim().isEmpty() || "null".equalsIgnoreCase(saleDateStr)) {
			saleDateStr = java.time.LocalDate.now().toString();
			paramMap.put("saleDate", saleDateStr);
		}

		// cash_receipt_type -> cashReceiptType ??
		if (paramMap.get("cashReceiptType") == null && paramMap.get("cash_receipt_type") != null) {
			paramMap.put("cashReceiptType", paramMap.get("cash_receipt_type"));
		}

		LocalDate date = DateUtils.parseFlexibleDate(saleDateStr);

		int year = date.getYear();
		int month = date.getMonthValue();
		paramMap.put("year", year);
		paramMap.put("month", month);

		// ✅ file 처리 필요하면 paramMap에 담거나 별도 저장 후 경로 넣기
		if (file != null && !file.isEmpty()) {
			try {
				String resultPath = saveReceiptFile(paramMap.get("sale_id").toString(), file);
				paramMap.put("receipt_image", resultPath);
			} catch (IOException e) {
				// TODO Auto-generated catch block
				e.printStackTrace();
			}
		}

		iResult += accountService.AccountPurchaseSave(paramMap);
		iResult += accountService.TallySheetPaymentSave(paramMap);

		JsonObject obj = new JsonObject();
		obj.addProperty("code", iResult > 0 ? 200 : 400);
		obj.addProperty("message", iResult > 0 ? "성공" : "실패");
		return obj.toString();
	}

	/*
	 * part : 회계
	 * method : AccountPurchaseDetailSave
	 * comment : 회계 -> 거래처 자료 입력 저장
	 */
	@PostMapping("Account/AccountPurchaseDetailSave")
	private String AccountPurchaseDetailSave(@RequestBody List<Map<String, Object>> paramList) {

		int iResult = 0;

		for (Map<String, Object> paramMap : paramList) {
			iResult += accountService.AccountPurchaseDetailSave(paramMap);
		}

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 회계
	 * method : AccountPurchaseTallyDelete
	 * comment : 회계 -> 매입집계 삭제
	 */
	@PostMapping("Account/AccountPurchaseTallyDelete")
	private String AccountPurchaseTallyDelete(@RequestBody Map<String, Object> params) {

		System.out.println(params);

		int iResult = 0;
		iResult += accountService.AccountPurchaseTallyDelete(params);

		LocalDate date;
		int year = 0;
		int month = 0;
		int day = 0;

		date = DateUtils.parseFlexibleDate(params.get("saleDate").toString());
		year = date.getYear(); // 2026
		month = date.getMonthValue(); // 1~12
		day = date.getDayOfMonth();

		// 손익표, 예산 적용을 위해 SaleDate 에서 연도와 월을 추출.
		params.put("year", year);
		params.put("month", month);
		params.put("day", day);
		params.put("status_yn", "N");

		iResult += accountService.TallySheetPaymentSave(params);

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 회계
	 * method : AccountPurchaseTallyDetailDelete
	 * comment : 회계 -> 매입집계 삭제
	 */
	@PostMapping("Account/AccountPurchaseTallyDetailDelete")
	private String AccountPurchaseTallyDetailDelete(@RequestBody Map<String, Object> params) {

		System.out.println(params);

		int iResult = 0;
		iResult += accountService.AccountPurchaseTallyDetailDelete(params);

		LocalDate date;
		int year = 0;
		int month = 0;
		int day = 0;

		date = DateUtils.parseFlexibleDate(params.get("saleDate").toString());
		year = date.getYear(); // 2026
		month = date.getMonthValue(); // 1~12
		day = date.getDayOfMonth();

		// 손익표, 예산 적용을 위해 SaleDate 에서 연도와 월을 추출.
		params.put("year", year);
		params.put("month", month);
		params.put("day", day);
		params.put("status_yn", "N");

		iResult += accountService.TallySheetPaymentSave(params);

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 운영,회계
	 * method : AccountIssueList
	 * comment : 운영,회계 -> 거래처 이슈 조회
	 */
	@GetMapping("Account/AccountIssueList")
	public String AccountDeadlineIssueList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountIssueList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 운영,회계
	 * method : AccountDeadlineIssueSave
	 * comment : 운영,회계 -> 거래처 이슈 저장
	 */
	@PostMapping("Account/AccountIssueSave")
	private String AccountIssueSave(@RequestBody Map<String, Object> paramMap) {

		// ✅ data 리스트 꺼내기
		List<Map<String, Object>> dataList = (List<Map<String, Object>>) paramMap.get("data");

		int iResult = 0;

		for (Map<String, Object> row : dataList) {
			iResult += accountService.AccountIssueSave(row);
		}

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 운영,영업
	 * method : AccountCommunicationMappingList
	 * comment : 운영,영업 -> 구분 조회
	 */
	@GetMapping("Account/AccountCommunicationMappingList")
	public String AccountCommunicationMappingList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountCommunicationMappingList(paramMap);
		return new Gson().toJson(resultList);
	}

	/*
	 * part : 운영,영업
	 * method : AccountCommunicationMappingSave
	 * comment : 운영,영업 -> 구분 저장
	 */
	@PostMapping("Account/AccountCommunicationMappingSave")
	private String AccountCommunicationMappingSave(@RequestBody Map<String, Object> paramMap) {
		List<Map<String, Object>> dataList = (List<Map<String, Object>>) paramMap.get("data");
		int iResult = 0;
		if (dataList != null) {
			for (Map<String, Object> row : dataList) {
				iResult += accountService.AccountCommunicationMappingSave(row);
			}
		}
		JsonObject obj = new JsonObject();
		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}
		return obj.toString();
	}

	/*
	 * part : 운영,영업
	 * method : AccountCommunicationMappingDelete
	 * comment : 운영,영업 -> 구분 삭제
	 */
	@PostMapping("Account/AccountCommunicationMappingDelete")
	private String AccountCommunicationMappingDelete(@RequestBody Map<String, Object> paramMap) {
		JsonObject obj = new JsonObject();
		List<Object> ids = (List<Object>) paramMap.get("ids");
		if (ids == null || ids.isEmpty()) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
			return obj.toString();
		}
		int iResult = accountService.AccountCommunicationMappingDelete(paramMap);
		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}
		return obj.toString();
	}

	/*
	 * part : 운영,영업
	 * method : AccountCommunicationList
	 * comment : 운영,영업 -> 마감이슈, 고객사이슈 조회
	 */
	@GetMapping("Account/AccountCommunicationList")
	public String AccountCommunicationList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.AccountCommunicationList(paramMap);
		return new Gson().toJson(resultList);
	}

	/*
	 * part : 운영,영업
	 * method : AccountCommunicationSave
	 * comment : 운영,영업 -> 마감이슈, 고객사이슈 저장
	 */
	@PostMapping("Account/AccountCommunicationSave")
	private String AccountCommunicationSave(@RequestBody Map<String, Object> paramMap) {
		List<Map<String, Object>> dataList = (List<Map<String, Object>>) paramMap.get("data");
		int iResult = 0;
		if (dataList != null) {
			for (Map<String, Object> row : dataList) {
				Object idxObj = row.get("idx");
				String idxStr = idxObj == null ? "" : idxObj.toString();
				if (idxStr == null || idxStr.trim().isEmpty()) {
					iResult += accountService.AccountCommunicationInsert(row);
				} else {
					iResult += accountService.AccountCommunicationUpdate(row);
				}
			}
		}
		JsonObject obj = new JsonObject();
		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}
		return obj.toString();
	}

	public double roundHalfUpToFirstDecimalSafe(double value) {
		// 1. double 값을 BigDecimal로 변환
		BigDecimal bd = new BigDecimal(String.valueOf(value));

		// 2. 소수점 1자리까지 반올림 (HALF_UP 모드)
		bd = bd.setScale(1, RoundingMode.HALF_UP);

		// 3. 다시 double로 변환하여 반환
		return bd.doubleValue();
	}

	/*
	 * part : 현장
	 * method : AccountMappingList
	 * comment : 현장 -> 집계표 -> 영수증 매장 확인 조회
	 */
	@GetMapping("Account/AccountMappingList")
	public List<Map<String, Object>> AccountMappingList(String account_id) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		
		resultList = accountService.AccountMappingList(account_id);

		return resultList;
	}

	/*
	 * part : 회계
	 * method : AccountPurchaseTallyList
	 * comment : 회계 -> 매입 -> 매입마감 조회
	 */
	@GetMapping("Account/AccountPurchaseTallyList")
	public String AccountPurchaseTallyList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		
		resultList = accountService.AccountPurchaseTallyList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : AccountPurchaseTallyForTallyTab
	 * comment : 회계 -> 거래처 자료 입력(TallyTab) 조회
	 */
	@GetMapping("Account/AccountPurchaseTallyForTallyTab")
	public String AccountPurchaseTallyForTallyTab(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		
		resultList = accountService.AccountPurchaseTallyForTallyTab(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : AccountPurchaseTallyList
	 * comment : 회계 -> 매입 -> 거래처 자료 입력 조회
	 */
	@GetMapping("Account/AccountPurchaseDetailList")
	public String AccountPurchaseDetailList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		
		resultList = accountService.AccountPurchaseDetailList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : AccountPurchaseTallyList_tmp
	 * comment : 회계 -> 매입 -> 거래처 자료 입력(임시) 조회
	 */
	@GetMapping("Account/AccountPurchaseDetailList_tmp")
	public String AccountPurchaseTallyList_tmp(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		
		resultList = accountService.AccountPurchaseDetailList_tmp(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : AccountPersonPurchaseTallyList
	 * comment : 회계 -> 개인구매 관리 -> 개인구매 조회
	 */
	@GetMapping("Account/AccountPersonPurchaseTallyList")
	public String AccountPersonPurchaseTallyList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		
		resultList = accountService.AccountPersonPurchaseTallyList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : AccountPersonPurchaseTallyListAll
	 * comment : 회계 -> 개인구매 영수증 마감 자료 전체 조회 (account_id 무관)
	 */
	@GetMapping("Account/AccountPersonPurchaseTallyListAll")
	public String AccountPersonPurchaseTallyListAll(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();

		resultList = accountService.AccountPersonPurchaseTallyListAll(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : TallyCompareSourceList
	 * comment : 회계 -> 집계표 비교 모달 -> 화면 기준 일자별 금액 조회 (screen: headoffice, accountcard, person, purchase)
	 */
	@GetMapping("Account/TallyCompareSourceList")
	public String TallyCompareSourceList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();

		resultList = accountService.TallyCompareSourceList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : AccountPurchaseTallyList_tmp
	 * comment : 회계 -> 개인구매 관리 -> 개인구매 상세 조회
	 */
	@GetMapping("Account/AccountPersonPurchaseDetailList")
	public String AccountPersonPurchaseDetailList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		
		resultList = accountService.AccountPersonPurchaseDetailList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : AccountCorporateCardPaymentAllSave
	 * comment : 회계 -> 개인구매 관리 -> 개인구매 저장
	 */
	@PostMapping("Account/AccountPersonPurchasePaymentAllSave")
	private String AccountPersonPurchasePaymentAllSave(@RequestBody Map<String, Object> paramMap) {

		// 1. 'main' 리스트 추출
		List<Map<String, Object>> mainList = (List<Map<String, Object>>) paramMap.get("main");

		// 2. 'item' 리스트 추출
		List<Map<String, Object>> itemList = (List<Map<String, Object>>) paramMap.get("item");

		int iResult = 0;

		if (mainList != null) {
			for (Map<String, Object> mainMap : mainList) {

				if (mainMap.get("sale_id").toString().isEmpty()) {

					String saleId = "";

					LocalDate date = LocalDate.now();
					LocalTime nowTime = LocalTime.now(); // 시:분:초
					LocalDateTime dateTime = LocalDateTime.of(date, nowTime);

					// 원하는 형식으로 출력 (예: 20251009152744)
					saleId = dateTime.format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS"));

					mainMap.put("sale_id", saleId);
				}

				// 저장 전 DB 기준 기존 결제일자/거래처/타입 조회 (변경 전 집계표 칸 재계산용)
				Map<String, Object> oldPurchase = accountService.AccountPurchaseTallyTotalBySaleId(mainMap);

				iResult += accountService.AccountPurchaseSave(mainMap);

				// 여러 타입의 날짜형식을 매핑.
				LocalDate date = DateUtils.parseFlexibleDate(mainMap.get("saleDate").toString());

				// 결제일자/거래처/타입이 바뀌면 변경 전 값으로 집계표·손익표·예산을 다시 합산
				if (oldPurchase != null && oldPurchase.get("saleDate") != null) {
					LocalDate oldDate = DateUtils.parseFlexibleDate(oldPurchase.get("saleDate").toString());
					String oldAccountId = String.valueOf(oldPurchase.get("account_id"));
					String oldType = String.valueOf(oldPurchase.get("type"));

					if (!oldDate.equals(date)
							|| !oldAccountId.equals(String.valueOf(mainMap.get("account_id")))
							|| !oldType.equals(String.valueOf(mainMap.get("type")))) {
						Map<String, Object> oldParamMap = new HashMap<>(mainMap);
						oldParamMap.put("saleDate", oldDate.toString());
						oldParamMap.put("account_id", oldAccountId);
						oldParamMap.put("type", oldPurchase.get("type"));
						oldParamMap.put("year", oldDate.getYear());
						oldParamMap.put("month", oldDate.getMonthValue());
						iResult += accountService.TallySheetPaymentSave(oldParamMap);
					}
				}

				int year = date.getYear(); // 2026
				int month = date.getMonthValue(); // 1~12

				// 손익표, 예산 적용을 위해 SaleDate 에서 연도와 월을 추출.
				mainMap.put("year", year);
				mainMap.put("month", month);

				iResult += accountService.TallySheetPaymentSave(mainMap);
			}
		}
		if (itemList != null) {
			for (Map<String, Object> itemMap : itemList) {
				iResult += accountService.AccountPurchaseDetailSave(itemMap);
			}
		}

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 현장
	 * method : AccountPurchaseTallyPaymentList
	 * comment : 집계표 -> 결제 리스트 조회
	 */
	@GetMapping("Account/AccountPurchaseTallyPaymentList")
	public String AccountPurchaseTallyPaymentList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();

		resultList = accountService.AccountPurchaseTallyPaymentList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : HeadOfficeCorporateCardList
	 * comment : 회계 -> 본사 법인카드 목록 조회
	 */
	@GetMapping("Account/HeadOfficeCorporateCardList")
	public String HeadOfficeCorporateCardList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();

		resultList = accountService.HeadOfficeCorporateCardList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : HeadOfficeCorporateCardPaymentList
	 * comment : 회계 -> 본사 법인카드 결제내역 조회
	 */
	@GetMapping("Account/HeadOfficeCorporateCardPaymentList")
	public String HeadOfficeCorporateCardPaymentList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		System.out.println(paramMap);
		resultList = accountService.HeadOfficeCorporateCardPaymentList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : HeadOfficeCorporateCardPaymentListAll
	 * comment : 회계 -> 본사 법인카드 결제내역 전체 조회 (account_id 무관)
	 */
	@GetMapping("Account/HeadOfficeCorporateCardPaymentListAll")
	public String HeadOfficeCorporateCardPaymentListAll(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = accountService.HeadOfficeCorporateCardPaymentListAll(paramMap);
		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : HeadOfficeCorporateCardPaymentDetailList
	 * comment : 회계 -> 본사 법인카드 결제 상세내역 조회
	 */
	@GetMapping("Account/HeadOfficeCorporateCardPaymentDetailList")
	public String HeadOfficeCorporateCardPaymentDetailList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();

		resultList = accountService.HeadOfficeCorporateCardPaymentDetailList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : HeadOfficeCorporateCardPaymentDelete
	 * comment : 회계 -> 본사 법인카드 결제내역 삭제
	 */
	@PostMapping("Account/HeadOfficeCorporateCardPaymentDelete")
	private String HeadOfficeCorporateCardPaymentDelete(@RequestBody Map<String, Object> params) {

		int iResult = 0;
		iResult += accountService.HeadOfficeCorporateCardPaymentDelete(params);

		LocalDate date;
		int year = 0;
		int month = 0;
		int day = 0;

		date = DateUtils.parseFlexibleDate(params.get("payment_dt").toString());
		year = date.getYear(); // 2026
		month = date.getMonthValue(); // 1~12
		day = date.getDayOfMonth();

		// 손익표, 예산 적용을 위해 SaleDate 에서 연도와 월을 추출.
		params.put("year", year);
		params.put("month", month);
		params.put("day", day);
		params.put("status_yn", "N");

		iResult += accountService.TallySheetCorporateCardPaymentSaveV2(params);

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 회계
	 * method : HeadOfficeCorporateCardPaymentDetailDelete
	 * comment : 회계 -> 본사 법인카드 결제내역 삭제
	 */
	@PostMapping("Account/HeadOfficeCorporateCardPaymentDetailDelete")
	private String HeadOfficeCorporateCardPaymentDetailDelete(@RequestBody Map<String, Object> params) {

		int iResult = 0;
		iResult += accountService.HeadOfficeCorporateCardPaymentDetailDelete(params);

		LocalDate date;
		int year = 0;
		int month = 0;
		int day = 0;

		date = DateUtils.parseFlexibleDate(params.get("payment_dt").toString());
		year = date.getYear(); // 2026
		month = date.getMonthValue(); // 1~12
		day = date.getDayOfMonth();

		// 손익표, 예산 적용을 위해 SaleDate 에서 연도와 월을 추출.
		params.put("year", year);
		params.put("month", month);
		params.put("day", day);
		params.put("status_yn", "N");

		iResult += accountService.TallySheetCorporateCardPaymentSaveV2(params);

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 회계
	 * method : HeadOfficeCorporateCardSave
	 * comment : 회계 -> 본사 법인카드 저장
	 */
	@PostMapping("Account/HeadOfficeCorporateCardSave")
	private String HeadOfficeCorporateCardSave(@RequestBody List<Map<String, Object>> paramList) {

		int iResult = 0;

		for (Map<String, Object> paramMap : paramList) {
			iResult += accountService.HeadOfficeCorporateCardSave(paramMap);
		}

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 회계
	 * method : EmployeeCorporateCardList
	 * comment : 회계 -> 직원 법인카드 목록 조회 (소지 직원 이름·부서 포함)
	 */
	@GetMapping("Account/EmployeeCorporateCardList")
	public String EmployeeCorporateCardList(@RequestParam Map<String, Object> paramMap) {
		return new Gson().toJson(accountService.EmployeeCorporateCardList(paramMap));
	}

	/*
	 * part : 회계
	 * method : EmployeeCorporateCardHolderList
	 * comment : 회계 -> 직원 법인카드 소지 직원으로 고를 수 있는 본사 직원 목록 조회
	 */
	@GetMapping("Account/EmployeeCorporateCardHolderList")
	public String EmployeeCorporateCardHolderList(@RequestParam Map<String, Object> paramMap) {
		return new Gson().toJson(accountService.EmployeeCorporateCardHolderList(paramMap));
	}

	/*
	 * part : 회계
	 * method : EmployeeCorporateCardSave
	 * comment : 회계 -> 직원 법인카드 등록·수정 (카드 목록을 한 번에 저장)
	 */
	@PostMapping("Account/EmployeeCorporateCardSave")
	public String EmployeeCorporateCardSave(@RequestBody List<Map<String, Object>> paramList) {
		int iResult = 0;
		for (Map<String, Object> paramMap : paramList) {
			iResult += accountService.EmployeeCorporateCardSave(paramMap);
		}

		JsonObject obj = new JsonObject();
		obj.addProperty("code", iResult > 0 ? 200 : 400);
		obj.addProperty("message", iResult > 0 ? "성공" : "실패");
		return obj.toString();
	}

	/*
	 * part : 회계
	 * method : EmployeeCorporateCardPaymentList
	 * comment : 회계 -> 선택한 연월(팀 선택 시 해당 팀만)의 직원 법인카드 사용내역 조회
	 */
	@GetMapping("Account/EmployeeCorporateCardPaymentList")
	public String EmployeeCorporateCardPaymentList(@RequestParam Map<String, Object> paramMap) {
		return new Gson().toJson(accountService.EmployeeCorporateCardPaymentList(paramMap));
	}

	/*
	 * part : 회계
	 * method : EmployeeCorporateCardPaymentSave
	 * comment : 회계 -> 직원 법인카드 사용내역 한 건 저장 (영수증 파일이 오면 저장 후 경로 반영, 응답에 sale_id 포함)
	 */
	@PostMapping(value = "Account/EmployeeCorporateCardPaymentSave", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
	public String EmployeeCorporateCardPaymentSave(
			@RequestParam Map<String, String> params,
			@RequestPart(value = "file", required = false) MultipartFile file) {
		Map<String, Object> paramMap = new HashMap<>(params);

		// 신규 행은 서버에서 사용내역 번호를 만든다.
		String saleId = String.valueOf(paramMap.getOrDefault("sale_id", "")).trim();
		if (saleId.isEmpty() || "null".equalsIgnoreCase(saleId)) {
			saleId = "EMP" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
		}
		paramMap.put("sale_id", saleId);

		JsonObject obj = new JsonObject();
		try {
			// 새 파일이 없으면 빈 값으로 보내 기존 영수증 경로를 유지한다.
			paramMap.put("receipt_image", file != null && !file.isEmpty() ? saveReceiptFile(saleId, file) : "");
		} catch (IOException e) {
			log.error("직원 법인카드 영수증 저장 실패: {}", e.getMessage(), e);
			obj.addProperty("code", 400);
			obj.addProperty("message", "영수증 파일 저장 실패");
			return obj.toString();
		}

		int iResult = accountService.EmployeeCorporateCardPaymentSave(paramMap);
		obj.addProperty("code", iResult > 0 ? 200 : 400);
		obj.addProperty("message", iResult > 0 ? "성공" : "실패");
		obj.addProperty("sale_id", saleId);
		return obj.toString();
	}

	/*
	 * part : 회계
	 * method : EmployeeCorporateCardPaymentDelete
	 * comment : 회계 -> 직원 법인카드 사용내역 삭제 (집계표와 무관하므로 del_yn만 변경)
	 */
	@PostMapping("Account/EmployeeCorporateCardPaymentDelete")
	public String EmployeeCorporateCardPaymentDelete(@RequestBody Map<String, Object> params) {
		int iResult = accountService.EmployeeCorporateCardPaymentDelete(params);
		JsonObject obj = new JsonObject();
		obj.addProperty("code", iResult > 0 ? 200 : 400);
		obj.addProperty("message", iResult > 0 ? "성공" : "실패");
		return obj.toString();
	}

	/*
	 * part : 회계
	 * method : HeadOfficeCorporateCardPaymentAllSave
	 * comment : 회계 -> 본사 법인카드 결제내역 전체 저장
	 */
	@PostMapping("Account/HeadOfficeCorporateCardPaymentAllSave")
	private String HeadOfficeCorporateCardPaymentAllSave(@RequestBody Map<String, Object> paramMap) {

		// 1. 'main' 리스트 추출
		List<Map<String, Object>> mainList = (List<Map<String, Object>>) paramMap.get("main");

		// 2. 'item' 리스트 추출
		List<Map<String, Object>> itemList = (List<Map<String, Object>>) paramMap.get("item");

		int iResult = 0;
		List<String> manualMasterSaleIds = new ArrayList<>();
		List<Map<String, Object>> orgDateProcs = new ArrayList<>();

		if (mainList != null) {
			for (Map<String, Object> mainMap : mainList) {
				String saleId = String.valueOf(mainMap.getOrDefault("sale_id", "")).trim();
				if (!saleId.isEmpty() && isHeadOfficeCorporateManualMasterAmount(mainMap)) {
					manualMasterSaleIds.add(saleId);
				}

				// 저장 전에 DB에서 기존 결제일자 조회
				String paymentDate = String.valueOf(mainMap.get("payment_dt"));
				if (!saleId.isEmpty()) {
					Map<String, Object> queryMap = new HashMap<>();
					queryMap.put("sale_id", saleId);
					String existingDt = accountService.HeadOfficeCorporateCardPaymentDtBySaleId(queryMap);
					if (existingDt != null && !existingDt.trim().isEmpty()
							&& !existingDt.trim().equals(paymentDate.trim())) {
						Map<String, Object> orgPaymentMap = new HashMap<>(mainMap);
						LocalDate orgPayDate = LocalDate.parse(existingDt.trim());
						orgPaymentMap.put("payment_dt", existingDt.trim());
						orgPaymentMap.put("year", orgPayDate.getYear());
						orgPaymentMap.put("month", orgPayDate.getMonthValue());
						orgDateProcs.add(orgPaymentMap);
					}
				}

				iResult += accountService.HeadOfficeCorporateCardPaymentSave(mainMap);

				// 손익표, 예산 프로시저 적용을 위한 연,월 추출.
				LocalDate payDate = LocalDate.parse(paymentDate);
				int year = payDate.getYear();
				int month = payDate.getMonthValue();

				mainMap.put("year", year);
				mainMap.put("month", month);

				iResult += accountService.TallySheetCorporateCardPaymentSaveV2(mainMap);
			}
		}
		if (itemList != null) {
			Map<String, Map<String, Object>> detailMasterBaseMap = new HashMap<>();

			for (Map<String, Object> itemMap : itemList) {
				accountService.HeadOfficeCorporateCardPaymentDetailLSave(itemMap);

				// 손익표, 예산 프로시저 적용을 위한 연,월 추출.
				String paymentDate = String.valueOf(itemMap.get("payment_dt")); // "2026-01-01"

				LocalDate payDate = LocalDate.parse(paymentDate); // 기본 ISO(yyyy-MM-dd) 파싱됨
				int year = payDate.getYear(); // 2026
				int month = payDate.getMonthValue(); // 1~12

				itemMap.put("year", year);
				itemMap.put("month", month);

				// type을 Integer로 보정 (프로시저 IN 파라미터가 INT)
				Object typeObj = itemMap.get("type");
				if (typeObj instanceof String) {
					try {
						itemMap.put("type", Integer.parseInt((String) typeObj));
					} catch (NumberFormatException ignored) {
					}
				}

				String saleId = String.valueOf(itemMap.getOrDefault("sale_id", "")).trim();
				if (!saleId.isEmpty()) {
					detailMasterBaseMap.putIfAbsent(saleId, itemMap);
				}

				// 집계표 적용 (detail 기준 v2)
				accountService.TallySheetCorporateCardPaymentSaveV2(itemMap);
			}

			for (Map.Entry<String, Map<String, Object>> entry : detailMasterBaseMap.entrySet()) {
				if (manualMasterSaleIds.contains(entry.getKey())) {
					continue;
				}

				Map<String, Object> baseMap = detailMasterBaseMap.get(entry.getKey());
				Map<String, Object> detailQuery = new HashMap<>();
				detailQuery.put("sale_id", entry.getKey());
				detailQuery.put("account_id", baseMap.get("account_id"));
				detailQuery.put("payment_dt", baseMap.get("payment_dt"));

				Map<String, Object> summary = summarizeHeadOfficeCorporateDetails(
						accountService.HeadOfficeCorporateCardPaymentDetailList(detailQuery));

				Map<String, Object> masterUpdate = new HashMap<>();
				masterUpdate.put("sale_id", entry.getKey());
				masterUpdate.put("account_id", baseMap.get("account_id"));
				masterUpdate.put("payment_dt", baseMap.get("payment_dt"));
				masterUpdate.put("total", summary.get("total"));
				masterUpdate.put("vat", summary.get("vat"));
				masterUpdate.put("taxFree", summary.get("taxFree"));
				masterUpdate.put("tax", summary.get("tax"));
				iResult += accountService.HeadOfficeCorporateCardPaymentSave(masterUpdate);
			}
		}

		// 이전 결제일자 집계표 동기화 (모든 저장 완료 후)
		for (Map<String, Object> orgMap : orgDateProcs) {
			accountService.TallySheetCorporateCardPaymentSaveV2(orgMap);
		}

		JsonObject obj = new JsonObject();
		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 회계
	 * method : AccountCorporateCardList
	 * comment : 회계 -> 현장 법인카드 목록 조회
	 */
	@GetMapping("Account/AccountCorporateCardList")
	public String AccountCorporateCardList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();

		resultList = accountService.AccountCorporateCardList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : AccountCorporateCardPaymentList
	 * comment : 회계 -> 현장 법인카드 결제내역 조회
	 */
	@GetMapping("Account/AccountCorporateCardPaymentList")
	public String AccountCorporateCardPaymentList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();

		resultList = accountService.AccountCorporateCardPaymentList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : AccountCorporateCardPaymentListAll
	 * comment : 회계 -> 현장 법인카드 결제내역 전체 조회 (account_id 무관)
	 */
	@GetMapping("Account/AccountCorporateCardPaymentListAll")
	public String AccountCorporateCardPaymentListAll(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();

		resultList = accountService.AccountCorporateCardPaymentListAll(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : AccountCorporateCardPaymentDetailList
	 * comment : 회계 -> 현장 법인카드 결제 상세내역 조회
	 */
	@GetMapping("Account/AccountCorporateCardPaymentDetailList")
	public String AccountCorporateCardPaymentDetailList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();

		resultList = accountService.AccountCorporateCardPaymentDetailList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : AccountCorporateCardSave
	 * comment : 현장 -> 현장 법인카드 저장
	 */
	@PostMapping("Account/AccountCorporateCardSave")
	private String AccountCorporateCardSave(@RequestBody List<Map<String, Object>> paramList) {

		int iResult = 0;

		for (Map<String, Object> paramMap : paramList) {
			iResult += accountService.AccountCorporateCardSave(paramMap);
			// iResult += accountService.TallySheetCorporateCardPaymentSaveV2(paramMap);
		}

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 회계
	 * method : AccountCorporateCardPaymentDelete
	 * comment : 회계 -> 현장 법인카드 결제내역 삭제
	 */
	@PostMapping("Account/AccountCorporateCardPaymentDelete")
	private String AccountCorporateCardPaymentDelete(@RequestBody Map<String, Object> params) {

		int iResult = 0;
		iResult += accountService.AccountCorporateCardPaymentDelete(params);

		LocalDate date;
		int year = 0;
		int month = 0;
		int day = 0;

		date = DateUtils.parseFlexibleDate(params.get("payment_dt").toString());
		year = date.getYear(); // 2026
		month = date.getMonthValue(); // 1~12
		day = date.getDayOfMonth();

		// 손익표, 예산 적용을 위해 SaleDate 에서 연도와 월을 추출.
		params.put("year", year);
		params.put("month", month);
		params.put("day", day);
		params.put("status_yn", "N");

		iResult += accountService.TallySheetCorporateCardPaymentSave(params);

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 회계
	 * method : AccountCorporateCardPaymentDetailDelete
	 * comment : 회계 -> 현장 법인카드 결제내역 삭제
	 */
	@PostMapping("Account/AccountCorporateCardPaymentDetailDelete")
	private String AccountCorporateCardPaymentDetailDelete(@RequestBody Map<String, Object> params) {

		int iResult = 0;
		iResult += accountService.AccountCorporateCardPaymentDetailDelete(params);

		LocalDate date;
		int year = 0;
		int month = 0;
		int day = 0;

		date = DateUtils.parseFlexibleDate(params.get("payment_dt").toString());
		year = date.getYear(); // 2026
		month = date.getMonthValue(); // 1~12
		day = date.getDayOfMonth();

		// 손익표, 예산 적용을 위해 SaleDate 에서 연도와 월을 추출.
		params.put("year", year);
		params.put("month", month);
		params.put("day", day);
		params.put("status_yn", "N");

		iResult += accountService.TallySheetCorporateCardPaymentSave(params);

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 회계
	 * method : AccountCorporateCardPaymentAllSave
	 * comment : 회계 -> 현장 법인카드 결제내역 전체 저장
	 */
	@PostMapping("Account/AccountCorporateCardPaymentAllSave")
	private String AccountCorporateCardPaymentAllSave(@RequestBody Map<String, Object> paramMap) {

		// 1. 'main' 리스트 추출
		List<Map<String, Object>> mainList = (List<Map<String, Object>>) paramMap.get("main");

		// 2. 'item' 리스트 추출
		List<Map<String, Object>> itemList = (List<Map<String, Object>>) paramMap.get("item");

		int iResult = 0;
		List<Map<String, Object>> orgDateProcs = new ArrayList<>();

		if (mainList != null) {
			for (Map<String, Object> mainMap : mainList) {
				// 손익표, 예산 프로시저용 연/월 계산 전에 입력값을 정규화한다.
				Object idxVal = mainMap.get("idx");
				if (idxVal != null && String.valueOf(idxVal).trim().isEmpty())
					mainMap.put("idx", null);
				String[] numKeys = { "total", "vat", "taxFree", "tax", "totalCard" };
				for (String k : numKeys) {
					Object v = mainMap.get(k);
					if (v == null || String.valueOf(v).trim().isEmpty())
						mainMap.put(k, 0);
				}
				String paymentDate = String.valueOf(mainMap.get("payment_dt"));
				if (paymentDate == null || paymentDate.trim().isEmpty() || "null".equalsIgnoreCase(paymentDate)) {
					paymentDate = java.time.LocalDate.now().toString();
					mainMap.put("payment_dt", paymentDate);
				}

				// 저장 전에 DB에서 기존 결제일자 조회
				String saleId = String.valueOf(mainMap.getOrDefault("sale_id", "")).trim();
				if (!saleId.isEmpty()) {
					Map<String, Object> queryMap = new HashMap<>();
					queryMap.put("sale_id", saleId);
					Map<String, Object> existing = accountService.AccountPurchaseTallyTotalBySaleId(queryMap);
					if (existing != null) {
						String existingDt = String.valueOf(existing.getOrDefault("saleDate", "")).trim();
						if (!existingDt.isEmpty() && !existingDt.equalsIgnoreCase("null")
								&& !existingDt.equals(paymentDate.trim())) {
							Map<String, Object> orgPaymentMap = new HashMap<>(mainMap);
							LocalDate orgPayDate = LocalDate.parse(existingDt);
							orgPaymentMap.put("payment_dt", existingDt);
							orgPaymentMap.put("year", orgPayDate.getYear());
							orgPaymentMap.put("month", orgPayDate.getMonthValue());
							orgDateProcs.add(orgPaymentMap);
						}
					}
				}

				iResult += accountService.AccountCorporateCardPaymentSave(mainMap);

				// 손익표, 예산 프로시저 적용을 위한 연,월 추출.
				LocalDate payDate = LocalDate.parse(paymentDate);
				int year = payDate.getYear();
				int month = payDate.getMonthValue();

				mainMap.put("year", year);
				mainMap.put("month", month);

				iResult += accountService.AccountCorporateCardPaymentToPurchaseTallySave(mainMap);

				iResult += accountService.TallySheetCorporateCardPaymentSave(mainMap);
			}
		}
		if (itemList != null) {
			for (Map<String, Object> itemMap : itemList) {
				iResult += accountService.AccountCorporateCardPaymentDetailLSave(itemMap);
			}
		}

		// 이전 결제일자 집계표 동기화 (모든 저장 완료 후)
		for (Map<String, Object> orgMap : orgDateProcs) {
			accountService.TallySheetCorporateCardPaymentSave(orgMap);
		}

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 인사
	 * method : AccountMemberDispatchMappingSave
	 * comment : 현장관리 -> 현장 직원관리 -> 직원파출 매핑정보 저장
	 */
	@PostMapping("Account/AccountMemberDispatchMappingSave")
	private String AccountMemberDispatchMappingSave(@RequestBody List<Map<String, Object>> paramList) {

		int iResult = 0;

		for (Map<String, Object> paramMap : paramList) {
			String del_yn = String.valueOf(paramMap.getOrDefault("del_yn", "N")).toUpperCase();
			paramMap.put("del_yn", del_yn);
			// 직원파출관리 모달 저장은 tb_account_record.type을 항상 6으로 강제
			if (!"Y".equals(del_yn)) {
				paramMap.put("type", 6);
			}

			Object idxObj = paramMap.get("idx");
			String idxStr = String.valueOf(idxObj == null ? "" : idxObj).trim();
			boolean hasIdx = !idxStr.isEmpty() && !"null".equalsIgnoreCase(idxStr);
			Map<String, Object> beforeMapping = null;

			// 직원파출 시간은 tb_account_record 기준이라 수정 전 키를 먼저 확보해 둠
			if (hasIdx) {
				Map<String, Object> oneParam = new HashMap<>();
				oneParam.put("idx", idxObj);
				beforeMapping = accountService.AccountMemberDispatchMappingOne(oneParam);
			}

			iResult += accountService.AccountMemberDispatchMappingSave(paramMap);

			// 매핑 저장과 별도로 직원파출 근무기록은 tb_account_record에 유지
			if (!"Y".equals(del_yn) && paramMap.get("dispatch_account_id") != null) {
				String dispatchAccountId = String.valueOf(paramMap.get("dispatch_account_id"));
				paramMap.put("account_id", dispatchAccountId);

				int updatedRecord = 0;
				if (beforeMapping != null && !beforeMapping.isEmpty()) {
					Map<String, Object> updateRecordParam = new HashMap<>();
					updateRecordParam.put("old_account_id",
							String.valueOf(beforeMapping.getOrDefault("dispatch_account_id", "")));
					updateRecordParam.put("old_member_id", String.valueOf(beforeMapping.getOrDefault("member_id", "")));
					updateRecordParam.put("old_record_year", beforeMapping.get("record_year"));
					updateRecordParam.put("old_record_month", beforeMapping.get("record_month"));
					updateRecordParam.put("old_record_date", beforeMapping.get("record_date"));
					updateRecordParam.put("old_type", 6);

					updateRecordParam.put("new_account_id", dispatchAccountId);
					updateRecordParam.put("new_member_id", paramMap.get("member_id"));
					updateRecordParam.put("new_record_year", paramMap.get("record_year"));
					updateRecordParam.put("new_record_month", paramMap.get("record_month"));
					updateRecordParam.put("new_record_date", paramMap.get("record_date"));
					updateRecordParam.put("new_type", 6);
					updateRecordParam.put("new_start_time", paramMap.get("start_time"));
					updateRecordParam.put("new_end_time", paramMap.get("end_time"));
					updateRecordParam.put("new_note", paramMap.get("note"));
					updateRecordParam.put("new_salary", paramMap.get("salary"));

					updatedRecord = accountService.AccountMemberRecordUpdateByOldKey(updateRecordParam);
				}

				if (updatedRecord > 0) {
					iResult += updatedRecord;
				} else {
					iResult += accountService.AccountMemberRecordSave(paramMap);
				}
			}
		}

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 인사
	 * method : AccountMemberDispatchMappingList
	 * comment : 인사 -> 직원파출 매핑 조회
	 */
	@GetMapping("Account/AccountMemberDispatchMappingList")
	public String AccountMemberDispatchMappingList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();

		resultList = accountService.AccountMemberDispatchMappingList(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : MarginRateList
	 * comment : 회계 -> 웰스토리·아워홈 매입 이익률 목록 조회 (rate_year 필수, account_id·type 선택)
	 */
	@GetMapping("Account/MarginRateList")
	public String MarginRateList(@RequestParam Map<String, Object> paramMap) {
		return new Gson().toJson(accountService.MarginRateList(paramMap));
	}

	/*
	 * part : 회계
	 * method : MarginRateSave
	 * comment : 회계 -> 거래처·공급사·연월 이익률과 도소매 웰스토리 분류 이익률 저장
	 *           이후 수집부터 저장 요율 적용. 기존 매입 재계산은 입고일별 수동 재수집 대상
	 */
	@PostMapping("Account/MarginRateSave")
	public String MarginRateSave(@RequestBody List<Map<String, Object>> paramList) {
		JsonObject obj = new JsonObject();
		try {
			int iResult = accountService.MarginRateSave(paramList);
			obj.addProperty("code", paramList.isEmpty() ? 400 : 200);
			obj.addProperty("message", paramList.isEmpty() ? "저장할 이익률이 없습니다." : "성공");
			obj.addProperty("affectedRows", iResult);
		} catch (IllegalArgumentException e) {
			obj.addProperty("code", 400);
			obj.addProperty("message", e.getMessage());
		}
		return obj.toString();
	}

	// 지정 입고 품목의 웰스토리 대·중분류 확인
	@PostMapping("Account/WelstoryMarginItemClassLookup")
	public ResponseEntity<?> WelstoryMarginItemClassLookup(@RequestParam String soldTo, @RequestParam String date,
			@RequestParam List<String> itemCodes) {
		try {
			return ResponseEntity.ok(accountService.WelstoryMarginItemClassLookup(soldTo, date, itemCodes));
		} catch (IllegalArgumentException e) {
			return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
		} catch (IllegalStateException e) {
			return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("message", e.getMessage()));
		}
	}

	/*
	 * part : 회계
	 * method : AccountPurchaseTallyV2List
	 * comment : 회계 -> 매입(본사용) 조회
	 */
	@GetMapping("Account/AccountPurchaseTallyV2List")
	public String AccountPurchaseTallyV2List(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();

		resultList = accountService.AccountPurchaseTallyV2List(paramMap);

		return new Gson().toJson(resultList);
	}

	/*
	 * part : 회계
	 * method : AccountPurchaseTallyV2Save
	 * comment : 회계 -> 매입(본사용) 저장
	 */
	@PostMapping("Account/AccountPurchaseTallyV2Save")
	private String AccountPurchaseTallyV2Save(@RequestBody List<Map<String, Object>> paramList) {

		int iResult = 0;

		for (Map<String, Object> paramMap : paramList) {

			Object saleIdObj = paramMap.get("sale_id");

			// null이거나 문자열로 변환했을 때 비어있다면 생성
			if (saleIdObj == null || saleIdObj.toString().trim().isEmpty()) {

				// 원하는 형식으로 출력 (예: 20251009152744)
				LocalDate date = LocalDate.now();
				LocalTime nowTime = LocalTime.now(); // 시:분:초
				LocalDateTime dateTime = LocalDateTime.of(date, nowTime);

				// 원하는 형식으로 출력 (예: 20251009152744)
				String saleId = dateTime.format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS"));

				paramMap.put("sale_id", saleId);
			}

			iResult += accountService.AccountPurchaseTallyV2Save(paramMap);
		}

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	// 본사 법인카드 상세 전체 행을 master 금액으로 합산
	private Map<String, Object> summarizeHeadOfficeCorporateDetails(List<Map<String, Object>> detailList) {
		Map<String, Object> summary = new HashMap<>();
		summary.put("total", 0);
		summary.put("vat", 0);
		summary.put("taxFree", 0);
		summary.put("tax", 0);

		if (detailList == null) {
			return summary;
		}

		for (Map<String, Object> itemMap : detailList) {
			int amount = parseHeadOfficeCorporateCardAmount(itemMap.get("amount"));
			int taxType = parseHeadOfficeCorporateCardTaxType(itemMap.get("taxType"));

			summary.put("total", ((Integer) summary.get("total")) + amount);

			if (taxType == 1) {
				int vat = amount / 11;
				summary.put("vat", ((Integer) summary.get("vat")) + vat);
				summary.put("tax", ((Integer) summary.get("tax")) + amount - vat);
			} else if (taxType == 2) {
				summary.put("taxFree", ((Integer) summary.get("taxFree")) + amount);
			}
		}

		return summary;
	}

	// 상단 금액을 수기 수정한 행은 상세 기준 자동계산으로 다시 덮지 않는다.
	private boolean isHeadOfficeCorporateManualMasterAmount(Map<String, Object> mainMap) {
		Object value = mainMap.get("manualMasterAmount");
		if (value instanceof Boolean) {
			return (Boolean) value;
		}
		return "true".equalsIgnoreCase(String.valueOf(value));
	}

	// 금액 문자열을 저장 계산용 숫자로 변환
	private int parseHeadOfficeCorporateCardAmount(Object value) {
		try {
			return Integer.parseInt(String.valueOf(value == null ? "0" : value).replaceAll("[^0-9-]", ""));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	// 과세구분 값을 저장 계산용 코드로 변환
	private int parseHeadOfficeCorporateCardTaxType(Object value) {
		if (value == null)
			return 0;
		String text = String.valueOf(value).trim();
		if (text.isEmpty())
			return 0;
		try {
			return Integer.parseInt(text);
		} catch (NumberFormatException e) {
			String lower = text.toLowerCase();
			if (lower.contains("면세") || lower.contains("taxfree") || lower.contains("tax_free"))
				return 2;
			if (lower.contains("과세") || lower.contains("taxable") || "tax".equals(lower))
				return 1;
			if (lower.contains("알수") || lower.contains("unknown"))
				return 3;
			return 0;
		}
	}

	/*
	 * part : 회계
	 * method : AccountPurchaseTallyV2Delete
	 * comment : 거래처 자료 입력 삭제
	 */
	@PostMapping("Account/AccountPurchaseTallyV2Delete")
	public String AccountPurchaseTallyV2Delete(@RequestBody Map<String, Object> paramMap) {

		int iResult = 0;

		iResult = accountService.AccountPurchaseTallyV2Delete(paramMap);

		JsonObject obj = new JsonObject();

		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}

		return obj.toString();
	}

	/*
	 * part : 회계
	 * method : MonthLockOverrideGet
	 * comment : 회계 월 마감 수정권한 조회
	 */
	@GetMapping("/Accounting/MonthLockOverride")
	public String MonthLockOverrideGet(@RequestParam Map<String, Object> paramMap) {
		Map<String, Object> result = accountService.MonthLockOverrideGet(paramMap);

		JsonObject obj = new JsonObject();
		if (result != null) {
			Object val = result.get("is_override");
			int isOverride = (val != null) ? Integer.parseInt(val.toString()) : 0;
			obj.addProperty("is_override", isOverride);
		} else {
			obj.addProperty("is_override", 0);
		}
		return obj.toString();
	}

	/*
	 * part : 회계
	 * method : MonthLockOverrideSave
	 * comment : 회계 월 마감 수정권한 저장/수정
	 */
	@PostMapping("/Accounting/MonthLockOverride")
	public String MonthLockOverrideSave(@RequestBody Map<String, Object> paramMap) {
		int iResult = accountService.MonthLockOverrideSave(paramMap);

		JsonObject obj = new JsonObject();
		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}
		return obj.toString();
	}

	/*
	 * part : 현장
	 * method : AccountRecordLockList
	 * comment : 출근부 -> 거래처/연/월 기준 잠금 기간 목록 조회
	 *           (account_id, record_year, record_month)
	 */
	@GetMapping("/Account/AccountRecordLockList")
	public String AccountRecordLockList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = accountService.AccountRecordLockList(paramMap);
		return new Gson().toJson(resultList);
	}

	/*
	 * part : 현장
	 * method : AccountRecordLockSave
	 * comment : 출근부 -> 주간(W)/월간(M) 기간 잠금 및 해제 저장
	 *           start_day ~ end_day 는 해당 월 안의 일자, lock_yn = Y(잠금) / N(해제)
	 *           월간(M)은 전체 거래처 잠금으로 account_id = 'ALL' 로 저장
	 */
	@PostMapping("/Account/AccountRecordLockSave")
	public String AccountRecordLockSave(@RequestBody Map<String, Object> paramMap) {
		JsonObject obj = new JsonObject();

		if ("M".equals(String.valueOf(paramMap.get("lock_type")))) {
			paramMap.put("account_id", "ALL");
		}

		Integer startDay = toRecordLockInt(paramMap.get("start_day"));
		Integer endDay = toRecordLockInt(paramMap.get("end_day"));
		String lockType = String.valueOf(paramMap.get("lock_type"));
		String lockYn = String.valueOf(paramMap.get("lock_yn"));
		String accountId = paramMap.get("account_id") == null ? "" : String.valueOf(paramMap.get("account_id")).trim();

		// 잠금 범위/구분값이 올바르지 않으면 저장하지 않음
		if (accountId.isEmpty() || startDay == null || endDay == null || startDay < 1 || endDay > 31
				|| startDay > endDay || !("W".equals(lockType) || "M".equals(lockType))
				|| !("Y".equals(lockYn) || "N".equals(lockYn))) {
			obj.addProperty("code", 400);
			obj.addProperty("message", "잠금 요청값이 올바르지 않습니다.");
			return obj.toString();
		}

		// 월 마감 중에는 주간 잠금/해제 불가 (월 마감 해제 후 진행)
		if ("W".equals(lockType)) {
			List<Map<String, Object>> locks = accountService.AccountRecordLockList(paramMap);
			for (Map<String, Object> lock : locks) {
				if ("M".equals(String.valueOf(lock.get("lock_type")))) {
					obj.addProperty("code", 400);
					obj.addProperty("message", "월 마감되어 있습니다. 월 마감을 먼저 해제한 후 진행해주세요.");
					return obj.toString();
				}
			}
		}

		int iResult = accountService.AccountRecordLockSave(paramMap);
		if (iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
		} else {
			obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
		}
		return obj.toString();
	}

	// 출근부 잠금 검사용 숫자 변환 (값이 없거나 숫자가 아니면 null)
	private Integer toRecordLockInt(Object value) {
		if (value == null)
			return null;
		try {
			return Integer.parseInt(String.valueOf(value).trim());
		} catch (NumberFormatException e) {
			return null;
		}
	}

	// 저장 요청 행 중 잠긴(마감) 거래처/일자가 있으면 안내 문구를, 없으면 null을 반환하는 메서드
	// 출근부 저장 / 유틸 엑셀 업로드 / 통합 출근부 등록 API 진입 시 호출된다.
	@SafeVarargs
	private final String findRecordLockMessage(List<Map<String, Object>>... rowLists) {
		// 거래처_연_월 단위로 잠금 목록을 한 번만 조회하기 위한 캐시
		Map<String, List<Map<String, Object>>> lockCache = new HashMap<>();

		for (List<Map<String, Object>> rows : rowLists) {
			if (rows == null)
				continue;
			for (Map<String, Object> row : rows) {
				String accountId = row.get("account_id") == null ? "" : String.valueOf(row.get("account_id")).trim();
				Integer y = toRecordLockInt(row.get("record_year"));
				Integer m = toRecordLockInt(row.get("record_month"));
				Integer d = toRecordLockInt(row.get("record_date"));
				if (accountId.isEmpty() || y == null || m == null || d == null)
					continue;

				List<Map<String, Object>> locks = lockCache.computeIfAbsent(accountId + "_" + y + "_" + m, k -> {
					Map<String, Object> p = new HashMap<>();
					p.put("account_id", accountId);
					p.put("record_year", y);
					p.put("record_month", m);
					return accountService.AccountRecordLockList(p);
				});

				for (Map<String, Object> lock : locks) {
					Integer s = toRecordLockInt(lock.get("start_day"));
					Integer e = toRecordLockInt(lock.get("end_day"));
					if (s != null && e != null && d >= s && d <= e) {
						String lockLabel = "M".equals(String.valueOf(lock.get("lock_type"))) ? "월 마감" : "주간 마감";
						return y + "년 " + m + "월 출근부가 " + lockLabel + "되어 있습니다.\n잠금 해제 후 저장해주세요.";
					}
				}
			}
		}
		return null;
	}

	// 월 단위 일괄 등록(유틸 엑셀 / 통합 재택) 전 잠금 검사 메서드
	// 등록 대상 거래처 또는 기존 배정 거래처에 해당 월 잠금(주/월)이 하나라도 있으면 안내 문구 반환, 없으면 null
	// source : util(유틸 엑셀 업로드) / home(통합 출근부 재택 등록)
	private String findMonthLockMessage(List<Map<String, Object>> rows, String source) {
		if (rows == null || rows.isEmpty())
			return null;

		Object recordYear = rows.get(0).get("record_year");
		Object recordMonth = rows.get(0).get("record_month");

		java.util.Set<Object> accountIds = new java.util.LinkedHashSet<>();
		java.util.Set<Object> memberIds = new java.util.LinkedHashSet<>();
		for (Map<String, Object> row : rows) {
			Object aid = row.get("account_id");
			if (aid != null && !String.valueOf(aid).trim().isEmpty())
				accountIds.add(aid);
			Object mid = row.get("member_id");
			if (mid != null && !String.valueOf(mid).trim().isEmpty())
				memberIds.add(mid);
		}

		Map<String, Object> p = new HashMap<>();
		p.put("record_year", recordYear);
		p.put("record_month", recordMonth);
		p.put("account_ids", new ArrayList<>(accountIds));
		p.put("member_ids", new ArrayList<>(memberIds));
		p.put("source", source);

		return monthLockMessage(p);
	}

	// 월 잠금 검사 쿼리를 실행해 잠금이 있으면 안내 문구, 없으면 null 반환
	// (record_year, record_month, account_ids, member_ids, source)
	private String monthLockMessage(Map<String, Object> p) {
		Map<String, Object> lock = accountService.AccountRecordMonthLockCheck(p);
		if (lock == null)
			return null;

		Object accountName = lock.get("account_name") != null ? lock.get("account_name") : lock.get("account_id");
		String lockLabel = "M".equals(String.valueOf(lock.get("lock_type"))) ? "월 마감" : "주간 마감";
		return accountName + " " + p.get("record_year") + "년 " + p.get("record_month") + "월은 " + lockLabel
				+ "되어 있습니다.\n월 전체 등록이므로 잠금 해제 후 등록해주세요.";
	}

	/*
	 * part : 현장
	 * method : AccountRecordMonthLockCheck
	 * comment : 출근부 -> 유틸 엑셀 업로드 / 통합 재택 등록 버튼 클릭 시 사전 잠금 검사
	 *           (record_year, record_month, account_ids[], member_ids[], source=util|home)
	 *           잠금이 있으면 code 423 + 안내 문구, 없으면 code 200
	 */
	@PostMapping("/Account/AccountRecordMonthLockCheck")
	public String AccountRecordMonthLockCheck(@RequestBody Map<String, Object> paramMap) {
		String lockMessage = monthLockMessage(paramMap);
		if (lockMessage != null) {
			return recordLockedResponse(lockMessage);
		}
		JsonObject obj = new JsonObject();
		obj.addProperty("code", 200);
		obj.addProperty("locked", false);
		return obj.toString();
	}

	// 마감 기간 포함 시 프론트로 내려주는 응답 (code 423, locked=true)
	private String recordLockedResponse(String message) {
		JsonObject obj = new JsonObject();
		obj.addProperty("code", 423);
		obj.addProperty("locked", true);
		obj.addProperty("message", message);
		return obj.toString();
	}

	// 웰스토리 SW-FD 주문API 입고내역 수동 동기화(백필용).
	// date 파라미터 없이 호출하면 당일/전일/전전일/전전전일, "YYYYMMDD"를 넘기면 그 날짜의 입고내역을 다시 조회해서 저장한다.
	// 스케줄러가 매일 17시에 자동으로 돌리는 것과 완전히 같은 로직(AccountService.WelstoryPurchaseSync)을 그대로 타므로,
	// 이미 저장된 날짜를 다시 호출해도 sale_id/item_id 기준 UPDATE만 되고 중복 저장되지 않는다.
	@PostMapping("/Account/WelstoryPurchaseSyncManual")
	public String WelstoryPurchaseSyncManual(@RequestParam(required = false) String date) {
		int saveCount = (date == null || date.isBlank())
				? accountService.WelstoryPurchaseSync()
				: accountService.WelstoryPurchaseSync(date);

		JsonObject obj = new JsonObject();
		obj.addProperty("code", 200);
		obj.addProperty("message", "성공");
		obj.addProperty("saveCount", saveCount);
		return obj.toString();
	}

	// 아워홈 주문 입고내역 수동 동기화(백필용).
	// date 없이 호출하면 당일/전일/전전일/전전전일, "YYYYMMDD"를 넘기면 그 날짜의 입고내역을 다시 조회해서 저장한다.
	// 스케줄러와 같은 로직(AccountService.OurhomePurchaseSync)이라 재실행해도 sale_id 기준으로 갱신만 된다.
	@PostMapping("/Account/OurhomePurchaseSyncManual")
	public String OurhomePurchaseSyncManual(@RequestParam(required = false) String date) {
		int saveCount = (date == null || date.isBlank())
				? accountService.OurhomePurchaseSync()
				: accountService.OurhomePurchaseSync(date);

		JsonObject obj = new JsonObject();
		obj.addProperty("code", 200);
		obj.addProperty("message", "성공");
		obj.addProperty("saveCount", saveCount);
		return obj.toString();
	}

	// 웰스토리 판가 전문 수동 수집(테스트·재수집용).
	// year(순기년도 YYYY) + period(순기 2자리)의 전체 판가를 사업장마다 조회해 tb_supplier_api_log에 저장한다.
	// soldTo(웰스토리 사업장코드)를 넘기면 그 사업장만 조회한다.
	@PostMapping("/Account/WelstoryPriceSyncManual")
	public String WelstoryPriceSyncManual(@RequestParam String year, @RequestParam String period,
			@RequestParam(required = false) String soldTo) {
		Map<String, Object> result = accountService.WelstoryPriceSync(year, period, soldTo);

		JsonObject obj = new JsonObject();
		obj.addProperty("code", 200);
		obj.addProperty("message", "성공");
		obj.addProperty("success", (Integer) result.get("success"));
		obj.addProperty("empty", (Integer) result.get("empty"));
		obj.addProperty("failed", (Integer) result.get("failed"));
		obj.addProperty("failedSites", (String) result.get("failedSites"));
		return obj.toString();
	}

	// 웰스토리 순기 전체 판가를 서버 CSV 파일로 추출(수동 실행용, EC2에서 localhost로 호출).
	// 응답의 file이 생성된 CSV 절대경로, rows가 기록한 판가 행 수.
	@PostMapping("/Account/WelstoryPriceExportManual")
	public String WelstoryPriceExportManual(@RequestParam String year, @RequestParam String period,
			@RequestParam(required = false) String soldTo) {
		Map<String, Object> result = accountService.WelstoryPriceExport(year, period, soldTo);

		JsonObject obj = new JsonObject();
		obj.addProperty("code", 200);
		obj.addProperty("message", "성공");
		obj.addProperty("file", (String) result.get("file"));
		obj.addProperty("rows", (Integer) result.get("rows"));
		obj.addProperty("success", (Integer) result.get("success"));
		obj.addProperty("empty", (Integer) result.get("empty"));
		obj.addProperty("failed", (Integer) result.get("failed"));
		obj.addProperty("failedSites", (String) result.get("failedSites"));
		return obj.toString();
	}

	// 아워홈 판가 전문 수동 수집(테스트·재수집용).
	// date(납품일, YYYYMMDD)가 발주 가능일인 아워홈 사업장마다 판가 전체를 조회해 tb_supplier_api_log에 저장한다.
	// siteCode(아워홈 사업장코드)를 넘기면 그 사업장만 조회한다.
	@PostMapping("/Account/OurhomePriceSyncManual")
	public String OurhomePriceSyncManual(@RequestParam String date, @RequestParam(required = false) String siteCode) {
		Map<String, Object> result = accountService.OurhomePriceSync(date, siteCode);

		JsonObject obj = new JsonObject();
		obj.addProperty("code", 200);
		obj.addProperty("message", "성공");
		obj.addProperty("success", (Integer) result.get("success"));
		obj.addProperty("skipped", (Integer) result.get("skipped"));
		obj.addProperty("failed", (Integer) result.get("failed"));
		obj.addProperty("failedSites", (String) result.get("failedSites"));
		return obj.toString();
	}

	/*
	 * part    : 현장
	 * method  : PurchaseRequestUserInfo
	 * comment : 현장 -> 구입요청 -> 로그인 사용자 기준 거래처명 + 1차결재자 조회
	 */
	@GetMapping("/FieldBoard/PurchaseRequestUserInfo")
	public String PurchaseRequestUserInfo(@RequestParam Map<String, Object> paramMap) {
		Map<String, Object> result = accountService.PurchaseRequestUserInfo(paramMap);
		return new Gson().toJson(result != null ? result : new HashMap<>());
	}

	/*
	 * part    : 현장
	 * method  : PurchaseManagerList
	 * comment : 현장 -> 구입 업장관리 -> 관리자 목록 (department=5, position=2,3)
	 */
	@GetMapping("/Account/PurchaseManagerList")
	public String PurchaseManagerList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> list = accountService.PurchaseManagerList(paramMap);
		return new Gson().toJson(list != null ? list : new ArrayList<>());
	}

	/*
	 * part    : 현장
	 * method  : PurchaseAccountList
	 * comment : 현장 -> 구입 업장관리 -> 전체 거래처 목록
	 */
	@GetMapping("/Account/PurchaseAccountList")
	public String PurchaseAccountList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> list = accountService.PurchaseAccountList(paramMap);
		return new Gson().toJson(list != null ? list : new ArrayList<>());
	}

	/*
	 * part    : 현장
	 * method  : PurchaseManagerAccountMapList
	 * comment : 현장 -> 구입 업장관리 -> 관리자별 매핑 거래처 목록
	 */
	@GetMapping("/Account/PurchaseManagerAccountMapList")
	public String PurchaseManagerAccountMapList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> list = accountService.PurchaseManagerAccountMapList(paramMap);
		return new Gson().toJson(list != null ? list : new ArrayList<>());
	}

	/*
	 * part    : 현장
	 * method  : PurchaseManagerAccountMapSave
	 * comment : 현장 -> 구입 업장관리 -> 관리자-거래처 매핑 저장 (기존 삭제 후 재등록)
	 */
	@SuppressWarnings("unchecked")
	@PostMapping("/Account/PurchaseManagerAccountMapSave")
	public String PurchaseManagerAccountMapSave(@RequestBody Map<String, Object> payload) {
		JsonObject obj = new JsonObject();
		try {
			String managerUserId = payload.getOrDefault("user_id", "").toString().trim();
			if (managerUserId.isEmpty()) {
				obj.addProperty("code", 400);
				obj.addProperty("message", "관리자 ID가 없습니다.");
				return obj.toString();
			}

			List<Map<String, Object>> list = new ArrayList<>();
			Object rawList = payload.get("list");
			if (rawList instanceof List) {
				list = (List<Map<String, Object>>) rawList;
			}

			accountService.PurchaseManagerAccountMapSave(managerUserId, list);

			obj.addProperty("code", 200);
			obj.addProperty("message", "저장되었습니다.");
		} catch (Exception e) {
			obj.addProperty("code", 500);
			obj.addProperty("message", "저장 중 오류: " + e.getMessage());
		}
		return obj.toString();
	}

	/*
	 * part    : 현장
	 * method  : PurchaseBuyerList
	 * comment : 현장 -> 구입 업장관리 -> 구매 체크 담당자 후보(운영팀)와 지정 여부(buyer_yn)
	 *           전자결재 관리 FP 구매여부 저장 권한 판단에도 사용
	 */
	@GetMapping("/Account/PurchaseBuyerList")
	public String PurchaseBuyerList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> list = accountService.PurchaseBuyerList(paramMap);
		return new Gson().toJson(list != null ? list : new ArrayList<>());
	}

	/*
	 * part    : 현장
	 * method  : PurchaseBuyerSave
	 * comment : 현장 -> 구입 업장관리 -> 구매 체크 담당자 저장 (전체 삭제 후 재등록)
	 *           요청: { reg_user_id, user_ids: ["sh9", ...] }
	 */
	@SuppressWarnings("unchecked")
	@PostMapping("/Account/PurchaseBuyerSave")
	public String PurchaseBuyerSave(@RequestBody Map<String, Object> payload) {
		JsonObject obj = new JsonObject();
		try {
			List<String> userIds = new ArrayList<>();
			Object rawList = payload.get("user_ids");
			if (rawList instanceof List) {
				for (Object id : (List<Object>) rawList) {
					String userId = id == null ? "" : id.toString().trim();
					if (!userId.isEmpty())
						userIds.add(userId);
				}
			}
			String regUserId = payload.getOrDefault("reg_user_id", "").toString().trim();

			accountService.PurchaseBuyerSave(userIds, regUserId);

			obj.addProperty("code", 200);
			obj.addProperty("message", "저장되었습니다.");
		} catch (Exception e) {
			obj.addProperty("code", 500);
			obj.addProperty("message", "저장 중 오류: " + e.getMessage());
		}
		return obj.toString();
	}

	// ===================== 출, 퇴근 기록 =====================
	// 웹(the_full) 전용 API. 거리 오차 계산은 클라이언트(웹)에서 수행하고, 서버는 그 값을 저장하면서
	// 등록기기(tb_member_device) 승인 여부만 추가로 검증한다.
	// 식별 기준은 user_id(로그인 계정)가 아니라 account_id + user_name(이름) 이다.
	// ✅ phone_last4(휴대폰 뒷자리 4자리): 같은 사업장에 동명이인이 있을 때 구분하기 위해 추가.
	//    모바일앱(thefull-m)은 이 값을 안 보낼 수 있으므로, 비어 있으면 ""로 채워서 저장한다
	//    (tb_member_device.phone_last4 / tb_commute_record.phone_last4가 NOT NULL DEFAULT ''이기 때문).

	private String normalizeCommuteText(Object value) {
		return value == null ? "" : String.valueOf(value).trim();
	}

	/*
	 * method : AccountCoordinateInfo
	 * comment : 출, 퇴근 기록 -> 사업장 기준 좌표 조회
	 */
	@PostMapping("/Account/AccountCoordinateInfo")
	public String AccountCoordinateInfo(@RequestBody Map<String, Object> paramMap) {
		Map<String, Object> result = accountService.AccountCoordinateInfo(paramMap);
		return new Gson().toJson(result == null ? new HashMap<>() : result);
	}

	/*
	 * method : CommuteSave
	 * comment : 출, 퇴근 기록 -> 출근/퇴근 저장. 등록기기 승인 여부를 먼저 검증한 뒤 하루 1행으로 upsert.
	 */
	@PostMapping("/Account/CommuteSave")
	public ResponseEntity<String> CommuteSave(@RequestBody Map<String, Object> paramMap) {
		JsonObject obj = new JsonObject();

		String accountId = normalizeCommuteText(paramMap.get("account_id"));
		String userName = normalizeCommuteText(paramMap.get("user_name"));
		String phoneLast4 = normalizeCommuteText(paramMap.get("phone_last4"));
		String tDate = normalizeCommuteText(paramMap.get("t_date"));
		String deviceToken = normalizeCommuteText(paramMap.get("device_token"));

		if (accountId.isEmpty() || userName.isEmpty() || tDate.isEmpty()) {
			obj.addProperty("msg", "필수 정보가 누락되었습니다.");
			return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(obj.toString());
		}

		// 앱에서 본사/영양사 계정으로 로그인한 사용자 아이디 (조리사/조리원은 빈 값)
		String userId = normalizeCommuteText(paramMap.get("user_id"));

		try {
			if (!userId.isEmpty()) {
				// 로그인 사용자 출퇴근: 기기 승인 대신 계정 상태·이름·근무지(본사 HQ / 영양사 소속 거래처)를 확인
				Map<String, Object> paramUser = new HashMap<>();
				paramUser.put("user_id", userId);
				Map<String, Object> loginUser = accountService.CommuteLoginUserInfo(paramUser);

				String loginUserType = loginUser == null ? "" : normalizeCommuteText(loginUser.get("user_type"));
				String expectedAccountId = "1".equals(loginUserType) || "2".equals(loginUserType)
						? "HQ"
						: "3".equals(loginUserType) ? normalizeCommuteText(loginUser.get("account_id")) : "";

				if (loginUser == null || expectedAccountId.isEmpty() || !expectedAccountId.equals(accountId)
						|| !userName.equals(normalizeCommuteText(loginUser.get("user_name")))) {
					obj.addProperty("reason", "LOGIN_USER_INVALID");
					obj.addProperty("msg", "로그인 계정 정보를 확인할 수 없습니다.\n다시 로그인해 주세요.");
					return ResponseEntity.status(HttpStatus.FORBIDDEN).body(obj.toString());
				}
			}

			// 1) 등록기기 승인 검증 (account_id + user_name + phone_last4 기준, 로그인 사용자는 생략)
			Map<String, Object> paramDevice = new HashMap<>();
			paramDevice.put("account_id", accountId);
			paramDevice.put("user_name", userName);
			paramDevice.put("phone_last4", phoneLast4);
			Map<String, Object> deviceInfo = accountService.CommuteDeviceInfo(paramDevice);

			String approvedYn = deviceInfo == null ? "N" : normalizeCommuteText(deviceInfo.get("approve_yn")).toUpperCase();
			String approvedToken = deviceInfo == null ? "" : normalizeCommuteText(deviceInfo.get("device_token"));
			String pendingToken = deviceInfo == null ? "" : normalizeCommuteText(deviceInfo.get("pending_device_token"));

			boolean isApprovedDevice = "Y".equals(approvedYn) && !approvedToken.isEmpty()
					&& !deviceToken.isEmpty() && approvedToken.equals(deviceToken);

			if (userId.isEmpty() && !isApprovedDevice) {
				// ✅ 승인 대기중인 요청이 이미 이 기기로 올라가 있는 경우와, 완전히 새 기기인 경우를 구분해서 안내
				boolean alreadyPendingThisDevice = !pendingToken.isEmpty() && !deviceToken.isEmpty()
						&& pendingToken.equals(deviceToken);

				if (alreadyPendingThisDevice) {
					obj.addProperty("reason", "PENDING");
					obj.addProperty("msg", "기기 등록 승인 대기중입니다. 관리자 승인 후 출퇴근이 가능합니다.");
				} else {
					// ✅ 새 기기 - 자동으로 등록 요청을 남긴다 (직원이 따로 버튼을 안 눌러도 되게)
					try {
						Map<String, Object> autoRequest = new HashMap<>();
						autoRequest.put("account_id", accountId);
						autoRequest.put("user_name", userName);
						autoRequest.put("phone_last4", phoneLast4);
						autoRequest.put("device_token", deviceToken);
						autoRequest.put("device_name", normalizeCommuteText(paramMap.get("device_name")));
						accountService.CommuteDeviceRequest(autoRequest);
					} catch (Exception ignore) {
						// 자동 등록 요청 실패는 무시하고 아래 안내 메시지는 그대로 내려준다
					}
					obj.addProperty("reason", "NEW_DEVICE");
					obj.addProperty("msg", "새로운 기기입니다.\n관리자 승인 후 출퇴근이 가능합니다.");
				}
				return ResponseEntity.status(HttpStatus.FORBIDDEN).body(obj.toString());
			}

			// ✅ 대리출근 방지: 오늘 이 기기(device_token)로 이미 다른 사람 이름이 찍혀있으면 차단.
			//    (예: 한 사람이 동료 폰을 빌려서, 혹은 동료 폰으로 대신 출퇴근을 찍어주는 경우를 막기 위함)
			Map<String, Object> paramDeviceUsage = new HashMap<>();
			paramDeviceUsage.put("account_id", accountId);
			paramDeviceUsage.put("device_token", deviceToken);
			paramDeviceUsage.put("t_date", tDate);
			// 로그인 사용자는 계정으로 본인 확인이 끝났으므로 기기 기준 대리출근 확인 생략
			List<Map<String, Object>> todayIdentities = userId.isEmpty()
					? accountService.SelectCommuteIdentitiesByDeviceToken(paramDeviceUsage)
					: new java.util.ArrayList<>();
			for (Map<String, Object> identity : todayIdentities) {
				String otherUserName = normalizeCommuteText(identity.get("user_name"));
				String otherPhoneLast4 = normalizeCommuteText(identity.get("phone_last4"));
				if (!otherUserName.equals(userName) || !otherPhoneLast4.equals(phoneLast4)) {
					obj.addProperty("reason", "DEVICE_IDENTITY_CONFLICT");
					obj.addProperty("msg", "이 기기로 오늘 이미 " + otherUserName + "님의 출퇴근이 기록되어 있습니다.\n본인 기기로 출퇴근해주세요.");
					return ResponseEntity.status(HttpStatus.CONFLICT).body(obj.toString());
				}
			}

			// 출퇴근 기록 식별은 account_id + user_name + phone_last4 기준, user_id는 로그인 사용자만 함께 저장
			Map<String, Object> record = new HashMap<>();
			record.put("user_id", userId);
			record.put("user_name", userName);
			record.put("account_id", accountId);
			record.put("phone_last4", phoneLast4);
			record.put("t_date", tDate);
			record.put("start_time", paramMap.get("start_time"));
			record.put("end_time", paramMap.get("end_time"));
			record.put("st_x_coordinate", paramMap.get("st_x_coordinate"));
			record.put("st_y_coordinate", paramMap.get("st_y_coordinate"));
			record.put("st_error_margin", paramMap.get("st_error_margin"));
			record.put("ed_x_coordinate", paramMap.get("ed_x_coordinate"));
			record.put("ed_y_coordinate", paramMap.get("ed_y_coordinate"));
			record.put("ed_error_margin", paramMap.get("ed_error_margin"));
			record.put("device_token", deviceToken);

			accountService.CommuteSave(record);

			obj.addProperty("msg", "저장되었습니다.");
			return ResponseEntity.ok(obj.toString());
		} catch (Exception e) {
			e.printStackTrace();
			obj.addProperty("msg", "출퇴근 저장 중 오류가 발생했습니다.");
			return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(obj.toString());
		}
	}

	/*
	 * method : CommuteTodayStatus
	 * comment : 출, 퇴근 기록 -> 오늘 출퇴근 진행상태 조회 (웹 화면의 출근/퇴근 버튼 상태 제어용, account_id + user_name 기준)
	 */
	@GetMapping("/Account/CommuteTodayStatus")
	public String CommuteTodayStatus(@RequestParam Map<String, Object> paramMap) {
		paramMap.put("phone_last4", normalizeCommuteText(paramMap.get("phone_last4")));
		// 조회 기준일: 앱이 보낸 폰 날짜, 없으면(웹·구버전 앱) 서버 기준 한국 날짜
		if (normalizeCommuteText(paramMap.get("t_date")).isEmpty()) {
			paramMap.put("t_date", LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).toString());
		}
		Map<String, Object> result = accountService.CommuteTodayStatus(paramMap);
		return new Gson().toJson(result == null ? new HashMap<>() : result);
	}

	/*
	 * method : CommuteRecordList
	 * comment : 출, 퇴근 기록 -> 출퇴근 기록 목록 조회
	 */
	@GetMapping("/Account/CommuteRecordList")
	public String CommuteRecordList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = accountService.CommuteRecordList(paramMap);
		return new Gson().toJson(resultList);
	}

	/*
	 * method : CommuteMemberPhoneList
	 * comment : 출, 퇴근 기록 -> 출근부 인원(직원/파출) 휴대폰 뒷자리 조회 (year, month)
	 */
	@GetMapping("/Account/CommuteMemberPhoneList")
	public String CommuteMemberPhoneList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = accountService.CommuteMemberPhoneList(paramMap);
		return new Gson().toJson(resultList);
	}

	/*
	 * method : CommuteAppVersionInfo
	 * comment : 출퇴근 앱 -> 앱 진입 시 강제 업데이트 여부 판단용 최신 요구 버전 조회 (platform: android/ios)
	 */
	@GetMapping("/Account/CommuteAppVersionInfo")
	public String CommuteAppVersionInfo(@RequestParam Map<String, Object> paramMap) {
		Map<String, Object> result = accountService.CommuteAppVersionInfo(paramMap);
		return new Gson().toJson(result == null ? new HashMap<>() : result);
	}

	/*
	 * method : CommutePrivacyConsentStatus
	 * comment : 출퇴근 앱 -> 이 사람(account_id+user_name+phone_last4)이 개인정보(이름/휴대폰 뒷자리/GPS 위치/기기식별자)
	 *           수집에 이미 동의했는지 조회. device_token은 재설치 시 바뀔 수 있어 사람 기준으로 판단한다.
	 */
	@GetMapping("/Account/CommutePrivacyConsentStatus")
	public String CommutePrivacyConsentStatus(@RequestParam Map<String, Object> paramMap) {
		paramMap.put("phone_last4", normalizeCommuteText(paramMap.get("phone_last4")));
		Map<String, Object> result = accountService.CommutePrivacyConsentStatus(paramMap);
		return new Gson().toJson(result == null ? new HashMap<>() : result);
	}

	/*
	 * method : CommutePrivacyConsentAgree
	 * comment : 출퇴근 앱 -> 개인정보 수집 동의 저장. device_token은 참고용으로만 같이 저장하고,
	 *           동의 여부 판단은 tb_member_device와 동일한 사람 기준(account_id+user_name+phone_last4)으로 한다.
	 */
	@PostMapping("/Account/CommutePrivacyConsentAgree")
	public ResponseEntity<String> CommutePrivacyConsentAgree(@RequestBody Map<String, Object> paramMap) {
		JsonObject obj = new JsonObject();
		String accountId = normalizeCommuteText(paramMap.get("account_id"));
		String userName = normalizeCommuteText(paramMap.get("user_name"));
		paramMap.put("phone_last4", normalizeCommuteText(paramMap.get("phone_last4")));

		if (accountId.isEmpty() || userName.isEmpty()) {
			obj.addProperty("msg", "본인 정보를 먼저 확인해 주세요.");
			return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(obj.toString());
		}

		try {
			accountService.CommutePrivacyConsentAgree(paramMap);
			obj.addProperty("msg", "동의가 저장되었습니다.");
			return ResponseEntity.ok(obj.toString());
		} catch (Exception e) {
			e.printStackTrace();
			obj.addProperty("msg", "동의 저장 중 오류가 발생했습니다.");
			return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(obj.toString());
		}
	}

	/*
	 * method : CommuteDeviceInfo
	 * comment : 출, 퇴근 기록 -> 등록기기(승인/요청) 상태 조회 (account_id + user_name + phone_last4 기준)
	 */
	@GetMapping("/Account/CommuteDeviceInfo")
	public String CommuteDeviceInfo(@RequestParam Map<String, Object> paramMap) {
		paramMap.put("phone_last4", normalizeCommuteText(paramMap.get("phone_last4")));
		Map<String, Object> result = accountService.CommuteDeviceInfo(paramMap);
		return new Gson().toJson(result);
	}

	/*
	 * method : CommuteRegisteredAccountList
	 * comment : 출퇴근 앱 -> 이름 + 휴대폰 뒷자리 + 현재 기기 토큰으로 이미 승인된 근무지 목록 조회(최근 승인 순).
	 *           앱에서 이름/뒷자리만 입력해도 근무지를 자동 선택하기 위해 사용한다.
	 */
	@GetMapping("/Account/CommuteRegisteredAccountList")
	public String CommuteRegisteredAccountList(@RequestParam Map<String, Object> paramMap) {
		String userName = normalizeCommuteText(paramMap.get("user_name"));
		String phoneLast4 = normalizeCommuteText(paramMap.get("phone_last4"));
		String deviceToken = normalizeCommuteText(paramMap.get("device_token"));

		if (userName.isEmpty() || phoneLast4.isEmpty() || deviceToken.isEmpty()) {
			return "[]";
		}

		paramMap.put("user_name", userName);
		paramMap.put("phone_last4", phoneLast4);
		paramMap.put("device_token", deviceToken);
		List<Map<String, Object>> resultList = accountService.CommuteRegisteredAccountList(paramMap);
		return new Gson().toJson(resultList);
	}

	/*
	 * method : CommuteDeviceOwnerCheck
	 * comment : 출, 퇴근 기록 -> 대리출근 방지: 본인확인 시 이 device_token이 이미 "다른 이름"으로
	 *           승인돼 있는지 확인한다. 충돌이 감지되면 tb_member_device_conflict_log에 이력을 남긴다.
	 *           "같은 사람"인지 여부는 user_name만으로 판단한다(account_id, phone_last4는 안 봄 -
	 *           이유는 SelectApprovedDeviceOwner 주석 참고). 즉 이름이 같으면 뒷자리가 달라도(번호
	 *           오타/변경) 충돌로 안 잡고 그냥 새 phone_last4로 미승인 상태가 되어 재승인 절차를 탄다.
	 */
	@GetMapping("/Account/CommuteDeviceOwnerCheck")
	public String CommuteDeviceOwnerCheck(@RequestParam Map<String, Object> paramMap) {
		JsonObject obj = new JsonObject();

		String accountId = normalizeCommuteText(paramMap.get("account_id"));
		String userName = normalizeCommuteText(paramMap.get("user_name"));
		String phoneLast4 = normalizeCommuteText(paramMap.get("phone_last4"));
		String deviceToken = normalizeCommuteText(paramMap.get("device_token"));
		String deviceName = normalizeCommuteText(paramMap.get("device_name"));

		if (accountId.isEmpty() || userName.isEmpty() || deviceToken.isEmpty()) {
			obj.addProperty("conflict", false);
			return obj.toString();
		}

		try {
			Map<String, Object> paramCheck = new HashMap<>();
			paramCheck.put("account_id", accountId);
			paramCheck.put("user_name", userName);
			paramCheck.put("phone_last4", phoneLast4);
			paramCheck.put("device_token", deviceToken);

			Map<String, Object> owner = accountService.SelectApprovedDeviceOwner(paramCheck);

			if (owner == null) {
				obj.addProperty("conflict", false);
				return obj.toString();
			}

			String ownerUserName = normalizeCommuteText(owner.get("user_name"));

			try {
				Map<String, Object> logParam = new HashMap<>();
				logParam.put("account_id", accountId);
				logParam.put("user_name", userName);
				logParam.put("phone_last4", phoneLast4);
				logParam.put("device_token", deviceToken);
				logParam.put("device_name", deviceName);
				logParam.put("owner_account_id", normalizeCommuteText(owner.get("account_id")));
				logParam.put("owner_user_name", ownerUserName);
				logParam.put("owner_phone_last4", normalizeCommuteText(owner.get("phone_last4")));
				logParam.put("event_type", DEVICE_CONFLICT_EVENT_CONFIRM);
				accountService.InsertMemberDeviceConflictLog(logParam);
			} catch (Exception ignore) {
				// 이력 저장 실패는 무시하고 아래 안내는 그대로 내려준다
			}

			obj.addProperty("conflict", true);
			obj.addProperty("owner_user_name", ownerUserName);
			obj.addProperty("msg", "이미 " + ownerUserName + "님의 근무기록으로 등록되어 있습니다.");
		} catch (Exception e) {
			e.printStackTrace();
			obj.addProperty("conflict", false);
		}

		return obj.toString();
	}

	/*
	 * method : CommuteDeviceRequest
	 * comment : 출, 퇴근 기록 -> 등록기기 신규등록/변경 요청 (관리자 승인 전까지는 미승인 상태)
	 */
	@PostMapping("/Account/CommuteDeviceRequest")
	public String CommuteDeviceRequest(@RequestBody Map<String, Object> paramMap) {
		JsonObject obj = new JsonObject();

		String accountId = normalizeCommuteText(paramMap.get("account_id"));
		String userName = normalizeCommuteText(paramMap.get("user_name"));
		String phoneLast4 = normalizeCommuteText(paramMap.get("phone_last4"));
		String deviceToken = normalizeCommuteText(paramMap.get("device_token"));

		if (accountId.isEmpty() || userName.isEmpty() || phoneLast4.isEmpty() || deviceToken.isEmpty()) {
			obj.addProperty("code", "400");
			obj.addProperty("msg", "필수 정보가 누락되었습니다.");
			return obj.toString();
		}

		paramMap.put("phone_last4", phoneLast4);

		try {
			accountService.CommuteDeviceRequest(paramMap);
			obj.addProperty("code", "200");
			obj.addProperty("msg", "기기 등록 요청이 접수되었습니다. 관리자 승인 후 사용할 수 있습니다.");
		} catch (Exception e) {
			e.printStackTrace();
			obj.addProperty("code", "500");
			obj.addProperty("msg", "기기 등록 요청 중 오류가 발생했습니다.");
		}
		return obj.toString();
	}

	/*
	 * method : CommuteDeviceRequestList
	 * comment : 출, 퇴근 기록 -> 승인 대기중인 등록기기 요청 목록 (관리자)
	 */
	@GetMapping("/Account/CommuteDeviceRequestList")
	public String CommuteDeviceRequestList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = accountService.CommuteDeviceRequestList(paramMap);
		return new Gson().toJson(resultList);
	}

	/*
	 * method : CommuteDeviceList
	 * comment : 출, 퇴근 기록 -> 승인 완료된 등록기기(사람+기기) 전체 목록 (관리자)
	 */
	@GetMapping("/Account/CommuteDeviceList")
	public String CommuteDeviceList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = accountService.CommuteDeviceList(paramMap);
		return new Gson().toJson(resultList);
	}

	/*
	 * method : CommuteDeviceApprove
	 * comment : 출, 퇴근 기록 -> 등록기기 요청 승인/반려 (account_id + user_name + phone_last4 기준)
	 *           승인 시 이름이 같은 다른 행이 이미 이 device_token을 승인받아 놓았는지 확인해서:
	 *           (1) 이름이 다른데 같은 기기가 이미 승인돼 있으면 대리출근 확실 -> 무조건 거부(409).
	 *           (2) 이름은 같은데 phone_last4가 다른 행이 이미 승인돼 있으면, 그 행의 device_token이
	 *               이번 것과 같은지(sameDevice)에 따라 다르게 확인받는다:
	 *               - 같은 기기: 본인(번호 오타/변경)일 가능성이 높다. "같은 사람 맞는지"만 확인하고,
	 *                 "다른 사람"이라고 답해도 승인은 거부한다(같은 기기가 두 사람에게 동시에 승인되는
	 *                 것 자체를 절대 허용하지 않기 위함 - stale_decision=DIFFERENT_PERSON + sameDevice
	 *                 조합은 409로 막는다).
	 *               - 다른 기기: 동명이인(진짜 다른 사람)일 가능성이 높다. "같은 사람(기기변경)인지
	 *                 다른 사람(동명이인)인지"를 확인받아, 같은 사람이면 예전 행을 정리하고, 다른
	 *                 사람이면 예전 행은 그대로 두고 이번 요청만 승인한다(둘 다 안전 - 기기가 다르므로
	 *                 이중승인 위험이 없다).
	 *           관리자가 아직 확인하지 않은 첫 호출은 code="428"(needs_confirm)로 판단에 필요한 정보
	 *           (same_device, stale_phone_last4, stale_device_name)를 내려주고, 관리자가 고른 결과를
	 *           stale_decision("SAME_PERSON" | "DIFFERENT_PERSON")으로 다시 요청해야 실제로 처리된다.
	 */
	@PostMapping("/Account/CommuteDeviceApprove")
	public String CommuteDeviceApprove(@RequestBody Map<String, Object> paramMap) {
		JsonObject obj = new JsonObject();

		String accountId = normalizeCommuteText(paramMap.get("account_id"));
		String userName = normalizeCommuteText(paramMap.get("user_name"));
		String phoneLast4 = normalizeCommuteText(paramMap.get("phone_last4"));
		String approve = normalizeCommuteText(paramMap.get("approve")).toUpperCase();
		String staleDecision = normalizeCommuteText(paramMap.get("stale_decision")).toUpperCase();

		if (accountId.isEmpty() || userName.isEmpty()) {
			obj.addProperty("code", "400");
			obj.addProperty("msg", "필수 정보가 누락되었습니다.");
			return obj.toString();
		}

		paramMap.put("phone_last4", phoneLast4);

		try {
			if ("Y".equals(approve)) {
				// ✅ 대리출근 방지(옵션 B): 승인하려는 pending_device_token이 이미 "다른 사람"에게
				//    승인된 기기라면 승인 자체를 막는다. (같은 기기가 두 사람 이름으로 동시에
				//    승인 상태가 되는 것을 서버 단에서 원천 차단)
				Map<String, Object> pendingInfo = accountService.CommuteDeviceInfo(paramMap);
				String pendingToken = pendingInfo == null ? "" : normalizeCommuteText(pendingInfo.get("pending_device_token"));

				// ✅ 동시 클릭 방지: 이 device_token에 대해서는 아래 "이미 승인돼 있는지 확인 ->
				//    (필요 시 정리) -> 실제 승인"이 한 번에 하나씩만 실행되도록 device_token 단위로
				//    잠근다. 잠그지 않으면 서로 다른 관리자(또는 더블클릭)가 같은 기기에 대한 승인을
				//    거의 동시에 요청했을 때, 둘 다 "아직 이중승인 아님"으로 확인을 통과해버려 결국
				//    같은 기기가 두 행에서 동시에 승인되는 경합 상태가 생길 수 있다.
				Object approveLock = pendingToken.isEmpty() ? new Object()
						: DEVICE_APPROVE_LOCKS.computeIfAbsent(pendingToken, k -> new Object());

				synchronized (approveLock) {
				if (!pendingToken.isEmpty()) {
					Map<String, Object> ownerCheck = new HashMap<>();
					ownerCheck.put("account_id", accountId);
					ownerCheck.put("user_name", userName);
					ownerCheck.put("phone_last4", phoneLast4);
					ownerCheck.put("device_token", pendingToken);

					Map<String, Object> owner = accountService.SelectApprovedDeviceOwner(ownerCheck);

					if (owner != null) {
						String ownerUserName = normalizeCommuteText(owner.get("user_name"));

						try {
							Map<String, Object> logParam = new HashMap<>();
							logParam.put("account_id", accountId);
							logParam.put("user_name", userName);
							logParam.put("phone_last4", phoneLast4);
							logParam.put("device_token", pendingToken);
							logParam.put("device_name", normalizeCommuteText(pendingInfo.get("pending_device_name")));
							logParam.put("owner_account_id", normalizeCommuteText(owner.get("account_id")));
							logParam.put("owner_user_name", ownerUserName);
							logParam.put("owner_phone_last4", normalizeCommuteText(owner.get("phone_last4")));
							logParam.put("event_type", DEVICE_CONFLICT_EVENT_APPROVE);
							accountService.InsertMemberDeviceConflictLog(logParam);
						} catch (Exception ignore) {
							// 이력 저장 실패는 무시하고 아래 승인 거부 응답은 그대로 내려준다
						}

						obj.addProperty("code", "409");
						obj.addProperty("msg", "이 기기는 이미 " + ownerUserName + "님에게 승인된 기기라서 승인할 수 없습니다.");
						return obj.toString();
					}

					// ✅ 이름은 같은 다른 phone_last4 행이 이미 승인되어 있는지 확인 (device_token은
					//    조건에 안 넣고 같이 받아와서 아래서 sameDevice를 직접 판단한다).
					Map<String, Object> staleCheck = new HashMap<>();
					staleCheck.put("account_id", accountId);
					staleCheck.put("user_name", userName);
					staleCheck.put("phone_last4", phoneLast4);

					Map<String, Object> staleRow = accountService.SelectApprovedDeviceBySameName(staleCheck);

					if (staleRow != null) {
						String staleLast4 = normalizeCommuteText(staleRow.get("phone_last4"));
						String staleDeviceToken = normalizeCommuteText(staleRow.get("device_token"));
						String staleDeviceName = normalizeCommuteText(staleRow.get("device_name"));
						boolean sameDevice = !staleDeviceToken.isEmpty() && staleDeviceToken.equals(pendingToken);

						if (staleDecision.isEmpty()) {
							// 관리자가 아직 판단하지 않았다 - 처리하지 않고 확인부터 요청한다.
							obj.addProperty("code", "428");
							obj.addProperty("needs_confirm", true);
							obj.addProperty("same_device", sameDevice);
							obj.addProperty("stale_phone_last4", staleLast4);
							obj.addProperty("stale_device_name", staleDeviceName);
							obj.addProperty(
									"msg",
									sameDevice
											? ("이 기기는 이미 " + userName + "(" + staleLast4 + ")님으로 승인되어 있습니다.\n"
													+ "같은 사람이 맞으면 계속 진행해주세요.")
											: (userName + "(" + staleLast4 + ")님으로 이미 다른 기기("
													+ (staleDeviceName.isEmpty() ? "등록된 기기" : staleDeviceName) + ")가 승인되어 있습니다.\n"
													+ "같은 사람이 기기를 바꾼 것인지, 이름만 같은 다른 사람(동명이인)인지 확인해주세요.")
							);
							return obj.toString();
						}

						if ("DIFFERENT_PERSON".equals(staleDecision)) {
							if (sameDevice) {
								// 같은 기기인데 "다른 사람"이라고 확인했다 - 그러면 같은 기기가 두
								// 사람에게 동시에 승인되어버리므로, 이 조합은 대리출근 의심으로 보고
								// 승인 자체를 막는다(이력도 남긴다).
								try {
									Map<String, Object> logParam = new HashMap<>();
									logParam.put("account_id", accountId);
									logParam.put("user_name", userName);
									logParam.put("phone_last4", phoneLast4);
									logParam.put("device_token", pendingToken);
									logParam.put("device_name", normalizeCommuteText(pendingInfo.get("pending_device_name")));
									logParam.put("owner_account_id", accountId);
									logParam.put("owner_user_name", userName);
									logParam.put("owner_phone_last4", staleLast4);
									logParam.put("event_type", DEVICE_CONFLICT_EVENT_APPROVE);
									accountService.InsertMemberDeviceConflictLog(logParam);
								} catch (Exception ignore) {
									// 이력 저장 실패는 무시
								}

								obj.addProperty("code", "409");
								obj.addProperty(
										"msg",
										"같은 기기가 이미 " + userName + "(" + staleLast4 + ")님에게 승인되어 있어, 다른 사람이라면 이 요청은 승인할 수 없습니다."
								);
								return obj.toString();
							}
							// 기기가 다르면 동명이인이 확실하므로, 예전 행은 그대로 두고 이번 요청만 승인 진행.
						} else if ("SAME_PERSON".equals(staleDecision)) {
							// 같은 사람(번호 정정/기기변경)이 맞다고 확인 - 예전 행의 승인을 해제한다.
							Map<String, Object> clearParam = new HashMap<>();
							clearParam.put("account_id", normalizeCommuteText(staleRow.get("account_id")));
							clearParam.put("user_name", normalizeCommuteText(staleRow.get("user_name")));
							clearParam.put("phone_last4", staleLast4);
							accountService.ClearDeviceApproval(clearParam);
						}
					}
				}

				// 대기 중인 기기가 없으면(이미 승인/반려된 요청에 다시 승인이 들어온 경우) 0건 처리된다.
				if (accountService.CommuteDeviceApprove(paramMap) == 0) {
					obj.addProperty("code", "409");
					obj.addProperty("msg", "이미 처리된 요청입니다. 목록을 새로고침해 주세요.");
					return obj.toString();
				}
				obj.addProperty("msg", "기기 등록을 승인했습니다.");
				} // synchronized (approveLock)
			} else {
				accountService.CommuteDeviceReject(paramMap);
				obj.addProperty("msg", "기기 등록 요청을 반려했습니다.");
			}
			obj.addProperty("code", "200");
		} catch (Exception e) {
			e.printStackTrace();
			obj.addProperty("code", "500");
			obj.addProperty("msg", "처리 중 오류가 발생했습니다.");
		}
		return obj.toString();
	}

    // 출근부 파출정보에서 이름으로 인력을 검색합니다.
    @GetMapping("/Account/DispatchPersonSearch")
    public Map<String, Object> DispatchPersonSearch(@RequestParam(value = "name", defaultValue = "") String name) {
        try {
            return Map.of("code", 200, "list", operateService.DispatchPeopleList(name, true));
        } catch (IllegalArgumentException error) {
            return Map.of("code", 400, "message", error.getMessage());
        }
    }

    // 출근부 파출 등록창 이름칸이 비어 있을 때 이 업장 최근 3달 출근 인력을 조회합니다.
    @GetMapping("/Account/DispatchRecentPeople")
    public Map<String, Object> DispatchRecentPeople(@RequestParam("account_id") String accountId,
            @RequestParam("year") int year, @RequestParam("month") int month) {
        try {
            return Map.of("code", 200, "list", operateService.DispatchRecentPeople(accountId, year, month));
        } catch (RuntimeException error) {
            return Map.of("code", 400, "message", "최근 인력을 불러오지 못했습니다.");
        }
    }

    // 출근부 파출 등록창에서 고른 기존 인력의 연락처·주민번호·계좌번호를 조회합니다.
    @GetMapping("/Account/DispatchPersonStoredIdentity")
    public Map<String, Object> DispatchPersonStoredIdentity(@RequestParam("member_id") String memberId) {
        Map<String, Object> row = operateService.DispatchPersonStoredIdentity(memberId);
        return Map.of("code", 200, "data", row == null ? Map.of() : row);
    }

    // 출근부 파출정보에 기존 또는 신규 인력을 등록합니다.
    @PostMapping("/Account/DispatchPersonRegistration")
    public Map<String, Object> DispatchPersonRegistration(@RequestBody Map<String, Object> row) {
        try {
            return operateService.DispatchPersonRegistration(row);
        } catch (IllegalArgumentException error) {
            return Map.of("code", 400, "message", error.getMessage());
        }
    }
}
