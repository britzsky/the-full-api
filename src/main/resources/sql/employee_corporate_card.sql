-- 회계 > 직원 법인카드 탭에서 쓰는 테이블
-- 본사 회계팀이 직원에게 지급한 법인카드와 그 사용내역을 거래처·집계표와 별도로 관리합니다.
-- 백엔드 배포 전에 먼저 실행해야 합니다. (테이블이 없으면 직원 법인카드 탭 조회·저장이 실패)

-- 직원에게 지급한 법인카드 목록 (카드마다 소지 직원 1명)
CREATE TABLE tb_employee_corporate_card (
  idx            INT          NOT NULL AUTO_INCREMENT COMMENT '카드 번호',
  card_brand     VARCHAR(50)  NULL COMMENT '카드사',
  card_no        VARCHAR(50)  NOT NULL COMMENT '카드번호',
  holder_user_id VARCHAR(50)  NULL COMMENT '카드 소지 직원 아이디 (tb_user.user_id)',
  del_yn         CHAR(1)      NOT NULL DEFAULT 'N' COMMENT '사용 중지 여부 (Y: 중지, N: 사용)',
  user_id        VARCHAR(50)  NULL COMMENT '마지막으로 저장한 사용자 아이디',
  reg_dt         DATETIME     NOT NULL COMMENT '처음 등록한 일시',
  update_dt      DATETIME     NOT NULL COMMENT '마지막으로 저장한 일시',
  PRIMARY KEY (idx)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3 COMMENT='직원 법인카드 목록';

-- 직원 법인카드 사용내역 (팀은 저장할 때 카드 소지 직원의 부서로 정해짐)
CREATE TABLE tb_employee_corporate_card_payment (
  sale_id        VARCHAR(50)  NOT NULL COMMENT '사용내역 번호 (서버에서 생성)',
  card_idx       INT          NOT NULL COMMENT '사용한 카드 번호 (tb_employee_corporate_card.idx)',
  holder_user_id VARCHAR(50)  NULL COMMENT '저장 당시 카드 소지 직원 아이디',
  department     INT          NULL COMMENT '저장 당시 카드 소지 직원의 부서 코드 (tb_user.department), 팀 필터 기준',
  payment_dt     DATE         NOT NULL COMMENT '결제일자',
  use_name       VARCHAR(200) NULL COMMENT '사용처',
  total          INT          NOT NULL DEFAULT 0 COMMENT '결제 합계금액',
  note           VARCHAR(500) NULL COMMENT '비고 (사용 목적 등)',
  receipt_image  VARCHAR(500) NULL COMMENT '영수증 파일 경로',
  del_yn         CHAR(1)      NOT NULL DEFAULT 'N' COMMENT '삭제 여부 (Y: 삭제, N: 사용)',
  user_id        VARCHAR(50)  NULL COMMENT '마지막으로 저장한 사용자 아이디',
  reg_dt         DATETIME     NOT NULL COMMENT '처음 등록한 일시',
  update_dt      DATETIME     NOT NULL COMMENT '마지막으로 저장한 일시',
  PRIMARY KEY (sale_id),
  KEY idx_employee_corp_card_payment_month (payment_dt, department)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3 COMMENT='직원 법인카드 사용내역';
