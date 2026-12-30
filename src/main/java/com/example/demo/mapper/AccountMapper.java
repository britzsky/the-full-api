package com.example.demo.mapper;

import java.util.List;
import java.util.Map;

import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AccountMapper {
	
	String NowDateKey();
	List<Map<String, Object>> AccountList(Map<String, Object> paramMap);								// 거래처 목록
	List<Map<String, Object>> AccountListV2(Map<String, Object> paramMap);								// 거래처 목록
	List<Map<String, Object>> AccountDirectList();														// 신사업 -> 직영점 목록
	List<Map<String, Object>> AccountMemberList();														// 직원 목록
	List<Map<String, Object>> AccountUtilMemberList(Map<String, Object> paramMap);						// 직원관리 -> 유틸직원 조회(position_type: 6=유틸, 7=통합, 미지정시 전체)
	List<Map<String, Object>> AccountUtilRecordAccountNameList();										// 출근부 -> 유틸 출근부 -> 관리표 등록 거래처명 참고 목록
	List<Map<String, Object>> AccountUtilMappingList(Map<String, Object> paramMap);						// 직원관리 -> 유틸 직원 매핑정보 조회
	int AccountUtilMemberMappingSave(Map<String, Object> paramMap);										// 직원관리 -> 유틸 직원 매핑정보 저장
	List<Map<String, Object>> AccountTallySheetList(Map<String, Object> paramMap);						// 거래처 -> 집계표
	int AccountSave(Map<String, Object> paramMap);														// 거래처 -> 집계표 저장(예정)
	List<Map<String, Object>> AccountRecordDispatchList(Map<String, Object> paramMap); 					// 출근부 -> 파출정보
	List<Map<String, Object>> AccountDispatchMemberHistoryList(Map<String, Object> paramMap); 			// 출근부 -> 파출등록 이력 인원 조회
	List<Map<String, Object>> AccountRecordMemberList(Map<String, Object> paramMap); 					// 출근부 -> 직원정보
	List<Map<String, Object>> AccountRecordSheetList(Map<String, Object> paramMap); 					// 출근부 -> 출근현황
	int AccountUtilRecordSave(Map<String, Object> paramMap);											// 출근부 -> 유틸 출근부 -> 엑셀 업로드 등록(upsert)
	int AccountUtilRecordDeleteByMonth(Map<String, Object> paramMap);									// 출근부 -> 유틸 출근부 -> 엑셀 재업로드 시 기존 배정 삭제(연/월/직원 단위)
	List<Map<String, Object>> AccountIntegrationHomeRecordMonthList(Map<String, Object> paramMap);		// 출근부 -> 통합 출근부 -> tb_account_record 기준, 특정 직원의 해당 연/월 재택근무(20) 등록된 거래처 확인용 조회
	int AccountRecordType20DeleteByMonth(Map<String, Object> paramMap);								// 출근부 -> 통합 출근부 -> 재등록 시 기존 재택근무(type=20)만 삭제(연/월/직원 단위, 다른 근무기록 유지)
	List<Map<String, Object>> AccountMemberRecordTime(Map<String, Object> paramMap);					// 출근부 -> 출근현황 출퇴근 시간 조회
	int AccountMemberRecordSave(Map<String, Object> paramMap);											// 출근부 -> 상용출근 정보 저장
	int AccountMemberRecRecordSave(Map<String, Object> paramMap);										// 출근부 -> 채용현황 출근 정보 저장
	int AccountDispatchRecordSave(Map<String, Object> paramMap);										// 출근부 -> 파출출근 정보 저장
	int AccountDispatchMemberSave(Map<String, Object> paramMap);										// 출근부 -> 파출직원 정보 저장
	int DispatchPersonMasterSync(Map<String, Object> paramMap);										// 출근부 -> 파출직원 사람 정보를 인력 마스터에 저장
	int DispatchRosterSyncFromMaster(Map<String, Object> paramMap);									// 인력 마스터 사람 정보를 기준 연월 이후 파출명부에 반영
	int AccountRecordHistorySave(Map<String, Object> paramMap);										// 출근부 -> 저장 시 변경이력(누가/무엇으로) 기록
	List<Map<String, Object>> AccountPropertiesList(Map<String, Object> paramMap); 						// 거래처 -> 기물리스트
	List<Map<String, Object>> AccountInfoList(Map<String, Object> paramMap); 							// 거래처 -> 거래처 상세
	List<Map<String, Object>> AccountInfoList_2(Map<String, Object> paramMap); 							// 거래처 -> 거래처 상세
	List<Map<String, Object>> AccountInfoList_3(Map<String, Object> paramMap); 							// 거래처 -> 거래처 상세
	List<Map<String, Object>> AccountInfoList_4(Map<String, Object> paramMap); 							// 거래처 -> 거래처 상세
	List<Map<String, Object>> AccountInfoList_5(Map<String, Object> paramMap); 							// 거래처 -> 거래처 상세
	int AccountInfoSave(Map<String, Object> paramMap);													// 거래처 -> 거래처 상세 저장
	int AccountCoordinateSave(Map<String, Object> paramMap);											// 거래처 -> 거래처 주소 좌표 저장
	int AccountDietPriceHistorySave(Map<String, Object> paramMap);										// 거래처 -> 거래처 상세 -> 식단가 변경내역 저장
	List<Map<String, Object>>AccountDietPriceHistoryList(Map<String, Object> paramMap);					// 거래처 -> 거래처 상세 -> 식단가 변경내역 조회
	List<Map<String, Object>> AccountDietPriceYearList(Map<String, Object> paramMap);					// 거래처 -> 거래처 상세 -> 연도별 식단가 최신값 조회
	int AccountDietPriceYearSave(Map<String, Object> paramMap);											// 거래처 -> 거래처 상세 -> 연도별 식단가 이력 저장
	int AccountDietPriceYearPrevSnapshot(Map<String, Object> paramMap);									// 거래처 -> 거래처 상세 -> 전년도 이력이 없으면 현재값을 전년도 이력으로 보존
	int AccountUpfrontHistorySave(Map<String, Object> paramMap);										// 거래처 -> 초기투자비용 변경이력 저장
	List<Map<String, Object>> AccountUpfrontHistoryList(Map<String, Object> paramMap);					// 거래처 -> 초기투자비용 현재값 조회
	List<Map<String, Object>> AccountBusinessImgList(Map<String, Object> paramMap); 					// 거래처 -> 거래처 상세 이미지 조회
	int insertOrUpdateFile(Map<String, Object> paramMap); 												// 거래처 -> 거래처 상세 이미지 업로드
	List<Map<String, Object>> AccountDeadlineBalanceList(Map<String, Object> paramMap); 				// 회계 -> 매출마감/미수잔액 조회
	List<Map<String, Object>> AccountDepositHistoryList(Map<String, Object> paramMap); 					// 회계 -> 매출마감/미수잔액 입금내역 조회
	List<Map<String, Object>> AccountDeadlineBalanceListBulk(Map<String, Object> paramMap);				// 회계 -> 미납 품목 전용 마감잔액 범위 조회
	List<Map<String, Object>> AccountDepositHistoryListBulk(Map<String, Object> paramMap);				// 회계 -> 미납 품목 전용 입금내역 범위 조회
	int AccountDeadlineBalanceSave(Map<String, Object> paramMap);										// 회계 -> 매출마감/미수잔액 저장
	int AccountBalancePriceSave(Map<String, Object> paramMap);											// 회계 -> 매출마감/미수잔액 총 미수금액 저장
	int AccountDepositHistorySave(Map<String, Object> paramMap);										// 회계 -> 매출마감/미수잔액 입금내역 저장
	int AccountDepositHistoryUpdate(Map<String, Object> paramMap);										// 회계 -> 매출마감/미수잔액 입금내역 수정(입금일자, 비고)
	int AccountDeadlineBalanceIntegrityCost(Map<String, Object> paramMap);								// 회계 -> 매출마감/미수잔액 월 보전금액 조회
	List<Map<String, Object>> AccountDaycareMappingList();												// 요양원 ↔ 주간보호 매핑 목록 조회
	List<Map<String, Object>> AccountDeadlineDifferencePriceSearch(Map<String, Object> paramMap); 		// 회계 -> 타입별 차액 조회
	int AccountDeadlineFilesSave(Map<String, Object> paramMap);											// 회계 -> 마감자료 저장
	List<Map<String, Object>> AccountDeadlineFilesList(Map<String, Object> paramMap); 					// 회계 -> 마감자료 조회
	int AccountIssueSave(Map<String, Object> paramMap);													// 운영,회계 -> 거래처 이슈 저장
	List<Map<String, Object>> AccountIssueList(Map<String, Object> paramMap);							// 운영,회계 -> 거래처 이슈 조회
	List<Map<String, Object>> AccountCommunicationMappingList(Map<String, Object> paramMap);			// 운영,영업 -> 구분 조회
	int AccountCommunicationMappingSave(Map<String, Object> paramMap);									// 운영,영업 -> 구분 저장
	int AccountCommunicationMappingDelete(Map<String, Object> paramMap);								// 운영,영업 -> 구분 삭제
	List<Map<String, Object>> AccountCommunicationList(Map<String, Object> paramMap);					// 운영,영업 -> 마감이슈, 고객사이슈 조회
	int AccountCommunicationInsert(Map<String, Object> paramMap);										// 운영,영업 -> 마감이슈, 고객사이슈 저장
	int AccountCommunicationUpdate(Map<String, Object> paramMap);										// 운영,영업 -> 마감이슈, 고객사이슈 업데이트
	// 배치성 데이터
	List<Map<String, Object>> BatchForPayBack(Map<String, Object> paramMap); 							// 본사 -> 관리표 -> 손익표 (판장금)
	int AccountAnnualLeaveLedgerDelete(Map<String, Object> paramMap);									// 출근부 -> 연차관리 기존 데이터 삭제
	int AccountAnnualLeaveLedgerSave(Map<String, Object> paramMap);										// 출근부 -> 연차관리 저장
	int AccountOverTimeLedgerDelete(Map<String, Object> paramMap);										// 출근부 -> 초과관리 기존 데이터 삭제
	int AccountOverTimeLedgerSave(Map<String, Object> paramMap);										// 출근부 -> 초과관리 저장
	int AccountMemberRecordBulkSave(Map<String, Object> paramMap);										// 출근부 -> 상용 출근 기록 일괄 저장 (rows)
	int AccountMemberRecRecordBulkSave(Map<String, Object> paramMap);									// 출근부 -> 채용예정 출근 기록 일괄 저장 (rows)
	int AccountDispatchRecordBulkSave(Map<String, Object> paramMap);									// 출근부 -> 파출 출근 기록 일괄 저장 (rows)
	int AccountRecordHistoryBulkSave(Map<String, Object> paramMap);										// 출근부 -> 변경이력 일괄 기록 (rows)
	int AccountAnnualLeaveLedgerBulkDelete(Map<String, Object> paramMap);								// 출근부 -> 연차대장 직원+일자별 일괄 삭제 (rows)
	int AccountOverTimeLedgerBulkDelete(Map<String, Object> paramMap);									// 출근부 -> 초과대장 직원+일자별 일괄 삭제 (rows)
	int AccountAnnualLeaveLedgerBulkSave(Map<String, Object> paramMap);									// 출근부 -> 연차대장 일괄 등록 (rows)
	int AccountOverTimeLedgerBulkSave(Map<String, Object> paramMap);									// 출근부 -> 초과대장 일괄 등록 (rows)
	List<Map<String, Object>> AccountMappingList(String account_id); 									// 현장 -> 집계표 -> 영수증 매장 확인 조회
	String AccountIdByWelstorySoldTo(String soldTo);													// 회계 -> 웰스토리 account_id 조회
	String AccountIdByOurhomeBusiplcd(String busiplcd);												// 아워홈 사업장코드로 account_id 조회
	List<Map<String, Object>> OurhomeMappedAccountList();												// 아워홈 사업장코드가 매핑된 거래처 목록
	int PurchaseTallyDetailDeleteBySaleId(Map<String, Object> paramMap);								// 매입집계 상세 sale_id 단위 전체 삭제(아워홈 하루치 교체용)
	List<Integer> PurchaseDetailBudgetExcludedItemIds(Map<String, Object> paramMap);					// 예산미포함(Y) 품목 item_id 목록(재수집 시 Y 유지용)
	List<Map<String, Object>> PurchaseDetailItemTypeKeepList(Map<String, Object> paramMap);			// 회계가 바꾼 상품구분 원가 행 목록(재수집 시 상품구분 유지용)
	int SupplierApiLogSave(Map<String, Object> paramMap);												// 공급사 API 호출 전문 로그 저장(요청 전문·결과코드)
	Map<String, Object> WelstoryTokenSelect(String clientId);											// 웰스토리 client별 저장된 접근토큰 조회
	Map<String, Object> WelstoryTokenSelectForUpdate(String clientId);									// 웰스토리 접근토큰 재발급 전 행 잠금 조회
	int WelstoryTokenSave(Map<String, Object> paramMap);												// 웰스토리 접근토큰 저장(client별 1행 덮어쓰기)
	int AccountPurchaseSave(Map<String, Object> paramMap);												// 현장 -> 집계표 -> 매입집계 저장
	int AccountPurchaseDetailSave(Map<String, Object> paramMap);										// 현장 -> 집계표 -> 매입집계 상세 저장
	void AccountPurchaseTallyDelete(Map<String, Object> paramMap);										// 현장 -> 집계표 -> 매입집계 삭제
	int AccountPurchaseTallyDetailDelete(Map<String, Object> paramMap);									// 현장 -> 집계표 -> 매입집계 상세 삭제
	int AccountPurchaseHistorySave(Map<String, Object> paramMap);										// 회계 -> 매입마감 변경이력 저장
	Map<String, Object> AccountPurchaseTallyTotalBySaleId(Map<String, Object> paramMap);				// 회계 -> 매입마감 sale_id 기준 total/saleDate 조회
	Map<String, Object> AccountPurchaseTallyBySaleDateAndType(Map<String, Object> paramMap);			// 집계표 동기화 시 account_id+saleDate+type 기준 기존 row 조회
	int AccountPurchaseTallyTotalUpdate(Map<String, Object> paramMap);									// 집계표 동기화 시 기존 row total UPDATE

	// 매입 원가(_cost) 사본·이익률
	java.math.BigDecimal MarginRateGet(Map<String, Object> paramMap);									// 거래처·공급사·연월 이익률 조회
	Integer PurchaseMarginAccountTypeGet(Map<String, Object> paramMap);									// 매입 거래처 유형 조회
	List<Map<String, Object>> WelstoryCategoryMarginList(Map<String, Object> paramMap);					// 웰스토리 분류별 이익률 조회
	Map<String, Object> WelstorySaleDetailGet(Map<String, Object> paramMap);								// 회계 상세 수정 전 판가 금액 조회
	int WelstoryMarginDetailRatesSave(Map<String, Object> paramMap);										// 매입 상세별 적용 이익률 저장
	int WelstoryReservePurchaseSave(Map<String, Object> paramMap);										// 웰스토리 적립금 계산용 수집 원본 매출 저장
	int WelstoryCostMasterAmountsFromDetails(Map<String, Object> paramMap);								// 웰스토리 원가 마스터 합계 갱신
	List<Map<String, Object>> WelstoryDetailBackedPurchaseDates(Map<String, Object> paramMap);			// 원가를 집계표에서 역산하지 않는 웰스토리 상세 매입 일자 조회
	List<Map<String, Object>> MarginRateList(Map<String, Object> paramMap);								// 이익률 목록 조회
	int MarginRateSave(Map<String, Object> paramMap);													// 이익률 저장
	int CostMasterCopyFromMain(Map<String, Object> paramMap);											// 판가 master → 원가 master 복사
	int CostDetailsCopyFromMain(Map<String, Object> paramMap);											// 판가 detail 전체 → 원가 detail 복사
	int CostDetailCopyOneFromMain(Map<String, Object> paramMap);										// 판가 detail 1건 → 원가 detail 복사
	List<Integer> CostDetailMissingItemIds(Map<String, Object> paramMap);								// 원가 detail에 아직 없는 item_id 목록
	List<Integer> MainDetailIdsEqualToCost(Map<String, Object> paramMap);								// 판가 detail이 원가와 같은(미환산) item_id 목록
	Map<String, Object> CostMasterGet(Map<String, Object> paramMap);									// 원가 master 조회
	Map<String, Object> CostDetailGet(Map<String, Object> paramMap);									// 원가 detail 1건 조회
	int CostMasterDelete(Map<String, Object> paramMap);													// 원가 master 삭제
	int CostDetailDeleteBySaleId(Map<String, Object> paramMap);											// 원가 detail sale_id 단위 삭제
	int CostDetailDeleteOne(Map<String, Object> paramMap);												// 원가 detail 1건 삭제
	int CostAmountsFromSalePrice(Map<String, Object> paramMap);											// 판가로 저장된 원가 master 금액을 원가로 환산
	int MainMasterAmountsFromDetails(Map<String, Object> paramMap);										// 판가 master 금액을 판가 detail 합계로 맞춤
	int MainMasterAmountsUpdate(Map<String, Object> paramMap);											// 판가 master 금액 직접 갱신
	int MainDetailCount(Map<String, Object> paramMap);													// 판가 detail 수
	String AccountPurchaseReceiptImageBySaleId(Map<String, Object> paramMap);							// 현장 -> 매입집계 영수증 경로 조회
	Map<String, Object> AccountPurchaseReceiptImagesBySaleId(Map<String, Object> paramMap);				// 현장 -> 매입집계 영수증(1~3) 경로 조회
	List<Map<String, Object>> AccountPurchaseTallyList(Map<String, Object> paramMap); 					// 회계 -> 매입 -> 매입마감 조회
	List<Map<String, Object>> AccountPurchaseTallyForTallyTab(Map<String, Object> paramMap); 			// 회계 -> 매입집계(TallyTab) 조회
	List<Map<String, Object>> AccountPurchaseDetailList(Map<String, Object> paramMap); 					// 회계 -> 매입 -> 매입집계 조회
	List<Map<String, Object>> AccountPurchaseDetailList_tmp(Map<String, Object> paramMap); 				// 회계 -> 매입 -> 매입집계(임시) 조회
	List<Map<String, Object>> HeadOfficeCorporateCardList(Map<String, Object> paramMap); 				// 회계 -> 본사 법인카드 목록 조회
	List<Map<String, Object>> HeadOfficeCorporateCardPaymentList(Map<String, Object> paramMap); 		// 회계 -> 본사 법인카드 결제내역 조회
	List<Map<String, Object>> HeadOfficeCorporateCardPaymentListAll(Map<String, Object> paramMap); 		// 회계 -> 본사 법인카드 결제내역 전체 조회 (account_id 무관)
	List<Map<String, Object>> HeadOfficeCorporateCardPaymentDetailList(Map<String, Object> paramMap); 	// 회계 -> 본사 법인카드 결제 상세내역 조회
	void HeadOfficeCorporateCardPaymentDelete(Map<String, Object> paramMap);							// 회계 -> 본사 법인카드 결제내역 삭제
	int HeadOfficeCorporateCardPaymentDetailDelete(Map<String, Object> paramMap);						// 회계 -> 본사 법인카드 결제내역 상세 삭제
	int HeadOfficeCorporateCardSave(Map<String, Object> paramMap);										// 회계 -> 본사 법인카드 저장
	List<Map<String, Object>> EmployeeCorporateCardList(Map<String, Object> paramMap); 					// 회계 -> 직원 법인카드 목록 조회
	List<Map<String, Object>> EmployeeCorporateCardHolderList(Map<String, Object> paramMap); 			// 회계 -> 직원 법인카드 소지 직원 후보 조회
	int EmployeeCorporateCardSave(Map<String, Object> paramMap);										// 회계 -> 직원 법인카드 저장
	List<Map<String, Object>> EmployeeCorporateCardPaymentList(Map<String, Object> paramMap); 			// 회계 -> 직원 법인카드 사용내역 조회
	int EmployeeCorporateCardPaymentSave(Map<String, Object> paramMap);									// 회계 -> 직원 법인카드 사용내역 저장
	int EmployeeCorporateCardPaymentDelete(Map<String, Object> paramMap);								// 회계 -> 직원 법인카드 사용내역 삭제
	int HeadOfficeCorporateCardPaymentSave(Map<String, Object> paramMap);								// 회계 -> 본사 법인카드 결제내역 저장
	int HeadOfficeCorporateCardPaymentDetailLSave(Map<String, Object> paramMap);						// 회계 -> 본사 법인카드 상세내역 저장
	String HeadOfficeCorporateCardReceiptImageBySaleId(Map<String, Object> paramMap);					// 회계 -> 본사 법인카드 영수증 경로 조회
	String HeadOfficeCorporateCardPaymentDtBySaleId(Map<String, Object> paramMap);						// 회계 -> 본사 법인카드 sale_id 기준 기존 결제일자 조회
	List<Map<String, Object>> AccountCorporateCardList(Map<String, Object> paramMap); 					// 회계 -> 본사 법인카드 목록 조회
	List<Map<String, Object>> AccountCorporateCardPaymentList(Map<String, Object> paramMap); 			// 회계 -> 본사 법인카드 결제내역 조회
	List<Map<String, Object>> AccountCorporateCardPaymentListAll(Map<String, Object> paramMap); 		// 회계 -> 현장 법인카드 결제내역 전체 조회 (account_id 무관)
	List<Map<String, Object>> AccountCorporateCardPaymentDetailList(Map<String, Object> paramMap); 		// 회계 -> 본사 법인카드 결제 상세내역 조회
	int AccountCorporateCardSave(Map<String, Object> paramMap);											// 회계 -> 현장 법인카드 저장
	void AccountCorporateCardPaymentDelete(Map<String, Object> paramMap);								// 회계 -> 현장 법인카드 결제내역 삭제
	int AccountCorporateCardPaymentDetailDelete(Map<String, Object> paramMap);							// 회계 -> 현장 법인카드 결제내역 상세 삭제
	int AccountCorporateCardPaymentSave(Map<String, Object> paramMap);									// 회계 -> 현장 법인카드 결제내역 저장
	int AccountCorporateCardPaymentDetailLSave(Map<String, Object> paramMap);							// 회계 -> 현장 법인카드 상세내역 저장
	int AccountCorporateCardPaymentToPurchaseTallySave(Map<String, Object> paramMap);					// 회계 -> 현장 법인카드 결제내역을 매입집계(type=1000)로 동기화
	String AccountCorporateCardReceiptImageBySaleId(Map<String, Object> paramMap);						// 회계 -> 현장 법인카드 영수증 경로 조회
	void TallySheetCorporateCardPaymentSave(Map<String, Object> paramMap);								// 회계 -> 현장 법인카드 집계표 적용
	void TallySheetCorporateCardPaymentSaveV2(Map<String, Object> paramMap);							// 회계 -> 본사 법인카드 집계표 적용 (detail 기준)
	List<Map<String, Object>> AccountPurchaseTallyPaymentList(Map<String, Object> paramMap); 			// 집계표 -> 결제 리스트 조회
	void TallySheetPaymentSave(Map<String, Object> paramMap);											// 집계표 -> 집계표 적용
	int TallySheetPaymentDelete(Map<String, Object> paramMap);											// 집계표 -> 집계표 내역 삭제
	int AccountMemberRecordUpdateByOldKey(Map<String, Object> paramMap);								// 인사 -> 직원파출 매핑 수정 시 기존 출근기록 수정
	int AccountMemberDispatchMappingSave(Map<String, Object> paramMap);									// 인사 -> 직원파출 매핑 저장
	Map<String, Object> AccountMemberDispatchMappingOne(Map<String, Object> paramMap); 					// 인사 -> 직원파출 매핑 단건 조회
	List<Map<String, Object>> AccountMemberDispatchMappingList(Map<String, Object> paramMap); 			// 인사 -> 직원파출 매핑 조회
	int AccountDepositEmptyUse(Map<String, Object> paramMap);											// 영업 -> 매출 -> 매출마감/미수잔액 -> 입금내역 조회
	int AccountDepositHistoryRecalc(Map<String, Object> paramMap);										// 영업 -> 매출 -> 매출마감/미수잔액 -> 입금내역 수정					
	int AccountDeadlineMonthBalanceUpdate(Map<String, Object> paramMap);								// 회계 -> 매출마감/미수잔액 입금내역 저장시, 월미수금액 저장
	List<Map<String, Object>> AccountPersonPurchaseTallyList(Map<String, Object> paramMap); 			// 회계 -> 개인구매 관리 -> 개인구매 조회
	List<Map<String, Object>> AccountPersonPurchaseDetailList(Map<String, Object> paramMap); 			// 회계 -> 개인구매 관리 -> 개인구매 상세 조회
	List<Map<String, Object>> AccountPersonPurchaseTallyListAll(Map<String, Object> paramMap); 			// 회계 -> 개인구매 영수증 마감 자료 전체 조회 (account_id 무관)
	List<Map<String, Object>> TallyCompareSourceList(Map<String, Object> paramMap); 					// 회계 -> 집계표 비교용 화면 기준 일자별 금액 조회
	List<Map<String, Object>> AccountPurchaseTallyV2List(Map<String, Object> paramMap); 				// 회계 -> 매입(본사용) 조회
	int AccountPurchaseTallyV2Save(Map<String, Object> paramMap);										// 회계 -> 매입(본사용) 저장
	int AccountDispatchMemberDelete(Map<String, Object> paramMap);										// 긴급인력 파출 회원 정보 삭제
	int AccountDispatchRecordDelete(Map<String, Object> paramMap);										// 긴급인력 파출 출근기록 삭제
	int AccountPurchaseTallyV2Delete(Map<String, Object> paramMap);										// 회계 -> 매입집계 삭제
	Map<String, Object> MonthLockOverrideGet(Map<String, Object> paramMap);								// 회계 -> 월 마감 수정권한 조회
	int MonthLockOverrideSave(Map<String, Object> paramMap);											// 회계 -> 월 마감 수정권한 저장/수정
	List<Map<String, Object>> AccountRecordLockList(Map<String, Object> paramMap);						// 출근부 -> 기간 잠금 목록 조회
	int AccountRecordLockSave(Map<String, Object> paramMap);											// 출근부 -> 기간 잠금/해제 저장
	Map<String, Object> AccountRecordMonthLockCheck(Map<String, Object> paramMap);						// 출근부 -> 월 단위 일괄 등록 전 잠금 검사
	int AccountRecordMonthLockClear(Map<String, Object> paramMap);										// 출근부 -> 해당 연/월 월 잠금 전체 해제

	// 현장 -> 구입요청
	Map<String, Object> PurchaseRequestUserInfo(Map<String, Object> paramMap);							// 현장 -> 구입요청 -> 사용자 정보 조회 (거래처명 + 1차결재자)
	List<Map<String, Object>> PurchaseManagerList(Map<String, Object> paramMap);						// 현장 -> 구입 업장관리 -> 관리자 목록 (department=5, position=2,3)
	List<Map<String, Object>> PurchaseAccountList(Map<String, Object> paramMap);						// 현장 -> 구입 업장관리 -> 전체 거래처 목록
	List<Map<String, Object>> PurchaseManagerAccountMapList(Map<String, Object> paramMap);				// 현장 -> 구입 업장관리 -> 관리자별 매핑 거래처 목록
	int PurchaseManagerAccountMapDelete(Map<String, Object> paramMap);									// 현장 -> 구입 업장관리 -> 매핑 전체 삭제 (user_id 기준)
	int PurchaseManagerAccountMapSave(Map<String, Object> paramMap);									// 현장 -> 구입 업장관리 -> 매핑 단건 저장
	List<Map<String, Object>> PurchaseBuyerList(Map<String, Object> paramMap);							// 현장 -> 구입 업장관리 -> 구매 체크 담당자 후보(운영팀)와 지정 여부
	int PurchaseBuyerDelete(Map<String, Object> paramMap);												// 현장 -> 구입 업장관리 -> 구매 체크 담당자 전체 삭제
	int PurchaseBuyerSave(Map<String, Object> paramMap);												// 현장 -> 구입 업장관리 -> 구매 체크 담당자 단건 저장

	// 출, 퇴근 기록
	Map<String, Object> AccountCoordinateInfo(Map<String, Object> paramMap);							// 출, 퇴근 기록 -> 사업장 기준 좌표 조회
	List<Map<String, Object>> CommuteRegisteredAccountList(Map<String, Object> paramMap);				// 출, 퇴근 기록 -> 이름+뒷자리+기기토큰으로 승인된 근무지 목록 조회
	Map<String, Object> CommuteDeviceInfo(Map<String, Object> paramMap);									// 출, 퇴근 기록 -> 등록기기 정보 조회 (account_id + user_name 기준)
	int CommuteDeviceRequestInsert(Map<String, Object> paramMap);												// 출, 퇴근 기록 -> 등록기기 등록 요청 신규 생성
	int CommuteDeviceRequestUpdatePending(Map<String, Object> paramMap);										// 출, 퇴근 기록 -> 등록기기 변경 요청 갱신 (기존 행의 pending_* 갱신)
	int CommuteDeviceApprove(Map<String, Object> paramMap);													// 출, 퇴근 기록 -> 등록기기 요청 승인
	int CommuteDeviceReject(Map<String, Object> paramMap);														// 출, 퇴근 기록 -> 등록기기 요청 반려
	List<Map<String, Object>> CommuteDeviceRequestList(Map<String, Object> paramMap);					// 출, 퇴근 기록 -> 승인 대기중인 등록기기 요청 목록 (관리자용)
	List<Map<String, Object>> CommuteDeviceList(Map<String, Object> paramMap);							// 출, 퇴근 기록 -> 승인 완료된 등록기기(사람+기기) 전체 목록 (관리자용)
	int CommuteSave(Map<String, Object> paramMap);												// 출, 퇴근 기록 -> 출퇴근 기록 저장 (하루 1행, 출근/퇴근 각각 해당 컬럼만 upsert)
	Map<String, Object> CommuteLoginUserInfo(Map<String, Object> paramMap);						// 출, 퇴근 기록 -> 앱 로그인 사용자(본사/영양사) 확인용 사용자 정보 조회
	List<Map<String, Object>> SelectCommuteIdentitiesByDeviceToken(Map<String, Object> paramMap);		// 출, 퇴근 기록 -> 대리출근 방지: 오늘 이 기기로 이미 찍힌 다른 사람(user_name+phone_last4) 이력 조회
	Map<String, Object> CommuteTodayStatus(Map<String, Object> paramMap);							// 출, 퇴근 기록 -> 오늘자 출퇴근 진행상태 조회
	List<Map<String, Object>> CommuteRecordList(Map<String, Object> paramMap);					// 출, 퇴근 기록 -> 출퇴근 기록 목록 조회
	List<Map<String, Object>> CommuteMemberPhoneList(Map<String, Object> paramMap);				// 출, 퇴근 기록 -> 출근부 인원 휴대폰 뒷자리 조회
	Map<String, Object> CommuteAppVersionInfo(Map<String, Object> paramMap);							// 출퇴근 앱 -> 플랫폼별 최신 요구 버전 조회
	Map<String, Object> CommutePrivacyConsentStatus(Map<String, Object> paramMap);					// 출퇴근 앱 -> 사람(account_id+user_name+phone_last4) 기준 개인정보 수집 동의 여부 조회
	int CommutePrivacyConsentInsert(Map<String, Object> paramMap);									// 출퇴근 앱 -> 개인정보 수집 동의 신규 저장
	int CommutePrivacyConsentUpdate(Map<String, Object> paramMap);									// 출퇴근 앱 -> 개인정보 수집 동의 갱신
	Map<String, Object> SelectApprovedDeviceOwner(Map<String, Object> paramMap);						// 출, 퇴근 기록 -> 이 device_token이 이미 다른 사람에게 승인돼 있는지 조회 (대리출근 의심 탐지)
	Map<String, Object> SelectApprovedDeviceBySameName(Map<String, Object> paramMap);					// 출, 퇴근 기록 -> 같은 사람(account_id+user_name)이 이미 다른 phone_last4로 승인받은 행 조회 (이중 승인/동명이인 확인용)
	int ClearDeviceApproval(Map<String, Object> paramMap);												// 출, 퇴근 기록 -> 위에서 찾은 예전 행의 승인 해제 (이중 승인 정리)
	int InsertMemberDeviceConflictLog(Map<String, Object> paramMap);									// 출, 퇴근 기록 -> 기기 중복 사용(대리출근 의심) 이력 저장
}
