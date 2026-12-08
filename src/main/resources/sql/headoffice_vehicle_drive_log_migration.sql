-- 운행일지를 예약 테이블에 함께 저장하던 환경에서 백엔드 교체 직전에 실행합니다.
-- 옮기는 동안 기존 백엔드의 예약·운행일지 저장을 중지합니다.
CREATE TABLE IF NOT EXISTS tb_headoffice_vehicle_drive_log (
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

-- 주행 후 km가 저장된 차량 예약의 운행일지를 예약 번호로 복사하고, 기존 도착지를 방문지로 옮깁니다.
-- 다시 실행하면 이전에 옮긴 일지와 이후 수정 사항을 보존합니다.
INSERT INTO tb_headoffice_vehicle_drive_log (
    reservation_id, before_km, after_km, visit_place, commute_km, business_km,
    fuel_cost, toll_cost, etc_cost, purpose, passenger, note, before_image, after_image
)
SELECT r.reservation_id, r.before_km, r.after_km, r.arrive_place, r.commute_km, r.business_km,
       r.fuel_cost, r.toll_cost, r.etc_cost, r.purpose, r.passenger, r.note, r.before_image, r.after_image
FROM tb_headoffice_shared_reservation r
LEFT JOIN tb_headoffice_vehicle_drive_log d ON d.reservation_id = r.reservation_id
WHERE r.resource_type = 'CAR'
  AND r.after_km IS NOT NULL
  AND d.reservation_id IS NULL;
