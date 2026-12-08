-- 본사 > 본사 관리 > 공유물 예약 탭에서 쓰는 테이블
-- 공유물 예약 테이블이 없는 환경에서 백엔드 배포 전에 실행합니다.
-- 기존 예약 테이블이 있는 환경에서는 headoffice_vehicle_drive_log_migration.sql을 사용합니다.

-- 공유물 관리 모달에서 고치는 회의실·휴게실 목록 (법인차량은 tb_thefull_car_list를 그대로 사용)
CREATE TABLE tb_headoffice_shared_resource (
  resource_id   INT          NOT NULL AUTO_INCREMENT COMMENT '공유물 번호',
  resource_type VARCHAR(10)  NOT NULL COMMENT '공유물 분류(ROOM: 회의실, REST: 휴게실)',
  resource_name VARCHAR(50)  NOT NULL COMMENT '공유물 이름',
  sort_no       INT          NOT NULL DEFAULT 0 COMMENT '화면 표시 순서 (작을수록 위)',
  del_yn        CHAR(1)      NOT NULL DEFAULT 'N' COMMENT '삭제 여부 (Y: 삭제, N: 사용)',
  reg_user_id   VARCHAR(50)  NULL COMMENT '사용자 아이디',
  reg_dt        DATETIME     NOT NULL COMMENT '등록일시',
  update_dt     DATETIME     NOT NULL COMMENT '저장일시',
  PRIMARY KEY (resource_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3 COMMENT='본사 공유물 예약 대상 회의실·휴게실';

-- 현재 사용 중인 회의실·휴게실 기본 목록
INSERT INTO tb_headoffice_shared_resource (resource_type, resource_name, sort_no, del_yn, reg_dt, update_dt) VALUES
  ('ROOM', '대회의실',  1, 'N', CONVERT_TZ(NOW(), '+00:00', '+09:00'), CONVERT_TZ(NOW(), '+00:00', '+09:00')),
  ('ROOM', '소회의실A', 2, 'N', CONVERT_TZ(NOW(), '+00:00', '+09:00'), CONVERT_TZ(NOW(), '+00:00', '+09:00')),
  ('ROOM', '소회의실B', 3, 'N', CONVERT_TZ(NOW(), '+00:00', '+09:00'), CONVERT_TZ(NOW(), '+00:00', '+09:00')),
  ('REST', '휴게실',    4, 'N', CONVERT_TZ(NOW(), '+00:00', '+09:00'), CONVERT_TZ(NOW(), '+00:00', '+09:00'));

CREATE TABLE tb_headoffice_shared_reservation (
  reservation_id INT           NOT NULL AUTO_INCREMENT COMMENT '예약 번호',
  resource_type  VARCHAR(10)   NOT NULL COMMENT '공유물 분류 (ROOM: 회의실, CAR: 법인차량, REST: 휴게실)',
  resource_key   VARCHAR(50)   NOT NULL COMMENT '공유물 키 (회의실·휴게실은 tb_headoffice_shared_resource.resource_id, 차량은 tb_thefull_car_list.car_number)',
  title          VARCHAR(200)  NOT NULL COMMENT '예약 제목',
  start_dt       DATETIME      NOT NULL COMMENT '사용 시작 일시',
  end_dt         DATETIME      NOT NULL COMMENT '사용 종료 일시',
  user_name      VARCHAR(100)  NOT NULL COMMENT '실제 사용자 이름 (대리 예약이면 신청자와 다름)',
  people_cnt     INT           NULL COMMENT '사용 예상 인원',
  content        VARCHAR(2000) NULL COMMENT '예약 내용',
  reg_user_id    VARCHAR(50)   NOT NULL COMMENT '신청자 아이디 (수정·삭제 권한 기준)',
  reg_user_name  VARCHAR(100)  NULL COMMENT '신청자 이름',
  del_yn         CHAR(1)       NOT NULL DEFAULT 'N' COMMENT '삭제 여부 (Y: 삭제, N: 사용)',
  reg_dt         DATETIME      NOT NULL COMMENT '처음 등록한 일시',
  update_dt      DATETIME      NOT NULL COMMENT '마지막으로 저장한 일시',
  PRIMARY KEY (reservation_id),
  KEY idx_shared_reservation_resource (resource_type, resource_key, start_dt),
  KEY idx_shared_reservation_start (start_dt)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3 COMMENT='본사 공유물 예약';

-- 차량 예약 한 건에 연결되는 운행일지
CREATE TABLE tb_headoffice_vehicle_drive_log (
  reservation_id INT           NOT NULL COMMENT '법인차량 예약 번호',
  before_km      INT           NULL COMMENT '주행 전 계기판 거리(km)',
  after_km       INT           NOT NULL COMMENT '주행 후 계기판 거리(km)',
  visit_place    VARCHAR(200)  NULL COMMENT '방문지',
  commute_km     INT           NULL COMMENT '출퇴근용 거리(km)',
  business_km    INT           NULL COMMENT '일반 업무용 거리(km)',
  fuel_cost      INT           NULL COMMENT '유류비(원)',
  toll_cost      INT           NULL COMMENT '통행료(원)',
  etc_cost       INT           NULL COMMENT '기타 비용(원)',
  purpose        VARCHAR(500)  NULL COMMENT '용무',
  passenger      VARCHAR(200)  NULL COMMENT '동승자',
  note           VARCHAR(500)  NULL COMMENT '비고',
  before_image   VARCHAR(500)  NULL COMMENT '주행 전 계기판 사진 경로',
  after_image    VARCHAR(500)  NULL COMMENT '주행 후 계기판 사진 경로',
  PRIMARY KEY (reservation_id),
  CONSTRAINT fk_headoffice_vehicle_drive_log_reservation
    FOREIGN KEY (reservation_id) REFERENCES tb_headoffice_shared_reservation (reservation_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3 COMMENT='본사 법인차량 운행일지';
