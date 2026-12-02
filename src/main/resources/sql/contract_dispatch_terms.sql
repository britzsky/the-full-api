-- 파출 계약서의 연락처·임금 지급 방식 등 전용 입력값을 계약서에 보관합니다.
ALTER TABLE tb_account_contract ADD COLUMN dispatch_terms JSON NULL;

-- 파출 조항을 저장할 행을 생성합니다. 첫 수정 전에는 서버의 기본 조항을 사용합니다.
INSERT INTO tb_contract_template (cor_type, clauses, mod_user_id, mod_dt)
SELECT 3, '[]', '', CONVERT_TZ(NOW(), '+00:00', '+09:00')
WHERE NOT EXISTS (SELECT 1 FROM tb_contract_template WHERE cor_type = 3);
