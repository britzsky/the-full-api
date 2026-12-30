package com.example.demo.mapper;

import java.util.List;
import java.util.Map;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface OperateMapper {
	
	List<Map<String, Object>> TallySheetList(Map<String, Object> paramMap);						// 급식사업부 -> 운영관리 -> 집계표 조회
	List<Map<String, Object>> TallySheetAllList(Map<String, Object> paramMap);					// 급식사업부 -> 운영관리 -> 집계표 전체 업장 조회 (엑셀 다운로드 전용)
	Map<String, Object> TallySheetNote(Map<String, Object> paramMap);							// 급식사업부 -> 운영관리 -> 집계표 메모 조회

	List<Map<String, Object>> VendorTallyWellstoryList(Map<String, Object> paramMap);			// 급식사업부 -> 예산 -> 거래처 집계표 -> 삼성웰스토리(type 1~4) 일자별 매입금액
	List<Map<String, Object>> VendorTallyAwhomeList(Map<String, Object> paramMap);				// 급식사업부 -> 예산 -> 거래처 집계표 -> 아워홈(type 1042) 일자별 매입금액
	List<Map<String, Object>> VendorTallyScenicList(Map<String, Object> paramMap);				// 급식사업부 -> 예산 -> 거래처 집계표 -> 경관식(itemType 3) 일자별 매입금액
	List<Map<String, Object>> VendorTallyLunchAvgList(Map<String, Object> paramMap);				// 급식사업부 -> 예산 -> 거래처 집계표 -> 거래처별 중식 평균식수
	
	String NowDateKey();
	
	int TallyNowMonthSave(Map<String, Object> paramMap);										// 급식사업부 -> 운영관리 -> 본월 집계표 저장
	int TallyBeforeMonthSave(Map<String, Object> paramMap);										// 급식사업부 -> 운영관리 -> 이월 집계표 저장
	int TallySheetNoteSave(Map<String, Object> paramMap);										// 급식사업부 -> 운영관리 -> 집계표 메모 저장(기존 row)
	int TallySheetNoteInitSave(Map<String, Object> paramMap);									// 급식사업부 -> 운영관리 -> 집계표 메모 저장(row 생성)
	List<Map<String, Object>> TallySheetWeekOverList(Map<String, Object> paramMap);				// 급식사업부 -> 운영관리 -> 집계표 주차별 예산 초과 사유·개선 계획 조회
	int TallySheetWeekOverSave(Map<String, Object> paramMap);									// 급식사업부 -> 운영관리 -> 집계표 주차별 예산 초과 사유·개선 계획 저장
	int PropertiesSave(Map<String, Object> paramMap);											// 급식사업부 -> 운영관리 -> 기물리스트 저장
	List<Map<String, Object>> PropertiesList(Map<String, Object> paramMap);						// 급식사업부 -> 운영관리 -> 기물리스트 조회
	List<Map<String, Object>> HygieneList(Map<String, Object> paramMap);						// 급식사업부 -> 운영관리 -> 위생관리 조회
	Boolean lockHygieneAccount(Map<String, Object> paramMap);
	int HygieneInspectionSave(Map<String, Object> paramMap);
	int HygieneSave(Map<String, Object> paramMap);												// 급식사업부 -> 운영관리 -> 위생관리 저장
	List<Map<String, Object>> BranchUploadList(Map<String, Object> paramMap);					// 현장관리 -> 지점업로드 월별 식단표·식판 사진 조회
	int BranchUploadSave(Map<String, Object> paramMap);											// 현장관리 -> 지점업로드 식단표/식판 사진 경로 저장
	int BranchUploadCommentSave(Map<String, Object> paramMap);									// 현장관리 -> 지점업로드 식판 사진 코멘트 저장
	List<Map<String, Object>> ContractList(Map<String, Object> paramMap);						// 인사 -> 근로계약서 현황 목록 조회
	Map<String, Object> ContractDetail(Map<String, Object> paramMap);							// 인사 -> 근로계약서 1건 상세 조회
	int ContractInsert(Map<String, Object> paramMap);											// 인사 -> 근로계약서 신규 등록
	int ContractUpdate(Map<String, Object> paramMap);											// 인사 -> 근로계약서 수정 (서명완료 건 제외)
	List<Map<String, Object>> ContractRecMemberList(Map<String, Object> paramMap);			// 인사 -> 근로계약서 작성용 요양원 채용 진행중 인원 목록
	int ContractHeadOfficeManagerCount(Map<String, Object> paramMap);						// 인사 -> 근로계약서 본사 계약서 열람 권한(인사팀·개발팀) 확인
	int ContractHeadOfficeCount(Map<String, Object> paramMap);								// 인사 -> 근로계약서 본사 계약서 여부 확인
	List<Map<String, Object>> ContractHeadOfficeMemberList(Map<String, Object> paramMap);	// 인사 -> 근로계약서 작성용 본사 직원 목록 (대표 제외)
	List<Map<String, Object>> ContractDispatchMemberList(Map<String, Object> paramMap);		// 인사 -> 근로계약서 작성용 요양원 파출 직원 목록 (기준월별)
	int ContractDelete(Map<String, Object> paramMap);											// 인사 -> 근로계약서 삭제 처리 (서명완료 건 제외)
	int ContractRecCancelDelete(Map<String, Object> paramMap);								// 인사 -> 채용취소된 사람의 서명 전 근로계약서 회수
	int ContractRecCancelCount(Map<String, Object> paramMap);								// 인사 -> 채용취소된 사람인지 확인 (근로계약서 저장 차단용)
	List<Map<String, Object>> AppContractList(Map<String, Object> paramMap);					// 앱 전자계약 -> 본인 계약서 목록 조회
	int AppContractUnsignedCount(Map<String, Object> paramMap);									// 앱 홈 -> 서명 전 본인 계약서 수
	Map<String, Object> AppContractDetail(Map<String, Object> paramMap);						// 앱 전자계약 -> 본인 계약서 1건 조회 (양식 HTML 생성용)
	Map<String, Object> ContractWebLinkInfo(Map<String, Object> paramMap);						// 웹 서명 링크 -> 계약서의 현재 링크 상태 조회
	int ContractWebLinkUpdate(Map<String, Object> paramMap);									// 웹 서명 링크 -> 새 링크 열쇠 발급 (7일 유효)
	Map<String, Object> WebContractToken(Map<String, Object> paramMap);						// 웹 서명 링크 -> 링크 열쇠로 만료 전 계약서 조회
	int WebContractFailUpdate(Map<String, Object> paramMap);									// 웹 서명 링크 -> 주민번호 확인 실패 횟수 증가
	int ContractViewUpdate(Map<String, Object> paramMap);										// 앱 전자계약 -> 처음 열람 시 확인 상태·확인일시 기록
	int ContractSignUpdate(Map<String, Object> paramMap);										// 앱 전자계약 -> 근로자 서명 완료 기록 (서명본 PDF 경로·해시 포함)
	int ContractMemberFileUpdate(Map<String, Object> paramMap);								// 앱 전자계약 -> 서명 완료 시 현장 직원관리 근로계약서 첨부를 서명본 PDF로 교체
	int ContractRecMemberFileUpdate(Map<String, Object> paramMap);							// 앱 전자계약 -> 서명 완료 시 채용관리 근로계약서 첨부를 서명본 PDF로 교체
	int AppPushTokenSave(Map<String, Object> paramMap);										// 앱 -> 푸시 토큰 저장 (로그인 시, 기기별 1행)
	int AppPushTokenDelete(Map<String, Object> paramMap);										// 앱 -> 푸시 토큰 삭제 (로그아웃·수신 불가 토큰)
	List<Map<String, Object>> ContractPushTargets(Map<String, Object> paramMap);				// 근로계약서 -> 알림 대상 푸시 토큰 조회 (contract_ids)
	Map<String, Object> ContractTemplate(@Param("cor_type") int corType);							// 근로계약서 -> 구분별 조항 양식 조회 (1 법인, 2 개인)
	int ContractTemplateSave(Map<String, Object> paramMap);										// 근로계약서 -> 구분별 조항 양식 저장
	int ContractUnsignedCount(@Param("cor_type") int corType);									// 근로계약서 -> 구분별 서명 전 계약서 수 (양식 저장 안내용)
	Map<String, Object> ContractPdfPath(Map<String, Object> paramMap);							// 근로계약서 -> 서명 완료 계약서 PDF 경로 조회
	List<Map<String, Object>> HygieneCategoryList(Map<String, Object> paramMap);				// 앱 위생점검 -> 거래처별 카테고리 설정 조회
	int HygieneCategorySave(Map<String, Object> paramMap);										// 앱 위생점검 -> 카테고리 설정 1건 등록/수정
	int HygieneCategoryDeleteExcept(Map<String, Object> paramMap);								// 앱 위생점검 -> 저장 목록에 없는 카테고리 삭제 처리
	List<Map<String, Object>> HygieneCheckList(Map<String, Object> paramMap);					// 앱 위생점검 -> 거래처 점검 기록 누적 조회
	Map<String, Object> HandOverSearch(Map<String, Object> paramMap);							// 급식사업부 -> 운영관리 -> 인수인계서 조회
	int HandOverSave(Map<String, Object> paramMap);												// 급식사업부 -> 운영관리 -> 인수인계서 저장
	List<Map<String, Object>> AccountMappingList(Map<String, Object> paramMap);					// 급식사업부 -> 운영관리 -> 집계표 Modal 거래처 매핑 조회
	List<Map<String, Object>> AccountMappingV2List(Map<String, Object> paramMap);				// 급식사업부 -> 운영관리 -> 집계표 Modal 거래처 매핑 조회 V2
	int AccountMappingSave(Map<String, Object> paramMap);										// 급식사업부 -> 운영관리 -> 집계표 Modal 거래처 매핑 저장
	int AccountRetailBusinessSave(Map<String, Object> paramMap);								// 급식사업부 -> 운영관리 -> 집계표 Modal 거래처 저장
	List<Map<String, Object>> AccountRetailBusinessList(Map<String, Object> paramMap);			// 급식사업부 -> 운영관리 -> 고객사관리 -> 거래처관리 조회
	List<Map<String, Object>> AccountMembersFilesList(Map<String, Object> paramMap);			// 급식사업부 -> 운영관리 -> 고객사관리 -> 면허증 및 자격증관리 조회
	List<Map<String, Object>> AccountTypeForFileList(Map<String, Object> paramMap);				// 급식사업부 -> 운영관리 -> 고객사관리 -> 면허증 및 자격증관리 타입별 조회
	int AccountMembersFilesSave(Map<String, Object> paramMap);									// 급식사업부 -> 운영관리 -> 고객사관리 -> 면허증 및 자격증관리 저장
	List<Map<String, Object>> AccountSubRestaurantList(Map<String, Object> paramMap);			// 급식사업부 -> 운영관리 -> 고객사관리 -> 대체업체 조회
	int AccountSubRestaurantSave(Map<String, Object> paramMap);									// 급식사업부 -> 운영관리 -> 고객사관리 -> 대체업체 저장
	List<Map<String, Object>> AccountMemberWorkSystemList(); 									// 운영/인사 근무형태 조회
	int AccountMemberWorkSystemSave(Map<String, Object> paramMap);								// 운영/인사 근무형태 저장
	int AccountMemberWorkSystemDelete(Map<String, Object> paramMap);							// 운영/인사 근무형태 삭제(del_yn=Y)
	List<Map<String, Object>> AccountMemberSheetList(Map<String, Object> paramMap); 			// 급식사업부 -> 운영관리 -> 고객사관리 -> 인사기록카드 조회
	List<Map<String, Object>> AccountMemberAllList(Map<String, Object> paramMap); 				// 급식사업부 -> 운영->현장관리, 인사->현장관리 -> 직원관리 조회
	List<Map<String, Object>> AccountMemberAllListExcel(Map<String, Object> paramMap);       	// 급식사업부 -> 운영->현장관리, 인사->현장관리 -> 직원관리 전체엑셀 조회
	int AccountMembersSave(Map<String, Object> paramMap);										// 급식사업부 -> 운영->현장관리, 인사->현장관리 -> 직원관리 저장
	List<Map<String, Object>> AccountRecMemberList(Map<String, Object> paramMap); 				// 급식사업부 -> 운영->채용관리 -> 현장 채용현황 조회
	List<Map<String, Object>> AccountRecJoinTodayList(Map<String, Object> paramMap);				// 오늘 실입사 알림 대상 조회
	int AccountRecMembersSave(Map<String, Object> paramMap);									// 급식사업부 -> 운영->채용관리 -> 현장 채용현황 저장
	int AccountRecordSetRecRecordDataSave(Map<String, Object> paramMap);						// 급식사업부 -> 운영->현장관리 채용확정 시, 출근부 적용
	int AccountRecRecordDataDelete(Map<String, Object> paramMap);								// 급식사업부 -> 운영->현장관리 채용확정 또는 채용취소 시, 채용현황 출근부 삭제 적용
	List<Map<String, Object>> AccountDispatchMemberAllList(Map<String, Object> paramMap); 		// 급식사업부 -> 운영->현장관리, 인사->현장관리 -> 파출관리 조회
	int AccountDispatchMembersSave(Map<String, Object> paramMap);								// 급식사업부 -> 운영->현장관리, 인사->현장관리 -> 파출관리 저장
	List<Map<String, Object>> AccountDinnersNumberList(Map<String, Object> paramMap); 			// 급식사업부 -> 운영관리 -> 거래처관리 -> 식수현황
	List<Map<String, Object>> AccountDinnersNumberAllList(Map<String, Object> paramMap); 		// 식수관리 -> 전체 거래처 엑셀용 월별 식수
	List<Map<String, Object>> AccountEctDietAllList(Map<String, Object> paramMap); 				// 식수관리 -> 전체 거래처 엑셀용 추가 식단가 이름
	int AccountDinnersNumberSave(Map<String, Object> paramMap);									// 급식사업부 -> 운영관리 -> 거래처관리 -> 식수현황 저장
	void BudgetTotalSave(Map<String, Object> paramMap);											// 예산 계산 프로시저
	List<Map<String, Object>> BudgetManageMentList(Map<String, Object> paramMap); 				// 급식사업부 -> 운영관리 -> 예산관리 조회
	int BudgetTableSave(Map<String, Object> paramMap);											// 급식사업부 -> 운영관리 -> 예산관리 저장
	int BudgetNoteCarryOver(Map<String, Object> paramMap);										// 전달 비고 → 당월 이월 (스케줄러/수동)
	void SuppliesBudgetSave(Map<String, Object> paramMap);										// 소모품 예산 누계 저장 프로시저 (저장 화면에서 소모품 저장 시 호출)
	List<Map<String, Object>> BudgetStandardList(Map<String, Object> paramMap); 				// 급식사업부 -> 운영관리 -> 예산관리(예산기준) 조회
	List<Map<String, Object>> MealsNumberList(Map<String, Object> paramMap); 					// 급식사업부 -> 운영관리 -> 예산관리(배식횟수) 조회
	List<Map<String, Object>> PersonCostBudgetList(Map<String, Object> paramMap); 				// 급식사업부 -> 운영관리 -> 예산관리(인건비, 매출대비 45% 이상) 조회
	List<Map<String, Object>> PersonCostBudgetProjectionList(Map<String, Object> paramMap); 	// 급식사업부 -> 운영관리 -> 인건비 예산 현황 및 예상 계산 조회
	int PersonCostBudgetNoteSave(Map<String, Object> paramMap);									// 급식사업부 -> 운영관리 -> 인건비 예산 현황 비고 저장
	List<Map<String, Object>> AnnualLeaveList(Map<String, Object> paramMap); 					// 급식사업부 -> 운영관리 -> 현장관리 -> 근태관리 -> 연차 정보 조회
	int AnnualLeaveDelete(Map<String, Object> paramMap); 										// 급식사업부 -> 운영관리 -> 현장관리 -> 근태관리 -> 연차 항목 삭제
	int AnnualLeaveDeleteProcedureRecords(Map<String, Object> paramMap); 						// 급식사업부 -> 운영관리 -> 현장관리 -> 근태관리 -> 프로시저 생성 연차 레코드 일괄 삭제
	int AnnualLeaveSave(Map<String, Object> paramMap); 											// 급식사업부 -> 운영관리 -> 현장관리 -> 근태관리 -> 연차 항목 저장(INSERT/UPDATE)
	int AnnualLeaveLedgerYnSave(Map<String, Object> paramMap); 									// 급식사업부 -> 운영관리 -> 현장관리 -> 근태관리 -> 연차부여여부 저장
	List<Map<String, Object>> OverTimeList(Map<String, Object> paramMap); 						// 급식사업부 -> 운영관리 -> 현장관리 -> 근태관리 -> 초과근무 조회
	int OverTimeDelete(Map<String, Object> paramMap); 											// 급식사업부 -> 운영관리 -> 현장관리 -> 근태관리 -> 시간외근무 항목 삭제
	List<Map<String, Object>> AccountRecordStandardList(Map<String, Object> paramMap);			// 운영 -> 긴급인력 -> 업장별 요일 인력 기준 조회
	int AccountRecordStandardSave(Map<String, Object> paramMap);								// 운영 -> 긴급인력 -> 업장별 요일 인력 기준 저장
	List<Map<String, Object>> TallySheetPointList(Map<String, Object> paramMap);				// 집계표 -> 셀 포인트 조회
	int TallySheetPointSave(Map<String, Object> paramMap);										// 집계표 -> 셀 포인트 저장
	List<Map<String, Object>> TallySheetUseList(Map<String, Object> paramMap);					// 집계표 -> type 입력가능여부 조회
	int TallySheetUseSave(Map<String, Object> paramMap);										// 집계표 -> type 입력가능여부 저장
	List<Map<String, Object>> TallySheetOtherHideList(Map<String, Object> paramMap);			// 집계표 -> 0원 기타 항목 숨김 여부 조회
	int TallySheetOtherHideSave(Map<String, Object> paramMap);									// 집계표 -> 0원 기타 항목 숨김 여부 저장
	List<Map<String, Object>> SidoList(Map<String, Object> paramMap);							// 긴급인력관리 -> 근무가능지역 관리 -> 시도 조회
	List<Map<String, Object>> SigunguList(Map<String, Object> paramMap);						// 긴급인력관리 -> 근무가능지역 관리 -> 시군구 조회
	List<Map<String, Object>> EupmyeondongList(Map<String, Object> paramMap);					// 긴급인력관리 -> 근무가능지역 관리 -> 읍면동 조회
	List<Map<String, Object>> RootList(Map<String, Object> paramMap);							// 긴급인력관리 -> 근무가능지역 관리 -> 권역루트 조회
	int RootSave(Map<String, Object> paramMap);													// 긴급인력관리 -> 근무가능지역 관리 -> 권역루트 저장
	List<Map<String, Object>> RecordSituationList(Map<String, Object> paramMap);				// 긴급인력관리 -> 현재 출근부 현황 조회
	List<Map<String, Object>> RecordStandardList(Map<String, Object> paramMap);					// 긴급인력관리 -> 필수인력 조회
	List<Map<String, Object>> FieldPersonMasterList(Map<String, Object> paramMap);				// 긴급인력관리 -> 인력정보 조회
	List<Map<String, Object>> PersonToRootList(Map<String, Object> paramMap);					// 긴급인력관리 -> 인력, 루트 매핑 조회
	List<Map<String, Object>> EmergencyPersonList(Map<String, Object> paramMap);				// 긴급인력관리 -> 긴급인력 조회
	int PersonToRootSave(Map<String, Object> paramMap);											// 긴급인력관리 -> 인력, 근무가능지역 매핑 저장
	int FieldPersonSave(Map<String, Object> paramMap);											// 긴급인력관리 -> 인력정보 저장
	int EmergencyPersonEmployment(Map<String, Object> paramMap);								// 긴급인력관리 -> 긴급인력 채용정보 저장
	int SaveCallHistory(Map<String, Object> paramMap);											// 긴급인력관리 -> 연락 이력 저장
	int HolidaySave(Map<String, Object> paramMap);												// 공공데이터 공휴일 정보 저장
	List<Map<String, Object>> HolidayList(Map<String, Object> paramMap);						// 공휴일 목록 조회

	// ===== 급식사업부 -> 운영관리 -> 메뉴/레시피 관리 (메뉴 마스터) =====
	List<Map<String, Object>> MenuList(Map<String, Object> paramMap);							// 메뉴 관리 -> 메뉴 목록 조회 (page/pageSize 있으면 해당 페이지만)
	int MenuListCount(Map<String, Object> paramMap);											// 메뉴 관리 -> 메뉴 목록 전체 건수 (페이지네이션용)
	Map<String, Object> MenuOne(Map<String, Object> paramMap);									// 메뉴 관리 -> 메뉴 단건 조회
	String NewMenuId();																			// 메뉴 관리 -> 신규 menu_id 채번
	int MenuUpsert(Map<String, Object> paramMap);												// 메뉴 관리 -> 메뉴 신규 등록/수정(upsert)
	int MenuDelete(Map<String, Object> paramMap);												// 메뉴 관리 -> 메뉴 논리삭제(del_yn=Y)

	// ===== 급식사업부 -> 운영관리 -> 메뉴/레시피 관리 (표준 레시피 정보) =====
	Map<String, Object> RecipeInfoByMenuId(Map<String, Object> paramMap);						// 레시피 관리 -> menu_id 기준 레시피 정보 조회
	int RecipeInfoInsert(Map<String, Object> paramMap);											// 레시피 관리 -> 레시피 정보(빈 레코드 포함) 신규 등록
	int RecipeInfoUpdate(Map<String, Object> paramMap);											// 레시피 관리 -> 레시피 정보 수정

	// ===== 급식사업부 -> 운영관리 -> 메뉴/레시피 관리 (레시피 식재료 상세) =====
	List<Map<String, Object>> RecipeDetailListByMenuId(Map<String, Object> paramMap);			// 메뉴/레시피 관리 -> menu_id 기준 식재료 상세 목록 조회
	int RecipeDetailUpsert(Map<String, Object> paramMap);										// 메뉴/레시피 관리 -> 식재료 상세 행 신규 등록/수정(upsert)
	int RecipeDetailDelete(Map<String, Object> paramMap);										// 메뉴/레시피 관리 -> 식재료 상세 행 삭제

	// ===== 급식사업부 -> 운영관리 -> 메뉴/레시피 관리 (표준 식재료 마스터) =====
	List<Map<String, Object>> IngredientList(Map<String, Object> paramMap);					// 식재료 관리 -> 식재료 목록 조회 (page/pageSize 있으면 해당 페이지만)
	int IngredientListCount(Map<String, Object> paramMap);										// 식재료 관리 -> 식재료 목록 전체 건수 (페이지네이션용)
	List<Map<String, Object>> IngredientSearchList(Map<String, Object> paramMap);				// 식재료 자동완성 검색
	Map<String, Object> IngredientOne(Map<String, Object> paramMap);							// 식재료 단건 조회
	Map<String, Object> IngredientByName(Map<String, Object> paramMap);						// 식재료 표준명 완전일치 단건 조회(중복 등록 방지용)
	String NewIngredientId();																	// 식재료 관리 -> 신규 ingredient_id 채번
	int IngredientInsert(Map<String, Object> paramMap);											// 식재료 즉석 등록
	int IngredientUpdate(Map<String, Object> paramMap);											// 식재료 상세정보 수정
	int IngredientDelete(Map<String, Object> paramMap);											// 식재료 관리 -> 식재료 삭제

	// ===== 급식사업부 -> 운영관리 -> 메뉴/레시피 관리 (레시피 영상 - 유튜브 링크) =====
	List<Map<String, Object>> RecipeVideoListByMenuId(Map<String, Object> paramMap);			// menu_id 기준 영상 목록 조회
	int RecipeVideoInsert(Map<String, Object> paramMap);											// 영상 신규 등록
	int RecipeVideoUpdate(Map<String, Object> paramMap);											// 영상 수정
	int RecipeVideoDelete(Map<String, Object> paramMap);											// 영상 삭제

	// ===== 급식사업부 -> 운영관리 -> 메뉴/레시피 관리 (레시피 이미지) =====
	List<Map<String, Object>> RecipeImageListByMenuId(Map<String, Object> paramMap);			// menu_id 기준 이미지 목록 조회
	int RecipeImageInsert(Map<String, Object> paramMap);											// 이미지 메타정보 등록
	int RecipeImageSetPrimary(Map<String, Object> paramMap);										// 대표 이미지 지정
	int RecipeImageDelete(Map<String, Object> paramMap);											// 이미지 삭제

    // 기존 인력 순번에 연결된 인력 식별자를 조회합니다.
    String DispatchMemberIdByIdx(Map<String, Object> row);
    // 같은 인력의 동시 파출 등록을 순차 처리하도록 잠급니다.
    String DispatchPersonLock(Map<String, Object> row);
    // 공고사본을 등록 순서대로 조회합니다.
    List<Map<String, Object>> RecruitmentPostList(Map<String, Object> params);
    // 공고사본과 플랫폼별 게시 여부(0/1)를 신규 등록합니다.
    int RecruitmentPostInsert(Map<String, Object> row);
    // 선택한 공고사본의 모집 조건·일정·플랫폼별 게시 여부를 수정합니다.
    int RecruitmentPostUpdate(Map<String, Object> row);
    // 파출업체의 연락처와 공급 조건을 조회합니다.
    List<Map<String, Object>> DispatchAgencyList(Map<String, Object> params);
    // 파출업체의 기본 정보를 신규 등록합니다.
    int DispatchAgencyInsert(Map<String, Object> row);
    // 파출업체 연락처와 인력 공급 조건을 수정합니다.
    int DispatchAgencyUpdate(Map<String, Object> row);
    // 파출업체 안 쓰는 사유(폐업·전화안받음 등)를 저장하거나 비웁니다.
    int DispatchAgencyUnusedReasonUpdate(Map<String, Object> row);
    // 인력 마스터와 파출명부의 인력을 통합 조회합니다.
    List<Map<String, Object>> DispatchPeopleList(Map<String, Object> params);
    // 인력관리 시트 날짜별 행에 쓰는 동일인별 실제 파출 근무일 전체를 조회합니다.
    List<Map<String, Object>> DispatchPeopleWorkDays();
    // 인력의 업장별 명부 등록과 근무 이력을 조회합니다.
    List<Map<String, Object>> DispatchPersonHistory(Map<String, Object> params);
    // 인력 식별자로 등록 정보를 조회합니다.
    Map<String, Object> DispatchPersonDetail(Map<String, Object> params);
    // 인력의 최근 파출명부에서 연락처·주민번호·계좌번호를 조회합니다.
    Map<String, Object> DispatchPersonStoredIdentity(Map<String, Object> params);
    List<Map<String, Object>> DispatchRecentPeople(Map<String, Object> params);					// 출근부 파출등록: 이 업장 최근 3달 출근 인력
    // 기존 식별자를 유지하며 인력 마스터를 저장합니다.
    int DispatchPersonSave(Map<String, Object> row);
    // 인력관리 행삭제 시 인력 마스터에 삭제 표시를 남깁니다.
    int DispatchPersonDelete(Map<String, Object> row);
    // 동일 업장과 연월에 이미 등록된 파출 인력을 조회합니다.
    Map<String, Object> DispatchRegistrationExisting(Map<String, Object> row);
}
