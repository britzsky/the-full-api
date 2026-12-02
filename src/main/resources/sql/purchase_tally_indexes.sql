-- =====================================================================
-- 매입·현장 법인카드 조회용 인덱스 정리 (2026-12-02)
-- 집계표 원가 보기(TallySheetList cost_yn=Y)와 집계표 비교 모달 조회 속도 개선용
-- 운영 확인 결과(2026-12-02):
--   tb_account_purchase_tally      : idx_purchase_tally_account_date(account_id, saleDate) 있음
--   tb_account_purchase_tally_cost : 같은 컬럼 인덱스 2개(idx_cost_account_saledate, idx_purchase_tally_account_date) 중복
--   tb_account_corporate_card_payment_list / _detail_list : 기본키만 있음
-- =====================================================================

-- ---------------------------------------------------------------------
-- [운영] 현장 법인카드 결제내역: 거래처·결제일 기준 조회용 (집계표 비교, 현장 법인카드 목록)
-- ---------------------------------------------------------------------
ALTER TABLE tb_account_corporate_card_payment_list
    ADD INDEX idx_accp_account_payment_sale (account_id, payment_dt, sale_id);

-- [운영] 현장 법인카드 상세: 결제 건(sale_id)별 상세 조회용 (기본키가 idx, sale_id 순서라 sale_id 단독 조회에 못 씀)
ALTER TABLE tb_account_corporate_card_payment_detail_list
    ADD INDEX idx_accp_detail_sale_id (sale_id);

-- [운영] 원가 매입 마스터의 중복 인덱스 제거 (idx_cost_account_saledate와 같은 컬럼)
ALTER TABLE tb_account_purchase_tally_cost
    DROP INDEX idx_purchase_tally_account_date;

-- ---------------------------------------------------------------------
-- [로컬 전용] 운영에만 있는 매입 마스터 인덱스를 로컬에 맞춤 (운영에는 이미 있으므로 실행하지 않음)
-- ---------------------------------------------------------------------
-- ALTER TABLE tb_account_purchase_tally
--     ADD INDEX idx_purchase_tally_account_date (account_id, saleDate);

-- 확인용: 인덱스 목록 조회
SELECT TABLE_NAME, INDEX_NAME,
       GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) AS cols
FROM information_schema.STATISTICS
WHERE TABLE_SCHEMA = DATABASE()
  AND (TABLE_NAME LIKE 'tb_account_purchase_tally%'
       OR TABLE_NAME LIKE '%corporate_card_payment%')
GROUP BY TABLE_NAME, INDEX_NAME
ORDER BY TABLE_NAME, INDEX_NAME;
