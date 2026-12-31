package com.example.demo.service;

import java.util.Objects;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.stream.Collectors;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import com.example.demo.mapper.HeadOfficeMapper;
import com.example.demo.mapper.OperateMapper;

@Service
public class OperateService {

	OperateMapper operateMapper;
	private final AccountService dispatchAccountService;
	HeadOfficeMapper headOfficeMapper;
	S3FileStorageService fileStorageService;
	private final RestTemplate restTemplate = new RestTemplate();

	@Value("${public-data.holiday.service-key:}")
	private String holidayServiceKey;

	public OperateService(OperateMapper operateMapper, HeadOfficeMapper headOfficeMapper,
			S3FileStorageService fileStorageService, AccountService dispatchAccountService) {
		this.operateMapper = operateMapper;
		this.dispatchAccountService = dispatchAccountService;
		this.headOfficeMapper = headOfficeMapper;
		this.fileStorageService = fileStorageService;
	}

	// 저장 시 사용할 고유 key(현재 일시 기반) 생성 - 거래처/직원/긴급인력 등 여러 화면에서 공용으로 사용
	public String NowDateKey() {
		String accountKey = operateMapper.NowDateKey();
		return accountKey;
	}

	// 공휴일 목록 조회
	public List<Map<String, Object>> HolidayList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.HolidayList(paramMap);
		return resultList;
	}

	// 급식사업부 -> 운영관리 -> 집계표 조회
	public List<Map<String, Object>> TallySheetList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.TallySheetList(paramMap);
		return resultList;
	}

	// 급식사업부 -> 운영관리 -> 집계표 전체 업장 조회 (엑셀 다운로드 전용)
	public List<Map<String, Object>> TallySheetAllList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.TallySheetAllList(paramMap);
		return resultList;
	}

	// 급식사업부 -> 예산 -> 거래처 집계표 -> 삼성웰스토리(type 1~4) 일자별 매입금액
	public List<Map<String, Object>> VendorTallyWellstoryList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.VendorTallyWellstoryList(paramMap);
		return resultList;
	}

	// 급식사업부 -> 예산 -> 거래처 집계표 -> 아워홈(type 1042) 일자별 매입금액
	public List<Map<String, Object>> VendorTallyAwhomeList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.VendorTallyAwhomeList(paramMap);
		return resultList;
	}

	// 급식사업부 -> 예산 -> 거래처 집계표 -> 경관식(itemType 3) 일자별 매입금액
	public List<Map<String, Object>> VendorTallyScenicList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.VendorTallyScenicList(paramMap);
		return resultList;
	}

	// 급식사업부 -> 예산 -> 거래처 집계표 -> 거래처별 중식 평균식수
	public List<Map<String, Object>> VendorTallyLunchAvgList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.VendorTallyLunchAvgList(paramMap);
		return resultList;
	}

	// 급식사업부 -> 운영관리 -> 집계표 메모 조회
	public Map<String, Object> TallySheetNote(Map<String, Object> paramMap) {
		Map<String, Object> resultMap = new HashMap<String, Object>();
		resultMap = operateMapper.TallySheetNote(paramMap);
		return resultMap;
	}

	// 급식사업부 -> 운영관리 -> 집계표(본월) 저장
	public int TallyNowMonthSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.TallyNowMonthSave(paramMap);
		return iResult;
	}

	// 급식사업부 -> 운영관리 -> 집계표(이월) 저장
	public int TallyBeforeMonthSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.TallyBeforeMonthSave(paramMap);
		return iResult;
	}

	// 급식사업부 -> 운영관리 -> 집계표 메모 저장
	public int TallySheetNoteSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.TallySheetNoteSave(paramMap);
		if (iResult == 0) {
			iResult = operateMapper.TallySheetNoteInitSave(paramMap);
		}
		return iResult;
	}

	// 급식사업부 -> 운영관리 -> 집계표 주차별 예산 초과 사유·개선 계획 조회
	public List<Map<String, Object>> TallySheetWeekOverList(Map<String, Object> paramMap) {
		return operateMapper.TallySheetWeekOverList(paramMap);
	}

	// 급식사업부 -> 운영관리 -> 집계표 주차별 예산 초과 사유·개선 계획 저장
	public int TallySheetWeekOverSave(Map<String, Object> paramMap) {
		return operateMapper.TallySheetWeekOverSave(paramMap);
	}

	// 급식사업부 -> 운영관리 -> 기물리스트 저장
	public int PropertiesSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.PropertiesSave(paramMap);
		return iResult;
	}

	// 급식사업부 -> 운영관리 -> 기물리스트 조회
	public List<Map<String, Object>> PropertiesList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.PropertiesList(paramMap);
		return resultList;
	}

	// 급식사업부 -> 운영관리 -> 위생관리 조회
	public List<Map<String, Object>> HygieneList(Map<String, Object> paramMap) {
		return operateMapper.HygieneList(paramMap);
	}

	// 본사 월별 점검 결과와 함께 수정한 조치 항목을 한 번에 저장합니다.
	@Transactional
	public void saveHygieneInspections(List<Map<String, Object>> rows) {
		LocalDate inspectionDate = LocalDate.now(ZoneId.of("Asia/Seoul"));
		LocalDate monthStart = inspectionDate.withDayOfMonth(1);
		if (rows.isEmpty()) throw new IllegalArgumentException("저장할 점검 내용이 없습니다.");
		for (Map<String, Object> row : rows) {
			if ("Y".equals(row.get("inspection_yn")) && !"Y".equals(row.get("del_yn"))) {
				Boolean headOfficeUser = operateMapper.lockHygieneAccount(row);
				if (headOfficeUser == null) {
					throw new IllegalArgumentException("점검할 거래처를 확인해 주세요.");
				}
				if (!headOfficeUser) {
					throw new IllegalArgumentException("본사 계정만 점검완료를 처리할 수 있습니다.");
				}
				if (!YearMonth.from(inspectionDate).toString().equals(row.get("inspection_month"))) {
					throw new IllegalArgumentException("점검완료는 현재 월에 등록할 수 있습니다.");
				}
				row.put("inspectionDate", inspectionDate);
				row.put("monthStart", monthStart);
				row.put("nextMonthStart", monthStart.plusMonths(1));
				operateMapper.HygieneInspectionSave(row);
			} else {
				if (!"Y".equals(row.get("del_yn"))) {
					boolean before = row.get("idx") == null || row.containsKey("problem_image") || row.containsKey("problem_note");
					if (before && !(StringUtils.hasText((String) row.get("problem_image"))
							&& StringUtils.hasText((String) row.get("problem_note")))) {
						throw new IllegalArgumentException("조치 전 사진과 전달 메모를 모두 입력해 주세요.");
					}
					if (StringUtils.hasText((String) row.get("clean_image"))
							!= StringUtils.hasText((String) row.get("clean_note"))
							|| row.containsKey("clean_image") != row.containsKey("clean_note")) {
						throw new IllegalArgumentException("조치 후 사진과 조치 메모를 모두 입력해 주세요.");
					}
				}
				if (operateMapper.HygieneSave(row) == 0) {
					throw new IllegalArgumentException("점검 항목을 다시 조회해 주세요.");
				}
			}
		}
	}

	// 현장관리 -> 지점업로드 월별 식단표·식판 사진 조회
	public List<Map<String, Object>> BranchUploadList(Map<String, Object> paramMap) {
		return operateMapper.BranchUploadList(paramMap);
	}

	// 현장관리 -> 지점업로드 식단표/식판 사진 경로 저장
	public int BranchUploadSave(Map<String, Object> paramMap) {
		return operateMapper.BranchUploadSave(paramMap);
	}

	// 현장관리 -> 지점업로드 식판 사진에 영양사가 남긴 코멘트 저장 (내용이 비면 코멘트 삭제)
	public int BranchUploadCommentSave(Map<String, Object> paramMap) {
		return operateMapper.BranchUploadCommentSave(paramMap);
	}

	// 근로계약서 -> 계약서 현황 목록 조회
	// 본사(더채움) 계약서는 인사팀·개발팀에게만 보이고, 그 외 사용자는 본사 건을 뺀 목록을 받음
	public List<Map<String, Object>> ContractList(Map<String, Object> paramMap) {
		List<Map<String, Object>> rows = operateMapper.ContractList(paramMap);
		if (!isContractHeadOfficeManager(paramMap)) {
			rows.removeIf(row -> HEAD_OFFICE_ACCOUNT_ID.equals(String.valueOf(row.get("account_id"))));
		}
		return rows;
	}

	// 근로계약서 -> 계약서 1건 상세 조회
	public Map<String, Object> ContractDetail(Map<String, Object> paramMap) {
		return operateMapper.ContractDetail(paramMap);
	}

	// 근로계약서 -> 계약서 신규 등록 또는 수정 (서명완료 건은 수정되지 않아 0 반환)
	public int ContractSave(Map<String, Object> paramMap) {
		Object contractId = paramMap.get("contract_id");
		if (contractId == null || String.valueOf(contractId).trim().isEmpty()) {
			return operateMapper.ContractInsert(paramMap);
		}
		return operateMapper.ContractUpdate(paramMap);
	}

	// 근로계약서 -> 요양원 일괄 작성: 대상자 수만큼 계약서를 한 트랜잭션으로 신규 등록 (한 건이라도 실패하면 전체 취소)
	@Transactional(rollbackFor = Exception.class)
	public int ContractBulkSave(List<Map<String, Object>> rows) {
		int count = 0;
		for (Map<String, Object> row : rows) {
			if (operateMapper.ContractInsert(row) != 1) {
				throw new IllegalStateException("계약서 등록 실패: " + row.get("name"));
			}
			count++;
		}
		return count;
	}

	// 근로계약서 -> 선택한 요양원의 채용 진행중 인원 목록 (작성 탭 대상 선택용)
	public List<Map<String, Object>> ContractRecMemberList(Map<String, Object> paramMap) {
		return operateMapper.ContractRecMemberList(paramMap);
	}

	// 본사(더채움) 거래처 ID
	private static final String HEAD_OFFICE_ACCOUNT_ID = "20261208103259";

	// 근로계약서 -> 요청한 사용자(user_id)가 본사 계약서를 다룰 수 있는 인사팀·개발팀인지 확인
	public boolean isContractHeadOfficeManager(Map<String, Object> paramMap) {
		Map<String, Object> param = new HashMap<>();
		param.put("user_id", String.valueOf(paramMap.getOrDefault("user_id", "")).trim());
		return operateMapper.ContractHeadOfficeManagerCount(param) > 0;
	}

	// 근로계약서 -> 인사팀·개발팀이 아닌 사용자가 본사 계약서를 조회·저장·회수하려는 요청이면 true
	// 요청한 거래처(account_id)와 기존 계약서(contract_id)의 거래처를 모두 확인
	public boolean isContractHeadOfficeDenied(Map<String, Object> paramMap) {
		String accountId = String.valueOf(paramMap.getOrDefault("account_id", "")).trim();
		String contractId = String.valueOf(paramMap.getOrDefault("contract_id", "")).trim();
		boolean headOffice = HEAD_OFFICE_ACCOUNT_ID.equals(accountId);
		if (!headOffice && !contractId.isEmpty() && !"null".equals(contractId)) {
			headOffice = operateMapper.ContractHeadOfficeCount(Map.of("contract_id", contractId)) > 0;
		}
		return headOffice && !isContractHeadOfficeManager(paramMap);
	}

	// 근로계약서 -> 본사 직원 목록 (대표 제외, 작성 탭 대상 선택용)
	public List<Map<String, Object>> ContractHeadOfficeMemberList(Map<String, Object> paramMap) {
		return operateMapper.ContractHeadOfficeMemberList(paramMap);
	}

	// 근로계약서 -> 선택한 요양원의 파출 직원 목록 (기준월별, 작성 탭 대상 선택용)
	public List<Map<String, Object>> ContractDispatchMemberList(Map<String, Object> paramMap) {
		return operateMapper.ContractDispatchMemberList(paramMap);
	}

	// 근로계약서 -> 계약서 삭제 처리 (서명완료 건은 삭제되지 않아 0 반환)
	public int ContractDelete(Map<String, Object> paramMap) {
		return operateMapper.ContractDelete(paramMap);
	}

	// 채용관리 -> 채용취소된 사람의 서명 전 근로계약서를 모두 회수 (서명완료 건은 남김)
	public int ContractRecCancelDelete(Map<String, Object> paramMap) {
		return operateMapper.ContractRecCancelDelete(paramMap);
	}

	// 근로계약서 -> 계약서를 저장하려는 직원이 채용취소된 사람이면 true
	public boolean isContractRecCanceled(String memberId) {
		return operateMapper.ContractRecCancelCount(Map.of("member_id", memberId)) > 0;
	}

	// 앱 전자계약 -> 본인 계약서 목록 조회
	public List<Map<String, Object>> AppContractList(Map<String, Object> paramMap) {
		return operateMapper.AppContractList(paramMap);
	}

	// 앱 홈 -> 서명 전 본인 계약서 수 (홈 전자계약 메뉴 배지용)
	public int AppContractUnsignedCount(Map<String, Object> paramMap) {
		return operateMapper.AppContractUnsignedCount(paramMap);
	}

	// 앱 전자계약 -> 본인 계약서를 양식 HTML로 만들어 반환 (본인 건이 아니면 null, 처음 열면 확인 상태로 변경)
	// 반환: html = 화면에 보여줄 양식, content_version = 서명 전 계약서의 내용 지문 (서명할 때 다시 보내 내용이 바뀌지 않았는지 확인)
	public Map<String, Object> AppContractHtml(Map<String, Object> paramMap) {
		Map<String, Object> row = operateMapper.AppContractDetail(paramMap);
		if (row == null) {
			return null;
		}
		operateMapper.ContractViewUpdate(row);
		Map<String, Object> result = new HashMap<>();

		// 서명 완료 건은 저장된 서명본 PDF를 그대로 이미지로 보여준다 (서명이 찍힌 상태로 조회)
		byte[] stored = readStoredPdf(row.get("pdf_file_path"));
		if (stored != null) {
			result.put("html", ContractHtmlBuilder.pdfToHtml(stored));
			return result;
		}
		String clauses = contractClauses(row);
		// 서명 완료 건인데 PDF를 못 읽은 경우는 DB의 작성일자(서명한 날짜) 그대로 표시
		if ("서명완료".equals(row.get("status"))) {
			result.put("html", ContractHtmlBuilder.build(row, clauses));
			return result;
		}
		result.put("content_version", contentVersion(row, clauses));

		// ERP에서 작성일자를 정해 둔 계약서는 그 날짜 그대로 표시
		if (row.get("contract_dt") != null && !String.valueOf(row.get("contract_dt")).isBlank()) {
			result.put("html", ContractHtmlBuilder.build(row, clauses));
			return result;
		}
		// 작성일자가 비어 있는 서명 전 계약서는 지금 보는 날짜(KST)로 표시 (실제 값은 서명할 때 서명한 날짜로 확정)
		long nowMs = System.currentTimeMillis();
		row.put("contract_dt", java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).toString());
		// 보는 중에 자정이 지나면 작성일자를 다음 날로 바꾸는 스크립트 (기기 시계 대신 서버 시각 + 경과 시간 기준)
		String dateScript = "<script>(function(){var base=" + nowMs + ",t0=Date.now();"
				+ "function set(i,v){var e=document.getElementById(i);if(e)e.textContent=v;}"
				+ "function tick(){var d=new Date(base+(Date.now()-t0)+9*3600000);"
				+ "set('cd_y',d.getUTCFullYear());set('cd_m',d.getUTCMonth()+1);set('cd_d',d.getUTCDate());}"
				+ "tick();setInterval(tick,30000);})();</script>";
		result.put("html", ContractHtmlBuilder.build(row, clauses).replace("</body>", dateScript + "</body>"));
		return result;
	}

	// 근로자가 보는 계약 내용의 지문 (서명 정보를 뺀 양식 HTML의 SHA-256, ERP에서 정한 작성일자는 포함)
	// ERP에서 계약 내용·작성일자를 고치거나 조항 양식을 바꾸면 값이 달라져, 열람한 내용과 서명 시점 내용이 같은지 비교하는 데 쓴다
	private String contentVersion(Map<String, Object> row, String clauses) {
		Map<String, Object> copy = new HashMap<>(row);
		copy.remove("sign_dt");
		copy.remove("sign_image");
		try {
			return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
					.digest(ContractHtmlBuilder.build(copy, clauses).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
		} catch (java.security.NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	// 저장소에 있는 서명본 PDF 내용 읽기 (경로가 없거나 파일이 없으면 null)
	private byte[] readStoredPdf(Object pdfPath) {
		if (pdfPath == null) {
			return null;
		}
		var stored = fileStorageService.streamObject(String.valueOf(pdfPath), false).getBody();
		if (stored == null) {
			return null;
		}
		try (java.io.InputStream in = stored.getInputStream()) {
			return in.readAllBytes();
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException("서명본 PDF를 읽지 못했습니다: " + pdfPath, e);
		}
	}

	// 파출은 법인 회사 정보를 사용하며 조항은 전용 양식에서 가져온다.
	// 학교 전용 줄은 학교 거래처(school_yn = Y)의 계약서에만 넣는다.
	private String contractClauses(Map<String, Object> row) {
		int type = ContractHtmlBuilder.isDispatch(row) ? 3
				: ("2".equals(String.valueOf(row.get("cor_type")).trim()) ? 2 : 1);
		return ContractHtmlBuilder.applySchoolLines(templateClauses(type, operateMapper.ContractTemplate(type)),
				"Y".equals(row.get("school_yn")));
	}

	// 근로계약서 -> ERP 계약서 보기 PDF (서명 완료 건은 저장된 서명본, 서명 전 건은 현재 조항 양식으로 바로 생성)
	public byte[] ContractViewPdf(Map<String, Object> paramMap) {
		Map<String, Object> row = operateMapper.ContractDetail(paramMap);
		if (row == null) {
			return null;
		}
		Map<String, Object> signed = operateMapper.ContractPdfPath(paramMap);
		byte[] stored = signed == null ? null : readStoredPdf(signed.get("pdf_file_path"));
		if (stored != null) {
			return stored;
		}
		return ContractHtmlBuilder.toPdf(ContractHtmlBuilder.build(row, contractClauses(row)));
	}

	// 앱 -> 로그인한 기기의 푸시 토큰 저장 (같은 기기면 로그인한 사람으로 덮어씀)
	public int AppPushTokenSave(Map<String, Object> paramMap) {
		return operateMapper.AppPushTokenSave(paramMap);
	}

	// 앱 -> 로그아웃한 기기의 푸시 토큰 삭제
	public int AppPushTokenDelete(Map<String, Object> paramMap) {
		return operateMapper.AppPushTokenDelete(paramMap);
	}

	// 근로계약서 -> 새로 작성한 계약서의 근로자에게 "근로계약서 도착" 앱 푸시 발송 (반환: 발송 요청이 접수된 기기 수)
	// Expo 푸시 서비스(FCM/APNs 중계)로 100건씩 보내고, 앱 삭제 등으로 받을 수 없는 토큰은 지운다.
	// 발송 실패는 계약서 저장 결과에 영향을 주지 않도록 로그만 남긴다.
	public int ContractPushNotify(List<Object> contractIds) {
		if (contractIds == null || contractIds.isEmpty()) {
			return 0;
		}
		Map<String, Object> param = new HashMap<>();
		param.put("contract_ids", contractIds);
		// 알림 대상 조회가 실패해도 이미 저장된 계약서 결과는 성공으로 돌려준다
		List<Map<String, Object>> targets;
		try {
			targets = operateMapper.ContractPushTargets(param);
		} catch (Exception e) {
			System.err.println("근로계약서 푸시 대상 조회 실패: " + e.getMessage());
			return 0;
		}

		int accepted = 0;
		for (int from = 0; from < targets.size(); from += 100) {
			List<Map<String, Object>> chunk = targets.subList(from, Math.min(from + 100, targets.size()));
			List<Map<String, Object>> messages = new ArrayList<>();
			for (Map<String, Object> target : chunk) {
				Map<String, Object> message = new HashMap<>();
				message.put("to", target.get("push_token"));
				message.put("title", "근로계약서가 도착했습니다");
				message.put("body", target.get("name") + "님, 눌러서 계약서를 확인하고 서명해 주세요.");
				message.put("sound", "default");
				// 안드로이드: 앱에서 만든 중요도 높음 채널로 보내 화면 위 팝업으로 표시, 절전 중에도 바로 전달
				message.put("channelId", "default");
				message.put("priority", "high");
				// 앱 아이콘 숫자 배지 = 서명 전 계약서 수 (서명을 마치면 앱에서 0으로 지움)
				message.put("badge", ((Number) target.get("unsigned_count")).intValue());
				message.put("data", Map.of("url", "/contract"));
				messages.add(message);
			}
			try {
				Map<?, ?> response = pushRestTemplate.postForObject(EXPO_PUSH_URL, messages, Map.class);
				Object tickets = response == null ? null : response.get("data");
				if (!(tickets instanceof List<?> list)) {
					continue;
				}
				for (int i = 0; i < list.size() && i < chunk.size(); i++) {
					if (!(list.get(i) instanceof Map<?, ?> ticket)) continue;
					if ("ok".equals(ticket.get("status"))) {
						accepted++;
					} else if (ticket.get("details") instanceof Map<?, ?> details
							&& "DeviceNotRegistered".equals(details.get("error"))) {
						// 앱 삭제·알림 해제 등으로 더 이상 받을 수 없는 기기 토큰 정리
						operateMapper.AppPushTokenDelete(Map.of("push_token", chunk.get(i).get("push_token")));
					}
				}
			} catch (Exception e) {
				System.err.println("근로계약서 푸시 발송 실패: " + e.getMessage());
			}
		}
		return accepted;
	}

	// Expo 푸시 발송 주소 (FCM·APNs로 중계)
	private static final String EXPO_PUSH_URL = "https://exp.host/--/api/v2/push/send";

	// Expo 푸시 발송 전용 HTTP 클라이언트 (응답이 늦어도 ERP 저장 요청이 오래 멈추지 않도록 연결 3초·응답 5초 제한)
	private final RestTemplate pushRestTemplate = createPushRestTemplate();

	private static RestTemplate createPushRestTemplate() {
		org.springframework.http.client.SimpleClientHttpRequestFactory factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(3000);
		factory.setReadTimeout(5000);
		return new RestTemplate(factory);
	}

	// 조항 양식 구분 (1: 법인, 2: 개인, 3: 법인 파출)
	public static int templateType(Object value) {
		return switch (String.valueOf(value).trim()) {
			case "2" -> 2;
			case "3" -> 3;
			default -> 1;
		};
	}

	private boolean usesDefaultDispatchClauses(int type, Map<String, Object> template) {
		return type == 3 && (template == null || "[]".equals(template.get("clauses")));
	}

	private String templateClauses(int type, Map<String, Object> template) {
		if (usesDefaultDispatchClauses(type, template)) return ContractHtmlBuilder.defaultDispatchClauses();
		String clauses = template == null ? "[]" : String.valueOf(template.get("clauses"));
		return type == 3 ? ContractHtmlBuilder.restoreDispatchClauseLayout(clauses) : clauses;
	}

	// 근로계약서 -> 구분별 조항 양식 조회 (조항 JSON, 최종 수정 정보, 그 구분의 서명 전 계약서 수)
	public Map<String, Object> ContractTemplate(int corType) {
		Map<String, Object> result = new HashMap<>();
		Map<String, Object> template = operateMapper.ContractTemplate(corType);
		boolean showModified = template != null && !usesDefaultDispatchClauses(corType, template);
		result.put("clauses", templateClauses(corType, template));
		result.put("mod_dt", showModified ? template.get("mod_dt") : null);
		result.put("mod_user_id", showModified ? template.get("mod_user_id") : null);
		result.put("unsigned_count", operateMapper.ContractUnsignedCount(corType));
		return result;
	}

	// 근로계약서 -> 구분별 조항 양식 저장 (그 구분의 서명 전 계약서에 바로 반영)
	public int ContractTemplateSave(Map<String, Object> paramMap) {
		return operateMapper.ContractTemplateSave(paramMap);
	}

	// 앱 전자계약 -> 근로자 서명 처리 (본인 확인 → 서명 이미지를 넣은 PDF 생성·저장 → 서명완료 기록)
	// 반환: code 200 성공 / 404 본인 계약서 아님 / 409 이미 서명됨 / 412 열람 후 계약 내용이 바뀜
	public Map<String, Object> AppContractSign(Map<String, Object> paramMap) throws java.io.IOException {
		Map<String, Object> result = new HashMap<>();
		Map<String, Object> row = operateMapper.AppContractDetail(paramMap);
		if (row == null) {
			result.put("code", 404);
			result.put("message", "계약서를 찾을 수 없습니다.");
			return result;
		}
		if ("서명완료".equals(row.get("status"))) {
			result.put("code", 409);
			result.put("message", "이미 서명이 완료된 계약서입니다.");
			return result;
		}
		// 근로자가 열람한 내용과 지금 내용이 다르면 (열어 둔 사이 ERP 수정·조항 양식 변경) 서명하지 않음
		String clauses = contractClauses(row);
		if (!contentVersion(row, clauses).equals(String.valueOf(paramMap.get("content_version")))) {
			result.put("code", 412);
			result.put("message", CONTENT_CHANGED_MESSAGE);
			return result;
		}

		// 서명일시(KST)는 PDF에 찍히는 값과 DB 기록값을 같게 맞춘다
		String signDt = java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Seoul"))
				.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
		row.put("sign_dt", signDt);
		// 작성일자: ERP에서 정한 날짜, 비어 있으면 서명한 날짜 (DB contract_dt도 같은 기준으로 갱신)
		if (row.get("contract_dt") == null || String.valueOf(row.get("contract_dt")).isBlank()) {
			row.put("contract_dt", signDt.substring(0, 10));
		}
		row.put("sign_image", paramMap.get("sign_image"));

		// 서명본 PDF 생성 → 저장소(contract/거래처) 저장 → 위변조 확인용 SHA-256 해시
		byte[] pdf = ContractHtmlBuilder.toPdf(ContractHtmlBuilder.build(row, clauses));
		String contractId = String.valueOf(row.get("contract_id"));
		String pdfPath = fileStorageService.uploadBytes(pdf, "labor_contract_" + contractId + ".pdf",
				"application/pdf", "contract", String.valueOf(row.get("account_id")));
		String pdfHash;
		try {
			pdfHash = java.util.HexFormat.of()
					.formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(pdf));
		} catch (java.security.NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}

		Map<String, Object> signParam = new HashMap<>();
		signParam.put("contract_id", contractId);
		signParam.put("sign_dt", signDt);
		signParam.put("sign_device", paramMap.get("sign_device"));
		signParam.put("sign_ip", paramMap.get("sign_ip"));
		signParam.put("pdf_file_path", pdfPath);
		signParam.put("pdf_hash", pdfHash);
		signParam.put("mod_dt", row.get("mod_dt"));

		// 동시에 두 번 눌러 이미 서명됐거나, PDF를 만드는 사이 ERP에서 회수(삭제)·수정된 경우 방금 만든 PDF는 지운다
		if (operateMapper.ContractSignUpdate(signParam) == 0) {
			fileStorageService.delete(pdfPath);
			// 다시 조회해 없으면 회수(404), 서명완료면 중복 서명(409), 그 외는 그 사이 내용 수정(412)
			Map<String, Object> latest = operateMapper.AppContractDetail(paramMap);
			if (latest == null) {
				result.put("code", 404);
				result.put("message", "회사에서 회수한 계약서입니다.");
			} else if ("서명완료".equals(latest.get("status"))) {
				result.put("code", 409);
				result.put("message", "이미 서명이 완료된 계약서입니다.");
			} else {
				result.put("code", 412);
				result.put("message", CONTENT_CHANGED_MESSAGE);
			}
			return result;
		}

		// 직원 정보(현장 직원관리·채용관리)의 근로계약서 첨부를 방금 만든 서명본 PDF로 덮어씀
		// 첨부 반영이 실패해도 서명 완료 결과는 유지 (서명본은 계약서 테이블에 이미 저장됨)
		try {
			Map<String, Object> fileParam = new HashMap<>();
			fileParam.put("pdf_file_path", pdfPath);
			fileParam.put("member_id", row.get("member_id"));
			fileParam.put("account_id", row.get("account_id"));
			operateMapper.ContractMemberFileUpdate(fileParam);
			operateMapper.ContractRecMemberFileUpdate(fileParam);
		} catch (Exception e) {
			System.err.println("근로계약서 첨부 반영 실패 contract_id=" + contractId + ": " + e.getMessage());
		}

		result.put("code", 200);
		result.put("message", "서명이 완료되었습니다.");
		return result;
	}

	// 웹 서명 링크 열쇠에 쓰는 글자 (헷갈리는 0·O·1·l·I 제외)
	private static final String WEB_TOKEN_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
	private static final java.security.SecureRandom WEB_TOKEN_RANDOM = new java.security.SecureRandom();

	// 근로계약서 -> 문자로 보낼 웹 서명 링크 열쇠 발급 (만료 전이고 잠기지 않은 링크가 있으면 그대로 다시 씀)
	// 반환: code 200 + token·expire_dt / 404 계약서 없음 / 409 이미 서명됨
	public Map<String, Object> ContractWebLink(Map<String, Object> paramMap) {
		Map<String, Object> result = new HashMap<>();
		Map<String, Object> info = operateMapper.ContractWebLinkInfo(paramMap);
		if (info == null) {
			result.put("code", 404);
			result.put("message", "계약서를 찾을 수 없습니다.");
			return result;
		}
		if ("서명완료".equals(info.get("status"))) {
			result.put("code", 409);
			result.put("message", "이미 서명이 완료된 계약서입니다.");
			return result;
		}
		// 이미 보낸 링크가 아직 쓸 수 있으면 같은 링크를 다시 복사하게 해서, 먼저 보낸 문자도 계속 쓸 수 있게 한다
		if (!"Y".equals(info.get("link_valid_yn"))) {
			StringBuilder token = new StringBuilder();
			for (int i = 0; i < 12; i++) {
				token.append(WEB_TOKEN_CHARS.charAt(WEB_TOKEN_RANDOM.nextInt(WEB_TOKEN_CHARS.length())));
			}
			Map<String, Object> updateParam = new HashMap<>();
			updateParam.put("contract_id", paramMap.get("contract_id"));
			updateParam.put("web_token", token.toString());
			operateMapper.ContractWebLinkUpdate(updateParam);
			info = operateMapper.ContractWebLinkInfo(paramMap);
		}
		result.put("code", 200);
		result.put("token", info.get("web_token"));
		result.put("expire_dt", info.get("expire_dt"));
		return result;
	}

	// 웹 서명 링크 -> 링크 열쇠와 주민번호 앞 6자리로 본인 확인 (통과하면 paramMap에 contract_id·web_token을 채움)
	// 반환: code 200 통과 / 401 주민번호 불일치(실패 횟수 증가) / 410 만료·잠김·없는 링크
	public Map<String, Object> WebContractIdentify(String token, Map<String, Object> paramMap) {
		Map<String, Object> result = new HashMap<>();
		Map<String, Object> tokenParam = new HashMap<>();
		tokenParam.put("web_token", token);
		Map<String, Object> tokenRow = token != null && token.matches("[A-Za-z0-9]{12}")
				? operateMapper.WebContractToken(tokenParam) : null;
		int failCnt = tokenRow == null ? 0 : ((Number) tokenRow.get("web_fail_cnt")).intValue();
		if (tokenRow == null || failCnt >= 5) {
			result.put("code", 410);
			result.put("message", "만료되었거나 사용할 수 없는 링크입니다.\n회사 담당자에게 새 링크를 요청해 주세요.");
			return result;
		}

		// 앱 본인 확인 키(user_id 등)는 빼고 링크 열쇠 기준으로만 조회
		paramMap.remove("user_id");
		paramMap.put("web_token", token);
		paramMap.put("contract_id", tokenRow.get("contract_id"));
		if (operateMapper.AppContractDetail(paramMap) == null) {
			operateMapper.WebContractFailUpdate(tokenRow);
			int remain = 4 - failCnt;
			result.put("code", remain > 0 ? 401 : 410);
			result.put("message", remain > 0
					? "주민번호 앞 6자리가 맞지 않습니다. (남은 횟수 " + remain + "회)"
					: "주민번호 확인을 5번 틀려 링크가 잠겼습니다.\n회사 담당자에게 새 링크를 요청해 주세요.");
			return result;
		}
		result.put("code", 200);
		return result;
	}

	// 웹 서명 링크 -> 서명 화면 HTML (templates/contract/web_sign.html, 주민번호 확인·열람·동의·서명을 한 장에서 처리)
	public String WebContractPage() throws java.io.IOException {
		try (java.io.InputStream in = new org.springframework.core.io.ClassPathResource("templates/contract/web_sign.html").getInputStream()) {
			return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
		}
	}

	public record WebContractDownload(byte[] pdf, String filename) {
	}

	// 본인 확인을 마친 웹 링크로 계약서 PDF를 내려받는다.
	public WebContractDownload WebContractPdf(Map<String, Object> paramMap) {
		Map<String, Object> row = operateMapper.AppContractDetail(paramMap);
		if (row == null) return null;
		byte[] pdf;
		if ("서명완료".equals(row.get("status"))) {
			pdf = readStoredPdf(row.get("pdf_file_path"));
			if (pdf == null) return null;
		} else {
			if (row.get("contract_dt") == null || String.valueOf(row.get("contract_dt")).isBlank()) {
				row.put("contract_dt", java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).toString());
			}
			pdf = ContractHtmlBuilder.toPdf(ContractHtmlBuilder.build(row, contractClauses(row)));
		}
		String title = ContractHtmlBuilder.isDispatch(row) ? "파출 근로계약서" : "근로계약서";
		String birth6 = String.valueOf(paramMap.get("birth6"));
		String filename = java.util.stream.Stream.of(row.get("account_name"), row.get("name"), birth6, title)
				.filter(java.util.Objects::nonNull)
				.map(part -> String.valueOf(part).replaceAll("[\\p{Cntrl}\\\\/:*?\"<>|]", "").trim())
				.filter(part -> !part.isEmpty())
				.collect(java.util.stream.Collectors.joining("_")) + ".pdf";
		return new WebContractDownload(pdf, filename);
	}

	// 열람 후 계약 내용이 바뀌어 서명을 막을 때 앱에 보여줄 안내 문구
	private static final String CONTENT_CHANGED_MESSAGE = "회사에서 계약서 내용을 수정했습니다. 바뀐 내용을 다시 확인한 뒤 서명해 주세요.";

	// 앱 전자계약 -> 본인 서명본 PDF 저장 경로 (본인 건이 아니거나 서명 전이면 null)
	public String AppContractPdfPath(Map<String, Object> paramMap) {
		Map<String, Object> row = operateMapper.AppContractDetail(paramMap);
		if (row == null || row.get("pdf_file_path") == null) {
			return null;
		}
		return String.valueOf(row.get("pdf_file_path"));
	}

	// 근로계약서 -> 서명본 PDF 저장 경로 (ERP 다운로드용, 서명 전이면 null)
	public String ContractPdfPath(Map<String, Object> paramMap) {
		Map<String, Object> row = operateMapper.ContractPdfPath(paramMap);
		if (row == null || row.get("pdf_file_path") == null) {
			return null;
		}
		return String.valueOf(row.get("pdf_file_path"));
	}

	// 앱 위생점검 -> 거래처별 카테고리 설정 조회
	public List<Map<String, Object>> HygieneCategoryList(Map<String, Object> paramMap) {
		return operateMapper.HygieneCategoryList(paramMap);
	}

	// 앱 위생점검 -> 거래처 카테고리 목록 전체 저장 (목록 순서대로 sort_no 부여, 목록에 없는 카테고리는 삭제 처리)
	@Transactional(rollbackFor = Exception.class)
	@SuppressWarnings("unchecked")
	public int HygieneCategorySave(Map<String, Object> paramMap) {
		Object accountId = paramMap.get("account_id");
		List<Map<String, Object>> categories = (List<Map<String, Object>>) paramMap.get("categories");
		List<Object> categoryKeys = new ArrayList<>();
		int iResult = 0;

		for (int i = 0; i < categories.size(); i++) {
			Map<String, Object> category = new HashMap<>(categories.get(i));
			category.put("account_id", accountId);
			category.put("sort_no", i + 1);
			categoryKeys.add(category.get("category_key"));
			iResult += operateMapper.HygieneCategorySave(category);
		}

		// 저장 목록에 없는 기존 카테고리 삭제 처리
		Map<String, Object> deleteParam = new HashMap<>();
		deleteParam.put("account_id", accountId);
		deleteParam.put("category_keys", categoryKeys);
		operateMapper.HygieneCategoryDeleteExcept(deleteParam);

		return iResult;
	}

	// 앱 위생점검 -> 거래처 점검 기록 누적 조회 (조치 전·후 한 쌍 = 위생관리 한 행)
	public List<Map<String, Object>> HygieneCheckList(Map<String, Object> paramMap) {
		return operateMapper.HygieneCheckList(paramMap);
	}

	// 급식사업부 -> 운영관리 -> 인수인계서 조회
	public Map<String, Object> HandOverSearch(Map<String, Object> paramMap) {
		Map<String, Object> resultMap = new HashMap<String, Object>();
		resultMap = operateMapper.HandOverSearch(paramMap);
		return resultMap;
	}

	// 급식사업부 -> 운영관리 -> 인수인계서 저장
	public int HandOverSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.HandOverSave(paramMap);
		return iResult;
	}

	// 급식사업부 -> 운영관리 -> 집계표 Modal 거래처 매핑 조회 V2
	public List<Map<String, Object>> AccountMappingList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.AccountMappingList(paramMap);
		return resultList;
	}

	// 급식사업부 -> 운영관리 -> 집계표 Modal 거래처 매핑 조회 V2
	public List<Map<String, Object>> AccountMappingV2List(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.AccountMappingV2List(paramMap);
		return resultList;
	}

	// 급식사업부 -> 운영관리 -> 집계표 Modal 거래처 매핑 저장
	public int AccountMappingSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.AccountMappingSave(paramMap);
		return iResult;
	}

	// 급식사업부 -> 운영관리 -> 집계표 Modal 거래처 저장
	public int AccountRetailBusinessSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.AccountRetailBusinessSave(paramMap);
		return iResult;
	}

	// 급식사업부 -> 운영관리 -> 고객사관리 -> 거래처관리 조회
	public List<Map<String, Object>> AccountRetailBusinessList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.AccountRetailBusinessList(paramMap);
		return resultList;
	}

	// 급식사업부 -> 운영관리 -> 집계표 저장 후 손익표 합계·예산·소모품 예산 누계를 한 번에 갱신 (집계표 저장 트랜잭션 내부에서 호출)
	@Transactional(rollbackFor = Exception.class) // ✅ 전체 작업 트랜잭션
	public int processProfitLoss(Map<String, Object> param) {

		param.put("month", param.get("count_month"));
		param.put("year", param.get("count_year"));

		int result = 0;

		// ③ 손익표 합계 + 비율 저장 프로시저 호출
		param.put("result", 0); // OUT 값 초기화
		headOfficeMapper.ProfitLossTotalSave(param);

		// OUT 값 확인
		result = (int) param.get("result");
		if (result != 1) {
			throw new RuntimeException("❌ ProfitLossTotalSave 프로시저 실패");
		}

		// 예산 저장 프로시저 호출
		param.put("result", 0); // OUT 값 초기화
		operateMapper.BudgetTotalSave(param);

		// OUT 값 확인
		result = (int) param.get("result");
		if (result != 1) {
			throw new RuntimeException("❌ BudgetTotalSave 프로시저 실패");
		}

		// 손익 집계가 확정된 월부터 소모품 예산과 누계를 함께 갱신
		param.put("result", 0);
		operateMapper.SuppliesBudgetSave(param);
		result = (int) param.get("result");
		if (result != 1) {
			throw new RuntimeException("❌ SuppliesBudgetSave 프로시저 실패");
		}

		return 1; // ✅ 전체 성공
	}

	// 손익 합계와 해당 월 이후의 소모품 예산 누계를 함께 갱신
	public void callProfitLossTotalSave(Map<String, Object> param) {
		param.put("result", 0);
		headOfficeMapper.ProfitLossTotalSave(param);
		int result = (int) param.get("result");
		if (result != 1) {
			throw new RuntimeException("❌ ProfitLossTotalSave 프로시저 실패");
		}

		param.put("result", 0);
		operateMapper.SuppliesBudgetSave(param);
		result = (int) param.get("result");
		if (result != 1) {
			throw new RuntimeException("❌ SuppliesBudgetSave 프로시저 실패");
		}
	}

	// 급식사업부 -> 운영관리 -> 고객사관리 -> 면허증 및 자격증관리 조회
	public List<Map<String, Object>> AccountMembersFilesList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.AccountMembersFilesList(paramMap);
		return resultList;
	}

	// 급식사업부 -> 운영관리 -> 고객사관리 -> 면허증 및 자격증관리 타입별 조회
	public List<Map<String, Object>> AccountTypeForFileList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.AccountTypeForFileList(paramMap);
		return resultList;
	}

	// 급식사업부 -> 운영관리 -> 고객사관리 -> 면허증 및 자격증관리 저장
	public int AccountMembersFilesSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.AccountMembersFilesSave(paramMap);
		return iResult;
	}

	// 급식사업부 -> 운영관리 -> 고객사관리 -> 대체업체 조회
	public List<Map<String, Object>> AccountSubRestaurantList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.AccountSubRestaurantList(paramMap);
		return resultList;
	}

	// 급식사업부 -> 운영관리 -> 고객사관리 -> 대체업체 저장
	public int AccountSubRestaurantSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.AccountSubRestaurantSave(paramMap);
		return iResult;
	}

	// 운영/인사 근무형태 조회
	public List<Map<String, Object>> AccountMemberWorkSystemList() {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.AccountMemberWorkSystemList();
		return resultList;
	}

	// 운영/인사 근무형태 저장
	public int AccountMemberWorkSystemSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.AccountMemberWorkSystemSave(paramMap);
		return iResult;
	}

	// 운영/인사 근무형태 삭제(del_yn=Y)
	public int AccountMemberWorkSystemDelete(Map<String, Object> paramMap) {
		return operateMapper.AccountMemberWorkSystemDelete(paramMap);
	}

	// 급식사업부 -> 운영관리 -> 거래처관리 -> 인사기록카드 조회
	public List<Map<String, Object>> AccountMemberSheetList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.AccountMemberSheetList(paramMap);
		return resultList;
	}

	// 급식사업부 -> 운영->현장관리, 인사->현장관리 -> 조회
	public List<Map<String, Object>> AccountMemberAllList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.AccountMemberAllList(paramMap);
		return resultList;
	}

	// 급식사업부 -> 운영->현장관리, 인사->현장관리 -> 전체 엑셀 조회
	public List<Map<String, Object>> AccountMemberAllListExcel(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.AccountMemberAllListExcel(paramMap);
		return resultList;
	}

	// 급식사업부 -> 운영->현장관리, 인사->현장관리 -> 직원관리 저장
	public int AccountMembersSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.AccountMembersSave(paramMap);
		return iResult;
	}

	// 급식사업부 -> 운영->현장관리 채용확정 시, 출근부 적용
	public int AccountRecordSetRecRecordDataSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.AccountRecordSetRecRecordDataSave(paramMap);
		return iResult;
	}

	// 급식사업부 -> 운영->현장관리 채용확정 또는 채용취소 시, 채용현황 출근부 삭제 적용
	public int AccountRecRecordDataDelete(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.AccountRecRecordDataDelete(paramMap);
		return iResult;
	}

	// 급식사업부 -> 운영 -> 채용관리 -> 현장 채용현황 조회
	public List<Map<String, Object>> AccountRecMemberList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.AccountRecMemberList(paramMap);
		return resultList;
	}

	// 업무일 당일부터 이어지는 휴일까지의 실입사일을 알림 범위로 정합니다.
	public Map<String, Object> recruitmentJoinWindow(LocalDate today) {
		Map<YearMonth, Set<String>> holidaysByMonth = new HashMap<>();
		if (isRecruitmentHoliday(today, holidaysByMonth)) {
			return Map.of();
		}
		LocalDate end = today;
		while (isRecruitmentHoliday(end.plusDays(1), holidaysByMonth)) {
			end = end.plusDays(1);
		}
		return Map.of("join_start", today.toString(), "join_end", end.toString());
	}

	private boolean isRecruitmentHoliday(LocalDate date, Map<YearMonth, Set<String>> holidaysByMonth) {
		if (date.getDayOfWeek().getValue() > 5) {
			return true;
		}
		return holidaysByMonth.computeIfAbsent(YearMonth.from(date), month ->
				HolidayList(Map.of("year", month.getYear(), "month", month.getMonthValue())).stream()
						.map(row -> String.valueOf(row.get("holiday_date")))
						.collect(Collectors.toSet()))
				.contains(date.toString());
	}

	// 알림 대상자를 채용상태별로 묶어 건수와 브라우저 확인용 키를 반환합니다.
	public List<Map<String, Object>> AccountRecJoinTodayCounts(Map<String, Object> paramMap) {
		Map<String, List<String>> keysByStatus = new LinkedHashMap<>();
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			for (Map<String, Object> row : operateMapper.AccountRecJoinTodayList(paramMap)) {
				String status = (String) row.get("use_yn");
				String source = status + ":" + row.get("member_id");
				String key = HexFormat.of().formatHex(digest.digest(source.getBytes(StandardCharsets.UTF_8)));
				keysByStatus.computeIfAbsent(status, ignored -> new ArrayList<>()).add(key);
			}
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
		return keysByStatus.entrySet().stream()
				.map(entry -> Map.<String, Object>of(
						"use_yn", entry.getKey(),
						"join_count", entry.getValue().size(),
						"join_date", paramMap.get("join_start"),
						"join_keys", entry.getValue()))
				.toList();
	}

	// 급식사업부 -> 운영 -> 채용관리 -> 현장 채용현황 저장
	public int AccountRecMembersSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.AccountRecMembersSave(paramMap);
		return iResult;
	}

	// 급식사업부 -> 운영->현장관리, 인사->현장관리 -> 파출관리 조회
	public List<Map<String, Object>> AccountDispatchMemberAllList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.AccountDispatchMemberAllList(paramMap);
		return resultList;
	}

	// 급식사업부 -> 운영->현장관리, 인사->현장관리 -> 파출관리 저장
	public int AccountDispatchMembersSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.AccountDispatchMembersSave(paramMap);
		return iResult;
	}

	// 급식사업부 -> 운영관리 -> 거래처관리 -> 식수현황 조회
	public List<Map<String, Object>> AccountDinnersNumberList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.AccountDinnersNumberList(paramMap);
		return resultList;
	}

	// 식수관리 전체 거래처 엑셀: 선택 월 전체 거래처 식수와 거래처별 추가 식단가 이름을 함께 조회
	public Map<String, Object> AccountDinnersNumberAllList(Map<String, Object> paramMap) {
		Map<String, Object> result = new HashMap<>();
		result.put("diners", operateMapper.AccountDinnersNumberAllList(paramMap));
		result.put("extraDiet", operateMapper.AccountEctDietAllList(paramMap));
		return result;
	}

	// 급식사업부 -> 운영관리 -> 거래처관리 -> 식수현황 저장
	public int AccountDinnersNumberSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.AccountDinnersNumberSave(paramMap);
		return iResult;
	}

	// 급식사업부 -> 운영관리 -> 예산관리 조회
	public List<Map<String, Object>> BudgetManageMentList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.BudgetManageMentList(paramMap);
		return resultList;
	}

	// 급식사업부 -> 운영관리 -> 예산관리(예산기준) 조회
	public List<Map<String, Object>> BudgetStandardList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.BudgetStandardList(paramMap);
		return resultList;
	}

	// 급식사업부 -> 운영관리 -> 예산관리(배식횟수) 조회
	public List<Map<String, Object>> MealsNumberList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.MealsNumberList(paramMap);
		return resultList;
	}

	// 급식사업부 -> 운영관리 -> 예산관리(인건비, 매출대비 45% 이상) 조회
	public List<Map<String, Object>> PersonCostBudgetList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.PersonCostBudgetList(paramMap);
		return resultList;
	}

	// 업장별 일반 직원 급여와 유틸·통합 배부액을 포함한 인건비 예산 현황을 조회
	public List<Map<String, Object>> PersonCostBudgetProjectionList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.PersonCostBudgetProjectionList(paramMap);
		return resultList;
	}

	// 급식사업부 -> 운영관리 -> 인건비 예산 현황 비고 저장(업장+연도+월 단위, 없으면 생성)
	public int PersonCostBudgetNoteSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.PersonCostBudgetNoteSave(paramMap);
		return iResult;
	}

	// 급식사업부 -> 운영관리 -> 예산관리 저장
	public int BudgetTableSave(Map<String, Object> paramMap) {
		return operateMapper.BudgetTableSave(paramMap);
	}

	// 소모품 예산 누계 저장 — 소모품 저장 화면에서 저장 성공 시 백그라운드 호출
	@Transactional(rollbackFor = Exception.class)
	public int SuppliesBudgetSave(Map<String, Object> param) {
		param.put("result", 0); // OUT 파라미터 초기화
		operateMapper.SuppliesBudgetSave(param);
		int result = (int) param.get("result");
		if (result != 1) {
			throw new RuntimeException("SuppliesBudgetSave 프로시저 실패");
		}
		return 1;
	}

	// 급식사업부 -> 운영관리 -> 예산관리 저장 프로시저 호출 + 소모품 예산 누계 갱신
	@Transactional(rollbackFor = Exception.class) // ✅ 전체 작업 트랜잭션
	public int BudgetTotalSave(Map<String, Object> param) {

		int result = 0;

		// 예산 저장 프로시저 호출
		param.put("result", 0); // OUT 값 초기화
		operateMapper.BudgetTotalSave(param);

		// OUT 값 확인
		result = (int) param.get("result");
		if (result != 1) {
			throw new RuntimeException("❌ BudgetTotalSave 프로시저 실패");
		}

		// 소모품 예산 누계 갱신
		param.put("result", 0);
		operateMapper.SuppliesBudgetSave(param);
		result = (int) param.get("result");
		if (result != 1) {
			throw new RuntimeException("❌ SuppliesBudgetSave 프로시저 실패");
		}

		return 1; // ✅ 전체 성공
	}

	// 현장관리 -> 근태관리 -> 연차 정보 조회
	public List<Map<String, Object>> AnnualLeaveList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.AnnualLeaveList(paramMap);
		return resultList;
	}

	// 현장관리 -> 근태관리 -> 연차 항목 삭제
	public int AnnualLeaveDelete(Map<String, Object> paramMap) {
		return operateMapper.AnnualLeaveDelete(paramMap);
	}

	// 현장관리 -> 근태관리 -> 프로시저 생성 연차 레코드 일괄 삭제
	public int AnnualLeaveDeleteProcedureRecords(Map<String, Object> paramMap) {
		return operateMapper.AnnualLeaveDeleteProcedureRecords(paramMap);
	}

	// 현장관리 -> 근태관리 -> 연차 항목 저장(INSERT/UPDATE)
	public int AnnualLeaveSave(Map<String, Object> paramMap) {
		return operateMapper.AnnualLeaveSave(paramMap);
	}

	// 현장관리 -> 근태관리 -> 연차부여여부 저장
	public int AnnualLeaveLedgerYnSave(Map<String, Object> paramMap) {
		return operateMapper.AnnualLeaveLedgerYnSave(paramMap);
	}

	// 현장관리 -> 근태관리 -> 시간외근무 항목 삭제
	public int OverTimeDelete(Map<String, Object> paramMap) {
		return operateMapper.OverTimeDelete(paramMap);
	}

	// 현장관리 -> 근태관리 -> 초과근무 조회
	public List<Map<String, Object>> OverTimeList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.OverTimeList(paramMap);
		return resultList;
	}

	// 운영 -> 긴급인력 -> 업장별 요일 인력 기준 조회
	public List<Map<String, Object>> AccountRecordStandardList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.AccountRecordStandardList(paramMap);
		return resultList;
	}

	// 운영 -> 긴급인력 -> 업장별 요일 인력 기준 저장
	public int AccountRecordStandardSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.AccountRecordStandardSave(paramMap);
		return iResult;
	}

	// 집계표 -> 셀 포인트 조회
	public List<Map<String, Object>> TallySheetPointList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.TallySheetPointList(paramMap);
		return resultList;
	}

	// 집계표 -> 셀 포인트 저장
	public int TallySheetPointSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.TallySheetPointSave(paramMap);
		return iResult;
	}

	// 집계표 -> type 입력가능여부 조회
	public List<Map<String, Object>> TallySheetUseList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.TallySheetUseList(paramMap);
		return resultList;
	}

	// 집계표 -> type 입력가능여부 저장
	public int TallySheetUseSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.TallySheetUseSave(paramMap);
		return iResult;
	}

	// 집계표 -> 거래처·연월의 0원 기타 항목 숨김 여부 조회
	public List<Map<String, Object>> TallySheetOtherHideList(Map<String, Object> paramMap) {
		return operateMapper.TallySheetOtherHideList(paramMap);
	}

	// 집계표 -> 거래처·연월의 0원 기타 항목 숨김 여부 저장
	public int TallySheetOtherHideSave(Map<String, Object> paramMap) {
		return operateMapper.TallySheetOtherHideSave(paramMap);
	}

	// 긴급인력관리 -> 근무가능지역 관리 -> 시도 조회
	public List<Map<String, Object>> SidoList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.SidoList(paramMap);
		return resultList;
	}

	// 긴급인력관리 -> 근무가능지역 관리 -> 시군구 조회
	public List<Map<String, Object>> SigunguList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.SigunguList(paramMap);
		return resultList;
	}

	// 긴급인력관리 -> 근무가능지역 관리 -> 읍면동 조회
	public List<Map<String, Object>> EupmyeondongList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.EupmyeondongList(paramMap);
		return resultList;
	}

	// 긴급인력관리 -> 근무가능지역 관리 -> 권역루트 조회
	public List<Map<String, Object>> RootList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.RootList(paramMap);
		return resultList;
	}

	// 긴급인력관리 -> 근무가능지역 관리 -> 권역루트 저장
	public int RootSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.RootSave(paramMap);
		return iResult;
	}

	// 긴급인력관리 -> 현재 출근부 현황 조회
	public List<Map<String, Object>> RecordSituationList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.RecordSituationList(paramMap);
		return resultList;
	}

	// 긴급인력관리 -> 필수인력 조회
	public List<Map<String, Object>> RecordStandardList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.RecordStandardList(paramMap);
		return resultList;
	}

	// 긴급인력관리 -> 인력정보 조회
	public List<Map<String, Object>> FieldPersonMasterList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.FieldPersonMasterList(paramMap);
		return resultList;
	}

	// 긴급인력관리 -> 인력, 루트 매핑 조회
	public List<Map<String, Object>> PersonToRootList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.PersonToRootList(paramMap);
		return resultList;
	}

	// 긴급인력관리 -> 긴급인력 조회
	public List<Map<String, Object>> EmergencyPersonList(Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = new ArrayList<>();
		resultList = operateMapper.EmergencyPersonList(paramMap);
		return resultList;
	}

	// 긴급인력관리 -> 인력, 근무가능지역 매핑 저장
	public int PersonToRootSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.PersonToRootSave(paramMap);
		return iResult;
	}

	// 긴급인력관리 -> 인력정보 저장
	public int FieldPersonSave(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.FieldPersonSave(paramMap);
		return iResult;
	}

	// 긴급인력관리 -> 긴급인력 채용정보 저장
	public int EmergencyPersonEmployment(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.EmergencyPersonEmployment(paramMap);
		return iResult;
	}

	// 긴급인력관리 -> 연락 이력 저장
	public int SaveCallHistory(Map<String, Object> paramMap) {
		int iResult = 0;
		iResult = operateMapper.SaveCallHistory(paramMap);
		return iResult;
	}

	// 현재 연도와 다음 연도의 한국 공휴일 정보 저장
	public int KoreaHolidaySync() {
		int iResult = 0;
		if (holidayServiceKey == null || holidayServiceKey.isBlank()) {
			return iResult;
		}

		int currentYear = LocalDate.now().getYear();
		for (int year = currentYear; year <= currentYear + 1; year++) {
			for (int month = 1; month <= 12; month++) {
				iResult += KoreaHolidaySync(year, month);
			}
		}
		return iResult;
	}

	// 한국천문연구원 공휴일 정보를 연월 단위로 조회
	private int KoreaHolidaySync(int year, int month) {
		int iResult = 0;
		String url = UriComponentsBuilder
				.fromHttpUrl("http://apis.data.go.kr/B090041/openapi/service/SpcdeInfoService/getRestDeInfo")
				.queryParam("ServiceKey", holidayServiceKey)
				.queryParam("solYear", year)
				.queryParam("solMonth", String.format("%02d", month))
				.queryParam("numOfRows", 100)
				.build(false)
				.toUriString();

		byte[] responseBytes = restTemplate.getForObject(url, byte[].class);
		if (responseBytes == null || responseBytes.length == 0) {
			return iResult;
		}
		String responseText = new String(responseBytes, StandardCharsets.UTF_8);

		NodeList itemList = getXmlDocument(responseText).getElementsByTagName("item");
		for (int i = 0; i < itemList.getLength(); i++) {
			Element item = (Element) itemList.item(i);
			if ("Y".equals(getXmlValue(item, "isHoliday"))) {
				iResult += HolidaySave(item);
			}
		}

		return iResult;
	}

	// 공공데이터 공휴일 항목을 DB 저장 형식으로 변환하는 메서드
	private int HolidaySave(Element item) {
		Map<String, Object> paramMap = new HashMap<String, Object>();
		paramMap.put("holiday_date", getXmlValue(item, "locdate"));
		paramMap.put("country_code", "KR");
		paramMap.put("country_name", "대한민국");
		paramMap.put("holiday_name", getXmlValue(item, "dateName"));
		paramMap.put("holiday_sn", getXmlValue(item, "seq"));

		return operateMapper.HolidaySave(paramMap);
	}

	// 공공데이터 XML 응답을 문서 객체로 변환하는 메서드
	private Document getXmlDocument(String responseText) {
		try {
			DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
			DocumentBuilder builder = factory.newDocumentBuilder();
			return builder.parse(new InputSource(new StringReader(responseText)));
		} catch (Exception e) {
			throw new IllegalStateException("공공데이터 공휴일 XML 응답 파싱 오류", e);
		}
	}

	// 공공데이터 XML 항목 태그 값 조회
	private String getXmlValue(Element item, String tagName) {
		if (item == null || item.getElementsByTagName(tagName).getLength() == 0) {
			return "";
		}

		return item.getElementsByTagName(tagName).item(0).getTextContent();
	}

	// ===== 급식사업부 -> 운영관리 -> 메뉴/레시피 관리 (메뉴 마스터) =====

	// page/pageSize가 같이 넘어오면 해당 페이지만, 없으면(과거 호출 호환) 전체를 조회한다.
	public List<Map<String, Object>> MenuList(Map<String, Object> paramMap) {
		Object pageSize = paramMap.get("pageSize");
		if (pageSize != null && !String.valueOf(pageSize).isBlank()) {
			int page = Integer.parseInt(String.valueOf(paramMap.getOrDefault("page", "1")));
			int size = Integer.parseInt(String.valueOf(pageSize));
			// 쿼리 파라미터로 넘어온 값은 문자열이라, LIMIT 바인딩 시 MyBatis가 숫자가 아닌
			// 문자열로 렌더링해 SQL 문법 에러가 난다(LIMIT ?, '20'). 반드시 Integer로 되돌려 넣는다.
			paramMap.put("pageSize", size);
			paramMap.put("offset", Math.max(0, (page - 1) * size));
		}
		return operateMapper.MenuList(paramMap);
	}

	// 메뉴 목록 전체 건수 (MenuList와 동일한 검색 조건 기준, 페이지네이션 표시용)
	public int MenuListCount(Map<String, Object> paramMap) {
		return operateMapper.MenuListCount(paramMap);
	}

	// 메뉴 신규 등록/수정 (menu_id 있으면 수정, 없으면 신규 채번 후 upsert)
	// menu_name_raw는 별도 입력 화면이 없어 일단 menu_name과 동일하게 채운다(추후 키워드 용도로 분리 예정).
	@Transactional
	public Map<String, Object> MenuSave(Map<String, Object> paramMap) {
		String menuId = (String) paramMap.get("menu_id");

		if (menuId == null || menuId.isBlank()) {
			menuId = operateMapper.NewMenuId();
			paramMap.put("menu_id", menuId);
		}

		Object menuNameRaw = paramMap.get("menu_name_raw");
		if (menuNameRaw == null || String.valueOf(menuNameRaw).isBlank()) {
			paramMap.put("menu_name_raw", paramMap.get("menu_name"));
		}

		operateMapper.MenuUpsert(paramMap);

		return operateMapper.MenuOne(paramMap);
	}

	// 운영관리 -> 메뉴 관리 -> 메뉴 논리삭제
	public int MenuDelete(Map<String, Object> paramMap) {
		return operateMapper.MenuDelete(paramMap);
	}

	// ===== 급식사업부 -> 운영관리 -> 메뉴/레시피 관리 (표준 레시피 정보) =====

	// 운영관리 -> 레시피 관리 -> menu_id 기준 레시피 정보 조회
	public Map<String, Object> RecipeInfoGet(Map<String, Object> paramMap) {
		Map<String, Object> recipeInfo = operateMapper.RecipeInfoByMenuId(paramMap);
		return recipeInfo != null ? recipeInfo : new HashMap<>();
	}

	// 운영관리 -> 레시피 관리 -> 레시피 정보(제목/조리순서/보관방법/알레르기) 저장
	@Transactional
	public Map<String, Object> RecipeInfoSave(Map<String, Object> paramMap) {
		String menuId = (String) paramMap.get("menu_id");
		Map<String, Object> recipeInfo = ensureRecipeInfo(menuId, (String) paramMap.get("user_id"));

		paramMap.put("recipe_id", recipeInfo.get("recipe_id"));
		operateMapper.RecipeInfoUpdate(paramMap);

		Map<String, Object> lookup = new HashMap<>();
		lookup.put("menu_id", menuId);
		return operateMapper.RecipeInfoByMenuId(lookup);
	}

	// menu_id에 해당하는 tb_recipe_info가 없으면 빈 레코드를 만들어 recipe_id를 발급한다.
	private Map<String, Object> ensureRecipeInfo(String menuId, String userId) {
		Map<String, Object> lookup = new HashMap<>();
		lookup.put("menu_id", menuId);
		Map<String, Object> existing = operateMapper.RecipeInfoByMenuId(lookup);
		if (existing != null) return existing;

		Map<String, Object> menu = operateMapper.MenuOne(lookup);
		String menuName = menu != null ? String.valueOf(menu.get("menu_name")) : "";

		Map<String, Object> insertMap = new HashMap<>();
		insertMap.put("menu_id", menuId);
		insertMap.put("menu_name", menuName);
		insertMap.put("title", menuName);
		insertMap.put("summary", null);
		insertMap.put("servings_note", null);
		insertMap.put("ingredients_json", null);
		insertMap.put("steps_json", null);
		insertMap.put("tips_json", null);
		insertMap.put("storage_json", null);
		insertMap.put("allergens_json", null);
		insertMap.put("recipe_json", null);
		insertMap.put("user_id", userId);
		operateMapper.RecipeInfoInsert(insertMap); // insertMap에 recipe_id가 채워짐(useGeneratedKeys)

		return operateMapper.RecipeInfoByMenuId(lookup);
	}

	// ===== 급식사업부 -> 운영관리 -> 메뉴/레시피 관리 (레시피 식재료 상세) =====

	// 운영관리 -> 메뉴/레시피 관리 -> menu_id 기준 식재료 상세 목록 조회
	public List<Map<String, Object>> RecipeDetailList(Map<String, Object> paramMap) {
		return operateMapper.RecipeDetailListByMenuId(paramMap);
	}

	// 한 메뉴의 식재료 행 배열을 통째로 upsert (recipe_detail_id 있으면 수정, 없으면 신규)
	@Transactional
	public List<Map<String, Object>> RecipeDetailSaveAll(String menuId, List<Map<String, Object>> rows, String userId) {
		Map<String, Object> recipeInfo = ensureRecipeInfo(menuId, userId);
		Object recipeId = recipeInfo.get("recipe_id");

		for (Map<String, Object> row : rows) {
			row.put("menu_id", menuId);
			row.put("recipe_id", recipeId);
			row.put("user_id", userId);

			Object detailId = row.get("recipe_detail_id");
			if (detailId == null || String.valueOf(detailId).isBlank()) {
				row.put("recipe_detail_id", null); // 빈 문자열이면 AUTO_INCREMENT가 신규 채번하도록 null로 정규화
			}
			operateMapper.RecipeDetailUpsert(row);
		}

		Map<String, Object> lookup = new HashMap<>();
		lookup.put("menu_id", menuId);
		return operateMapper.RecipeDetailListByMenuId(lookup);
	}

	// 운영관리 -> 메뉴/레시피 관리 -> 식재료 상세 행 삭제
	public int RecipeDetailDelete(Map<String, Object> paramMap) {
		return operateMapper.RecipeDetailDelete(paramMap);
	}

	// ===== 급식사업부 -> 운영관리 -> 메뉴/레시피 관리 (표준 식재료 마스터) =====

	// page/pageSize가 같이 넘어오면 해당 페이지만, 없으면(과거 호출 호환) 전체를 조회한다. (MenuList와 동일한 패턴)
	public List<Map<String, Object>> IngredientList(Map<String, Object> paramMap) {
		Object pageSize = paramMap.get("pageSize");
		if (pageSize != null && !String.valueOf(pageSize).isBlank()) {
			int page = Integer.parseInt(String.valueOf(paramMap.getOrDefault("page", "1")));
			int size = Integer.parseInt(String.valueOf(pageSize));
			// 쿼리 파라미터로 넘어온 값은 문자열이라, LIMIT 바인딩 시 MyBatis가 숫자가 아닌
			// 문자열로 렌더링해 SQL 문법 에러가 난다(LIMIT ?, '20'). 반드시 Integer로 되돌려 넣는다.
			paramMap.put("pageSize", size);
			paramMap.put("offset", Math.max(0, (page - 1) * size));
		}
		return operateMapper.IngredientList(paramMap);
	}

	// 식재료 목록 전체 건수 (IngredientList와 동일한 검색 조건 기준, 페이지네이션 표시용)
	public int IngredientListCount(Map<String, Object> paramMap) {
		return operateMapper.IngredientListCount(paramMap);
	}

	// 운영관리 -> 메뉴/레시피 관리 -> 식재료 자동완성 검색
	public List<Map<String, Object>> IngredientSearchList(Map<String, Object> paramMap) {
		return operateMapper.IngredientSearchList(paramMap);
	}

	// 식재료 즉석 등록: 이름/기준단위만 받아 새 ingredient_id를 채번해 등록
	// 같은 표준명(대소문자/앞뒤공백 무시)의 식재료가 이미 있으면 새로 만들지 않고 기존 것을 그대로 반환한다.
	// ingredient_name_raw는 별도 입력 화면이 없어 일단 ingredient_name_std와 동일하게 채운다(추후 키워드 용도로 분리 예정).
	@Transactional
	public Map<String, Object> IngredientQuickSave(Map<String, Object> paramMap) {
		Map<String, Object> existing = operateMapper.IngredientByName(paramMap);
		if (existing != null) return existing;

		Object nameRaw = paramMap.get("ingredient_name_raw");
		if (nameRaw == null || String.valueOf(nameRaw).isBlank()) {
			paramMap.put("ingredient_name_raw", paramMap.get("ingredient_name_std"));
		}

		String ingredientId = operateMapper.NewIngredientId();
		paramMap.put("ingredient_id", ingredientId);
		operateMapper.IngredientInsert(paramMap);
		return operateMapper.IngredientOne(paramMap);
	}

	// 식재료 단건 상세 조회 (레시피/메뉴 화면에서 식재료 상세 보완용)
	public Map<String, Object> IngredientGet(Map<String, Object> paramMap) {
		return operateMapper.IngredientOne(paramMap);
	}

	// 식재료 상세정보 수정. 표준명이 바뀌면 원본명도 같이 맞춰준다(위와 동일한 이유).
	@Transactional
	public Map<String, Object> IngredientUpdate(Map<String, Object> paramMap) {
		Object nameStd = paramMap.get("ingredient_name_std");
		if (nameStd != null && !String.valueOf(nameStd).isBlank()) {
			paramMap.put("ingredient_name_raw", nameStd);
		}
		operateMapper.IngredientUpdate(paramMap);
		return operateMapper.IngredientOne(paramMap);
	}

	// 식재료 관리 탭 전용 신규 등록/수정 (ingredient_id 있으면 수정, 없으면 신규 채번 후 등록).
	// 기존 IngredientQuickSave/IngredientUpdate를 그대로 재사용해 이름 중복 방지·raw 자동 동기화 로직을 공유한다.
	@Transactional
	public Map<String, Object> IngredientSave(Map<String, Object> paramMap) {
		Object ingredientId = paramMap.get("ingredient_id");
		if (ingredientId == null || String.valueOf(ingredientId).isBlank()) {
			return IngredientQuickSave(paramMap);
		}
		return IngredientUpdate(paramMap);
	}

	// 식재료 삭제. 레시피에서 이미 사용 중인 식재료는 tb_recipe_detail의 FK(ON DELETE RESTRICT)에 걸려
	// DataIntegrityViolationException이 나는데, 이걸 화면에서 이해할 수 있는 메시지로 바꿔서 던진다.
	public int IngredientDelete(Map<String, Object> paramMap) {
		try {
			return operateMapper.IngredientDelete(paramMap);
		} catch (DataIntegrityViolationException e) {
			throw new IllegalStateException("이미 레시피에서 사용 중인 식재료라 삭제할 수 없습니다.");
		}
	}

	// ===== 급식사업부 -> 운영관리 -> 메뉴/레시피 관리 (레시피 영상 - 유튜브 링크) =====

	// 운영관리 -> 레시피 관리 -> menu_id 기준 레시피 영상(유튜브 링크) 목록 조회
	public List<Map<String, Object>> RecipeVideoList(Map<String, Object> paramMap) {
		return operateMapper.RecipeVideoListByMenuId(paramMap);
	}

	// video_id 없으면 신규 등록, 있으면 수정. 저장 후 최신 목록을 통째로 돌려준다.
	@Transactional
	public List<Map<String, Object>> RecipeVideoSave(Map<String, Object> paramMap) {
		String menuId = (String) paramMap.get("menu_id");
		String userId = (String) paramMap.get("user_id");
		Map<String, Object> recipeInfo = ensureRecipeInfo(menuId, userId);
		paramMap.put("recipe_id", recipeInfo.get("recipe_id"));

		Object videoId = paramMap.get("video_id");
		if (videoId == null || String.valueOf(videoId).isBlank()) {
			operateMapper.RecipeVideoInsert(paramMap);
		} else {
			operateMapper.RecipeVideoUpdate(paramMap);
		}

		Map<String, Object> lookup = new HashMap<>();
		lookup.put("menu_id", menuId);
		return operateMapper.RecipeVideoListByMenuId(lookup);
	}

	// 운영관리 -> 레시피 관리 -> 레시피 영상 삭제
	public int RecipeVideoDelete(Map<String, Object> paramMap) {
		return operateMapper.RecipeVideoDelete(paramMap);
	}

	// ===== 급식사업부 -> 운영관리 -> 메뉴/레시피 관리 (레시피 이미지) =====

	// 운영관리 -> 레시피 관리 -> menu_id 기준 레시피 이미지 목록 조회
	public List<Map<String, Object>> RecipeImageList(Map<String, Object> paramMap) {
		return operateMapper.RecipeImageListByMenuId(paramMap);
	}

	// 이미지 파일은 공용 업로드 엔드포인트로 먼저 올리고, 여기서는 그 결과(file_url 등) 메타정보만 저장한다.
	@Transactional
	public List<Map<String, Object>> RecipeImageSave(Map<String, Object> paramMap) {
		String menuId = (String) paramMap.get("menu_id");
		String userId = (String) paramMap.get("user_id");
		Map<String, Object> recipeInfo = ensureRecipeInfo(menuId, userId);
		paramMap.put("recipe_id", recipeInfo.get("recipe_id"));
		paramMap.put("file_id", java.util.UUID.randomUUID().toString());

		operateMapper.RecipeImageInsert(paramMap);

		Map<String, Object> lookup = new HashMap<>();
		lookup.put("menu_id", menuId);
		return operateMapper.RecipeImageListByMenuId(lookup);
	}

	// 운영관리 -> 레시피 관리 -> 대표 이미지 지정
	public int RecipeImageSetPrimary(Map<String, Object> paramMap) {
		return operateMapper.RecipeImageSetPrimary(paramMap);
	}

	// 운영관리 -> 레시피 관리 -> 레시피 이미지 삭제
	public int RecipeImageDelete(Map<String, Object> paramMap) {
		return operateMapper.RecipeImageDelete(paramMap);
	}

	// ===== 급식사업부 -> 운영관리 -> 메뉴/레시피 관리 (레시피 관리 탭 진입 시 한 번에 조회) =====

	// 레시피 관리 탭에서 메뉴 선택 시 정보/식재료 상세/영상/이미지를 각각 4번 호출하던 것을
	// 1번의 요청으로 합쳐 내려준다.
	public Map<String, Object> RecipeBundleGet(Map<String, Object> paramMap) {
		Map<String, Object> result = new HashMap<>();
		result.put("info", RecipeInfoGet(paramMap));
		result.put("details", RecipeDetailList(paramMap));
		result.put("videos", RecipeVideoList(paramMap));
		result.put("images", RecipeImageList(paramMap));
		return result;
	}

    // 입력값을 공백이 제거된 문자열로 변환합니다.
    private String dispatchText(Map<String, Object> row, String key) {
        return Objects.toString(row.get(key), "").trim();
    }

    // 공고와 파출정보의 필수 입력값을 확인합니다.
    private void requireDispatchFields(Map<String, Object> row, String... keys) {
        for (String key : keys) {
            if (dispatchText(row, key).isEmpty()) throw new IllegalArgumentException("필수 입력값을 확인해 주세요. " + key);
        }
    }

    // 공고사본의 플랫폼별 게시 여부 컬럼 (원본 시트 M~X열 순서)
    private static final List<String> RECRUITMENT_PLATFORM_KEYS = List.of(
            "platform_worknet", "platform_saramin", "platform_jobkorea", "platform_albacheonguk",
            "platform_albamon", "platform_band", "platform_dietitian_helper", "platform_foodnjob",
            "platform_daangn", "platform_gyocharo", "platform_byeoruk", "platform_etc");

    // 공고사본 목록을 등록 순서대로 조회합니다. (플랫폼별 게시 여부 컬럼 포함)
    public List<Map<String, Object>> RecruitmentPostList() {
        return operateMapper.RecruitmentPostList(Map.of());
    }

    // 공고사본을 저장합니다. 플랫폼별 게시 여부는 1·true·O이면 1, 그 외와 빈값은 0으로 저장합니다.
    public Object RecruitmentPostSave(Map<String, Object> row) {
        requireDispatchFields(row, "account_name", "position_type");
        for (String key : RECRUITMENT_PLATFORM_KEYS) {
            String value = dispatchText(row, key);
            row.put(key, "1".equals(value) || "true".equalsIgnoreCase(value) || "O".equalsIgnoreCase(value) ? 1 : 0);
        }
        if (row.get("id") == null) operateMapper.RecruitmentPostInsert(row);
        else if (operateMapper.RecruitmentPostUpdate(row) == 0) throw new IllegalArgumentException("공고를 찾을 수 없습니다.");
        return row.get("id");
    }

    // 파출업체 목록을 지역별로 반환합니다.
    public List<Map<String, Object>> DispatchAgencyList() {
        return operateMapper.DispatchAgencyList(Map.of());
    }

    // 업체명을 확인하고 담당 지역과 함께 파출업체 정보를 저장합니다.
    public Object DispatchAgencySave(Map<String, Object> row) {
        requireDispatchFields(row, "name");
        String region = dispatchText(row, "region");
        row.put("region", region.isEmpty() ? null : region);
        if (row.get("id") == null) operateMapper.DispatchAgencyInsert(row);
        else if (operateMapper.DispatchAgencyUpdate(row) == 0) throw new IllegalArgumentException("업체를 찾을 수 없습니다.");
        return row.get("id");
    }

    // 파출업체 안 쓰는 사유를 저장합니다. (빈 값이면 사유를 지워 다시 사용 중으로 되돌림)
    public Object DispatchAgencyUnusedReasonSave(long id, Map<String, Object> row) {
        String reason = dispatchText(row, "unused_reason");
        if (reason.length() > 50) throw new IllegalArgumentException("사유는 50자 이내로 입력해 주세요.");
        Map<String, Object> params = new HashMap<>();
        params.put("id", id);
        params.put("unused_reason", reason.isEmpty() ? null : reason);
        if (operateMapper.DispatchAgencyUnusedReasonUpdate(params) == 0) throw new IllegalArgumentException("업체를 찾을 수 없습니다.");
        return id;
    }

    // 파출명부의 이름·연락처·주민번호 조합별 중복 제거 목록 조회 (출근부 파출등록 이름 검색은 연락처를 가리지 않고 전달)
    public List<Map<String, Object>> DispatchPeopleList(String name, boolean search) {
        Map<String, Object> params = new HashMap<>();
        params.put("name", name);
        if (search) {
            if (name == null || name.isBlank()) return List.of();
            params.put("search_only", true);
        }
        List<Map<String, Object>> result = operateMapper.DispatchPeopleList(params);
        if (!search) return result;
        List<Map<String, Object>> options = new ArrayList<>();
        for (Map<String, Object> row : result) {
            Map<String, Object> option = new HashMap<>();
            for (String key : List.of("member_id", "name", "phone", "position_type", "dispatch_account")) option.put(key, row.get(key));
            options.add(option);
        }
        return options;
    }

    // 기존 인력의 최근 파출명부 연락처·주민번호·계좌번호 조회
    public Map<String, Object> DispatchPersonStoredIdentity(String memberId) {
        return operateMapper.DispatchPersonStoredIdentity(Map.of("member_id", memberId));
    }

    // 출근부 파출등록 이름칸이 비어 있을 때 보여 줄 이 업장 최근 출근 인력 (보고 있는 달 직전 3달)
    public List<Map<String, Object>> DispatchRecentPeople(String accountId, int year, int month) {
        if (accountId == null || accountId.isBlank()) return List.of();
        java.time.YearMonth target = java.time.YearMonth.of(year, month);
        java.time.YearMonth from = target.minusMonths(3);
        java.time.YearMonth to = target.minusMonths(1);
        Map<String, Object> params = new HashMap<>();
        params.put("account_id", accountId);
        params.put("year", year);
        params.put("month", month);
        params.put("from_ym", from.getYear() * 100 + from.getMonthValue());
        params.put("to_ym", to.getYear() * 100 + to.getMonthValue());
        return operateMapper.DispatchRecentPeople(params);
    }

    // 인력관리 시트 날짜별 행에 쓰는 동일인별 실제 파출 근무일 전체 조회 (대표 인력번호 기준)
    public List<Map<String, Object>> DispatchPeopleWorkDays() { return operateMapper.DispatchPeopleWorkDays(); }

    // 선택 인력과 동일한 이름·연락처·주민번호의 거래처별 파출명부 및 근무 이력 조회
    public List<Map<String, Object>> DispatchPersonHistory(String memberId) { return operateMapper.DispatchPersonHistory(Map.of("member_id", memberId)); }

    @SuppressWarnings("unchecked")
    // 일괄 저장 요청의 행 목록을 검사하고 복사합니다.
    private List<Map<String, Object>> dispatchInputRows(Object value) {
        if (!(value instanceof List<?> list)) throw new IllegalArgumentException("입력 목록을 확인해 주세요.");
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object entry : list) {
            if (!(entry instanceof Map)) throw new IllegalArgumentException("입력 행을 확인해 주세요.");
            result.add(new HashMap<>((Map<String, Object>) entry));
        }
        return result;
    }

    // 기존 식별자를 유지하며 인력 마스터를 저장합니다.
    private String DispatchPersonSave(Map<String, Object> row) {
        requireDispatchFields(row, "name");
        if (row.get("idx") != null) {
            String existingId = operateMapper.DispatchMemberIdByIdx(row);
            if (existingId == null) throw new IllegalArgumentException("인력을 찾을 수 없습니다.");
            row.put("member_id", existingId);
        }
        if (dispatchText(row, "member_id").isEmpty()) row.put("member_id", dispatchAccountService.NowDateKey());
        Map<String, Object> existing = operateMapper.DispatchPersonDetail(row);
        Map<String, Object> values = new HashMap<>();
        if (existing != null) values.putAll(existing);
        values.putAll(row);
        values.putIfAbsent("salary", 0);
        values.putIfAbsent("car_yn", "N");
        values.putIfAbsent("status", "1");
        values.putIfAbsent("manpower_type", "4");
        operateMapper.DispatchPersonSave(values);
        // 인력관리에서 고친 사람 정보를 이번 달 이후 파출명부에 반영 (지난달 명부는 지급 당시 값 유지)
        dispatchAccountService.DispatchRosterSync(dispatchText(row, "member_id"), AccountService.currentDispatchYm());
        return dispatchText(row, "member_id");
    }

    @Transactional
    // 인력관리에서 입력한 인력을 일괄 저장합니다.
    public List<String> DispatchPeopleSave(Map<String, Object> body) {
        List<Map<String, Object>> items = body.containsKey("data") ? dispatchInputRows(body.get("data")) : List.of(body);
        List<String> ids = new ArrayList<>();
        for (Map<String, Object> row : items) ids.add(DispatchPersonSave(row));
        return ids;
    }

    @Transactional
    // 인력관리 우클릭 행삭제: 명부에만 있는 인력은 마스터 행을 먼저 만들고 삭제 표시 (파출명부·출근기록은 유지)
    public void DispatchPersonDelete(String memberId, String userId) {
        Map<String, Object> person = operateMapper.DispatchPersonDetail(Map.of("member_id", memberId));
        if (person == null) throw new IllegalArgumentException("인력을 찾을 수 없습니다.");
        if (person.get("idx") == null) {
            Map<String, Object> row = new HashMap<>(person);
            row.put("user_id", userId);
            DispatchPersonSave(row);
        }
        Map<String, Object> params = new HashMap<>();
        params.put("member_id", memberId);
        params.put("user_id", userId);
        operateMapper.DispatchPersonDelete(params);
    }

    @Transactional
    // 파출명부에서 동일 거래처·연월·인력의 등록 여부를 확인하고 출근부 파출정보를 저장합니다.
    public Map<String, Object> DispatchPersonRegistration(Map<String, Object> row) {
        // 검색으로 고른 기존 인력은 비워 둔 연락처·주민번호·계좌번호를 최근 파출명부 저장값으로 채웁니다.
        if (!dispatchText(row, "member_id").isEmpty()) {
            Map<String, Object> stored = operateMapper.DispatchPersonStoredIdentity(row);
            if (stored != null) {
                for (String key : List.of("phone", "rrn", "account_number")) {
                    if (dispatchText(row, key).isEmpty()) row.put(key, stored.get(key));
                }
            }
        }
        requireDispatchFields(row, "account_id", "record_year", "record_month", "name", "rrn", "account_number");
        if (!dispatchText(row, "member_id").isEmpty() && operateMapper.DispatchPersonDetail(row) == null) throw new IllegalArgumentException("선택한 인력을 찾을 수 없습니다.");
        if (dispatchText(row, "member_id").isEmpty()) row.put("member_id", dispatchAccountService.NowDateKey());
        Map<String, Object> person = operateMapper.DispatchPersonDetail(row);
        if (person == null || person.get("idx") == null) DispatchPersonSave(row);
        // 인력 행을 잠가 같은 업장에 대한 동시 등록을 순차 처리합니다.
        operateMapper.DispatchPersonLock(row);
        Map<String, Object> existing = operateMapper.DispatchRegistrationExisting(row);
        if (existing == null) {
            row.put("del_yn", "N");
            dispatchAccountService.AccountDispatchMemberSave(row);
        } else row.put("member_id", existing.get("member_id"));
        return Map.of("code", 200, "member_id", row.get("member_id"), "already_registered", existing != null);
    }
}
