CREATE PROCEDURE `the_full`.`BudgetTotalSave`(
    IN p_year INT,
    IN p_month INT,
    IN p_account_id VARCHAR(30),
    IN p_status_yn CHAR(1),
    OUT p_result INT
)
BEGIN
    DECLARE v_lastDay INT;
    DECLARE v_diet_price DOUBLE DEFAULT 0;
    DECLARE v_basic_price DOUBLE DEFAULT 0;
    DECLARE v_food_cost DOUBLE DEFAULT 0;
    DECLARE v_etc_cost DOUBLE DEFAULT 0;
    DECLARE v_payback_price DOUBLE DEFAULT 0;
    DECLARE v_dispatch_cost DOUBLE DEFAULT 0;
    DECLARE v_year VARCHAR(4);
    DECLARE v_month VARCHAR(2);
    DECLARE v_is_special_account TINYINT DEFAULT 0;

    -- 기본 변수들
    DECLARE v_total_diners DOUBLE DEFAULT 0;   -- tb_account_diners_number.total (해당월 첫날)
    DECLARE v_first_lunch DOUBLE DEFAULT 0;    -- tb_account_diners_number.lunch (해당월 첫날, 학교/산업체용)
    DECLARE v_utility_bills DOUBLE DEFAULT 0;  -- 전달 utility_bills
    DECLARE v_prevYear INT;
    DECLARE v_prevMonth INT;
    DECLARE v_standard DOUBLE DEFAULT 0;       -- budget_standard.standard (예: 39)
    DECLARE v_meals_number DOUBLE DEFAULT 0;   -- tb_account_meals_number.meals_number
    DECLARE v_food_budget DOUBLE DEFAULT 0;    -- 계산된 food_budget
    DECLARE v_budget_total DOUBLE DEFAULT 0;   -- 최종 budget_total

    -- budget_grant / day_budget / ratio 계산용
    DECLARE v_today INT;
    DECLARE v_budget_grant DOUBLE DEFAULT 0;   -- tb_account_budget_management.budget_grant
    DECLARE v_day_budget DOUBLE DEFAULT 0;
    DECLARE v_use_ratio DOUBLE DEFAULT 0;
    DECLARE v_day_use_ratio DOUBLE DEFAULT 0;

    -- account_type 및 산업체/학교용 변수
    DECLARE v_status_yn CHAR(1) DEFAULT 'N';
    DECLARE v_account_type INT DEFAULT 0;
    DECLARE v_meal_type INT DEFAULT 0;         -- meal_type=4(주간보호/데이케어), meal_type=5(산업체)

    DECLARE v_lunch DOUBLE DEFAULT 0;
    DECLARE v_extra1_diners DOUBLE DEFAULT 0;
    DECLARE v_extra2_diners DOUBLE DEFAULT 0;
    DECLARE v_extra3_diners DOUBLE DEFAULT 0;
    DECLARE v_extra4_diners DOUBLE DEFAULT 0;
    DECLARE v_extra5_diners DOUBLE DEFAULT 0;
    DECLARE v_working_day INT DEFAULT 0;

    DECLARE v_extra1_name VARCHAR(100);
    DECLARE v_extra2_name VARCHAR(100);
    DECLARE v_extra3_name VARCHAR(100);
    DECLARE v_extra4_name VARCHAR(100);
    DECLARE v_extra5_name VARCHAR(100);

    DECLARE v_extra1_price DOUBLE DEFAULT 0;
    DECLARE v_extra2_price DOUBLE DEFAULT 0;
    DECLARE v_extra3_price DOUBLE DEFAULT 0;
    DECLARE v_extra4_price DOUBLE DEFAULT 0;
    DECLARE v_extra5_price DOUBLE DEFAULT 0;

    -- note 금액 합계(숫자로만 입력된 경우)
    DECLARE v_note_amount DOUBLE DEFAULT 0;

    -- ✅ 추가: 신규 예상 부여금액 계산용 변수
    DECLARE v_prev_working_day INT DEFAULT 0;
    DECLARE v_prev_sales_total DOUBLE DEFAULT 0;
    DECLARE v_prev_integrity_cost DOUBLE DEFAULT 0;  -- 보전 = tb_account_managerment_table.integrity_cost

    -- ✅ 추가: working_day 캘린더 루프용
    DECLARE v_calc_date DATE;
    DECLARE v_calc_end DATE;
    DECLARE v_day_of_week_num INT;

    -- 당월/전전월 일수 계산용
    --   산업체(meal_type=5) : tb_account_diners_number.working_day 사용, 없으면(NULL) 0
    --   그 외               : 해당 월 총 일수(달력 기준) 사용
    DECLARE v_curr_days INT DEFAULT 0;
    DECLARE v_prev_days INT DEFAULT 0;

    -- ✅ 추가: 예외 계정(사랑의 계열) 최근 12개월 총 매출
    DECLARE v_12month_sales DOUBLE DEFAULT 0;

    -- ✅ 추가: 매출 기준 시점(전전월) 년/월 및 캘린더 기반 working_day
    DECLARE v_prev2Year INT;
    DECLARE v_prev2Month INT;
    DECLARE v_prev_working_day2 INT DEFAULT 0;

    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        SET p_result = 0;
        ROLLBACK;
    END;

    START TRANSACTION;

    -- 1. 월의 마지막 날짜
    SET v_lastDay = DAY(LAST_DAY(CONCAT(p_year, '-', p_month, '-01')));

    -- 2. 년, 월 문자열 세팅
    SET v_year = CAST(p_year AS CHAR);
    SET v_month = LPAD(CAST(p_month AS CHAR), 2, '0');

    -- 3-1. account_type, meal_type 조회
    --      meal_type=5(산업체), meal_type=4(주간보호/데이케어), meal_type=1,2,3(요양원)
    SELECT IFNULL(account_type, 0), IFNULL(meal_type, 0)
      INTO v_account_type, v_meal_type
      FROM tb_account
     WHERE account_id = p_account_id
     LIMIT 1;

    -- meal_type 우선 기준으로 판단
    SET v_is_special_account = CASE WHEN v_meal_type = 5 THEN 1 ELSE 0 END;

	-- 3-2. 예산부여 변경값 세팅
    SET v_status_yn = CASE
      WHEN UPPER(TRIM(COALESCE(p_status_yn, 'N'))) = 'Y' THEN 'Y'
      ELSE 'N'
    END;

    -- 4. tb_account_info 에서 diet_price 및 추가식 정보 로드
    SELECT
        IFNULL(diet_price, 0),
        extra_diet1_name,
        extra_diet2_name,
        extra_diet3_name,
        extra_diet4_name,
        extra_diet5_name,
        IFNULL(extra_diet1_price, 0),
        IFNULL(extra_diet2_price, 0),
        IFNULL(extra_diet3_price, 0),
        IFNULL(extra_diet4_price, 0),
        IFNULL(extra_diet5_price, 0)
      INTO
        v_diet_price,
        v_extra1_name,
        v_extra2_name,
        v_extra3_name,
        v_extra4_name,
        v_extra5_name,
        v_extra1_price,
        v_extra2_price,
        v_extra3_price,
        v_extra4_price,
        v_extra5_price
      FROM tb_account_info
     WHERE account_id = p_account_id
     LIMIT 1;

    -- 4-1. 2026년부터는 연도별 식단가(해당 연도 최신 행)로 1일 식단가를 덮어쓴다.
    --      행이 없거나 값이 0(미입력)이면 위에서 읽은 현재 단가(tb_account_info)를 그대로 쓴다. 2025년 이하는 현재 단가.
    IF p_year >= 2026 THEN
        SELECT IF(diet_price > 0, diet_price, v_diet_price)
          INTO v_diet_price
          FROM tb_account_dietprice_year_history
         WHERE account_id = p_account_id
           AND price_year = v_year
         ORDER BY update_dt DESC, idx DESC
         LIMIT 1;
    END IF;

    -- 5. 식자재 합계 → day_use_amount 로 사용 (소모품은 소모품 예산에서 따로 관리하므로 제외)
    --    2026-11 이전 : type 1002(기타경비)만 제외
    --    2026-11      : 위에 더해 한결소래(20250819193510)의 type 1044 제외
    --    2026-12 부터 : 매핑 마스터(tb_account_mapping)에서 소모품(account_type=1)인 type 전부 제외
    SELECT
        IFNULL(SUM(
            COALESCE(day_1,0)+COALESCE(day_2,0)+COALESCE(day_3,0)+COALESCE(day_4,0)+
            COALESCE(day_5,0)+COALESCE(day_6,0)+COALESCE(day_7,0)+COALESCE(day_8,0)+
            COALESCE(day_9,0)+COALESCE(day_10,0)+COALESCE(day_11,0)+COALESCE(day_12,0)+
            COALESCE(day_13,0)+COALESCE(day_14,0)+COALESCE(day_15,0)+COALESCE(day_16,0)+
            COALESCE(day_17,0)+COALESCE(day_18,0)+COALESCE(day_19,0)+COALESCE(day_20,0)+
            COALESCE(day_21,0)+COALESCE(day_22,0)+COALESCE(day_23,0)+COALESCE(day_24,0)+
            COALESCE(day_25,0)+COALESCE(day_26,0)+COALESCE(day_27,0)+COALESCE(day_28,0)+
            COALESCE(day_29,0)+COALESCE(day_30,0)+COALESCE(day_31,0)
        ), 0)
      INTO v_food_cost
      FROM tb_account_tally_sheet
     WHERE account_id  = p_account_id
       AND count_year  = v_year
       AND count_month = v_month
       AND type <> 1002
       AND NOT ((p_year * 100 + p_month) = 202611
                AND p_account_id = '20250819193510'
                AND type = 1044)
       AND NOT ((p_year * 100 + p_month) >= 202612
                AND type IN (SELECT m.type FROM tb_account_mapping m WHERE m.account_type = 1 AND m.type IS NOT NULL));

    -- 6. diners_number : 1일 우선, 없으면 그 달의 가장 이른 날짜
	SELECT
		IFNULL(total, 0),
		IFNULL(lunch, 0)
	INTO
		v_total_diners,
		v_first_lunch
	FROM tb_account_diners_number
	WHERE diner_year  = p_year
	  AND diner_month = p_month
	  AND account_id  = p_account_id
	ORDER BY
	  CASE WHEN diner_date = 1 THEN 0 ELSE 1 END,  -- 1일이 있으면 최우선
	  CAST(diner_date AS UNSIGNED) ASC             -- 그 외는 날짜 오름차순
	LIMIT 1;

    -- 7. 전달 year/month 계산
    IF p_month = 1 THEN
        SET v_prevYear  = p_year - 1;
        SET v_prevMonth = 12;
    ELSE
        SET v_prevYear  = p_year;
        SET v_prevMonth = p_month - 1;
    END IF;

    -- 7-1. 전전달(매출 기준 시점) year/month 계산
    IF v_prevMonth = 1 THEN
        SET v_prev2Year  = v_prevYear - 1;
        SET v_prev2Month = 12;
    ELSE
        SET v_prev2Year  = v_prevYear;
        SET v_prev2Month = v_prevMonth - 1;
    END IF;

    -- 8-1. 산업체/학교용 : 해당 년/월의 전 달 평균값
    SELECT
        IFNULL(AVG(NULLIF(lunch, 0)), 0),
        IFNULL(AVG(NULLIF(extra_diet1_price, 0)), 0),
        IFNULL(AVG(NULLIF(extra_diet2_price, 0)), 0),
        IFNULL(AVG(NULLIF(extra_diet3_price, 0)), 0),
        IFNULL(AVG(NULLIF(extra_diet4_price, 0)), 0),
        IFNULL(AVG(NULLIF(extra_diet5_price, 0)), 0)
      INTO
        v_lunch,
        v_extra1_diners,
        v_extra2_diners,
        v_extra3_diners,
        v_extra4_diners,
        v_extra5_diners
      FROM tb_account_diners_number
     WHERE diner_year  = v_prevYear
       AND diner_month = v_prevMonth
       AND account_id  = p_account_id;

    -- 8-2. working_day 계산 (캘린더 기반, 참조용)
    --
    --  ▸ meal_type=4 (주간보호/데이케어) : 월~토, 일요일 제외
    --  ▸ 그 외                           : 해당 월 전체 일수
    --  ※ 산업체(meal_type=5) 일수는 10-1단계에서 식수관리 working_day 를 사용

    -- 당월 working_day
    SET v_working_day = 0;
    SET v_calc_date   = DATE(CONCAT(p_year, '-', LPAD(p_month, 2, '0'), '-01'));
    SET v_calc_end    = LAST_DAY(v_calc_date);

    WHILE v_calc_date <= v_calc_end DO
        SET v_day_of_week_num = DAYOFWEEK(v_calc_date); -- 1=일, 2=월, 3=화, 4=수, 5=목, 6=금, 7=토

        IF v_meal_type = 4 THEN
            -- 주간보호/데이케어: 월~토(2~7), 일요일(1) 제외
            IF v_day_of_week_num != 1 THEN
                SET v_working_day = v_working_day + 1;
            END IF;
        ELSE
            -- 그 외: 해당 월 전체 일수
            SET v_working_day = v_working_day + 1;
        END IF;

        SET v_calc_date = DATE_ADD(v_calc_date, INTERVAL 1 DAY);
    END WHILE;

    -- 전월 working_day (extra 식수 등 기존 참조용, 매출 기준 계산에는 미사용)
    SET v_prev_working_day = 0;
    SET v_calc_date        = DATE(CONCAT(v_prevYear, '-', LPAD(v_prevMonth, 2, '0'), '-01'));
    SET v_calc_end         = LAST_DAY(v_calc_date);

    WHILE v_calc_date <= v_calc_end DO
        SET v_day_of_week_num = DAYOFWEEK(v_calc_date);

        IF v_meal_type = 4 THEN
            -- 주간보호/데이케어: 월~토(2~7), 일요일(1) 제외
            IF v_day_of_week_num != 1 THEN
                SET v_prev_working_day = v_prev_working_day + 1;
            END IF;
        ELSE
            -- 그 외: 해당 월 전체 일수
            SET v_prev_working_day = v_prev_working_day + 1;
        END IF;

        SET v_calc_date = DATE_ADD(v_calc_date, INTERVAL 1 DAY);
    END WHILE;

    -- 전전월 working_day (참조용)
    SET v_prev_working_day2 = 0;
    SET v_calc_date         = DATE(CONCAT(v_prev2Year, '-', LPAD(v_prev2Month, 2, '0'), '-01'));
    SET v_calc_end          = LAST_DAY(v_calc_date);

    WHILE v_calc_date <= v_calc_end DO
        SET v_day_of_week_num = DAYOFWEEK(v_calc_date);

        IF v_meal_type = 4 THEN
            -- 주간보호/데이케어: 월~토(2~7), 일요일(1) 제외
            IF v_day_of_week_num != 1 THEN
                SET v_prev_working_day2 = v_prev_working_day2 + 1;
            END IF;
        ELSE
            -- 그 외: 해당 월 전체 일수
            SET v_prev_working_day2 = v_prev_working_day2 + 1;
        END IF;

        SET v_calc_date = DATE_ADD(v_calc_date, INTERVAL 1 DAY);
    END WHILE;

    -- 9. note : 숫자로만 되어 있는 금액 합계
    SELECT IFNULL(SUM(
              CASE
                WHEN note REGEXP '^[0-9]+$'
                THEN CAST(note AS DECIMAL(18,2))
                ELSE 0
              END
           ), 0)
      INTO v_note_amount
      FROM tb_account_diners_number
     WHERE diner_year  = p_year
       AND diner_month = p_month
       AND account_id  = p_account_id;

    -- 10. 전달 utility_bills, integrity_cost 조회 (기존대로 전월 기준 유지 - 현재 미사용 값)
    SELECT IFNULL(utility_bills, 0),
           IFNULL(integrity_cost, 0)
      INTO v_utility_bills,
           v_prev_integrity_cost
      FROM tb_account_managerment_table
     WHERE `year`     = v_prevYear
       AND `month`    = v_prevMonth
       AND account_id = p_account_id
     LIMIT 1;

    -- 10'. 전전달 sales_total 조회 (예산 산정 매출 기준)
    SELECT IFNULL(sales_total, 0)
      INTO v_prev_sales_total
      FROM tb_account_managerment_table
     WHERE `year`     = v_prev2Year
       AND `month`    = v_prev2Month
       AND account_id = p_account_id
     LIMIT 1;

    -- 10-0. 전전월 매출이 없는 경우(신규 거래처 등) → 당월 first_sales(첫달 예상 매출액)로 대체
    IF v_prev_sales_total = 0 THEN
        SELECT IFNULL(first_sales, 0)
          INTO v_prev_sales_total
          FROM tb_account_budget_management
         WHERE `year`     = p_year
           AND `month`    = p_month
           AND account_id = p_account_id
         LIMIT 1;
    END IF;

    -- 10-1. 당월/전전월 일수 세팅
    --       산업체(meal_type=5) : 식수관리(tb_account_diners_number) working_day 사용
    --                            레코드가 없거나 NULL이면 0
    --       그 외               : 해당 월 총 일수(달력 기준) 사용
    IF v_is_special_account = 1 THEN
        -- 산업체: 당월 식수관리 근무일수 (일자별 행 중 값이 들어있는 행 기준)
        SELECT IFNULL(MAX(working_day), 0)
          INTO v_curr_days
          FROM tb_account_diners_number
         WHERE diner_year  = p_year
           AND diner_month = p_month
           AND account_id  = p_account_id;

        -- 산업체: 전전월 식수관리 근무일수 (일자별 행 중 값이 들어있는 행 기준)
        SELECT IFNULL(MAX(working_day), 0)
          INTO v_prev_days
          FROM tb_account_diners_number
         WHERE diner_year  = v_prev2Year
           AND diner_month = v_prev2Month
           AND account_id  = p_account_id;
    ELSE
        -- 요양원/주간보호: 달력 기준 총 일수
        SET v_curr_days = v_lastDay;
        SET v_prev_days = DAY(LAST_DAY(CONCAT(v_prev2Year, '-', LPAD(v_prev2Month, 2, '0'), '-01')));
    END IF;

    -- 10-2. 예외 계정 최근 12개월 총 매출 조회 (범위 변경 없음)
    --       계정 20250819193632(사랑의), 20250819193634(사랑의 3호점)
    IF p_account_id IN ('20250819193632', '20250819193634') THEN
        SELECT IFNULL(SUM(sales_total), 0)
          INTO v_12month_sales
          FROM tb_account_managerment_table
         WHERE account_id = p_account_id
           AND STR_TO_DATE(CONCAT(`year`, '-', LPAD(`month`, 2, '0'), '-01'), '%Y-%m-%d')
                 BETWEEN DATE_SUB(STR_TO_DATE(CONCAT(p_year, '-', LPAD(p_month, 2, '0'), '-01'), '%Y-%m-%d'), INTERVAL 13 MONTH)
                     AND DATE_SUB(STR_TO_DATE(CONCAT(p_year, '-', LPAD(p_month, 2, '0'), '-01'), '%Y-%m-%d'), INTERVAL 2 MONTH);
    END IF;

    -- 11. standard 조회
    IF v_is_special_account = 1 THEN
        -- 산업체(meal_type=5)는 meal_type = 5 고정
        SELECT IFNULL(`standard`, 0)
          INTO v_standard
          FROM tb_account_budget_standard
         WHERE meal_type = 5
         LIMIT 1;
    ELSE
        -- 일반 계정: account.meal_type 기반
        SELECT IFNULL(s.`standard`, 0)
          INTO v_standard
          FROM tb_account a
          JOIN tb_account_budget_standard s
            ON a.meal_type = s.meal_type
         WHERE a.account_id = p_account_id
         LIMIT 1;
    END IF;

    -- 12. meals_number 조회 (공통)
    SELECT IFNULL(m.meals_number, 0)
      INTO v_meals_number
      FROM tb_account a
      JOIN tb_account_meals_number m
        ON a.account_type = m.account_type
     WHERE a.account_id = p_account_id
     LIMIT 1;

    -- 13. food_budget 계산
    IF v_meals_number IS NULL OR v_meals_number = 0 THEN
        SET v_food_budget = 0;
    ELSE
        IF v_is_special_account = 1 THEN
            -- 산업체 : 첫날 점심(lunch)을 기준으로 식자재 예산 계산
            SET v_food_budget = TRUNCATE(
                v_first_lunch * v_diet_price * (v_standard / 100.0) / v_meals_number
            , 0);

            -- note(숫자) 금액을 식자재 예산에 추가하는 처리 (현재 미적용)
            -- SET v_food_budget = TRUNCATE(v_food_budget + v_note_amount, 0);
        ELSE
            -- 그 외: 기존 로직 (첫날 total 기준)
            SET v_food_budget = TRUNCATE(
                v_total_diners * v_diet_price * (v_standard / 100.0) / v_meals_number
            , 0);
        END IF;
    END IF;

    -- 14. budget_total 계산

    -- ✅ 예상 부여금액 계산 (요양원·산업체·주간보호 공통 적용)
    -- 공통 공식: 전전달 매출 / 전전달 일수 * 당월 일수 * (v_standard / 100.0) * 1.1
    --   전전달 매출 = tb_account_managerment_table.sales_total (전전월)
    --               전전월 매출이 없으면(0) → tb_account_budget_management.first_sales(당월) 대체
    --   전전달 일수 = ▸ 산업체(meal_type=5): 식수관리 working_day, 없으면 0
    --               ▸ 그 외              : 전전월 달력 총 일수
    --   당월 일수  = ▸ 산업체(meal_type=5): 식수관리 working_day, 없으면 0
    --               ▸ 그 외              : 당월 달력 총 일수
    --
    -- 예외 계정 공식: 최근 12개월 총 매출 / 365 * 당월 일수 * (v_standard / 100.0) * 1.1
    --   해당 계정: 20250819193632(사랑의), 20250819193634(사랑의 3호점)
    IF p_account_id IN ('20250819193632', '20250819193634') THEN
        -- 예외 계정: 최근 12개월 총 매출 / 365 * 당월 일수 * (v_standard / 100.0) * 1.1
        SET v_budget_total = TRUNCATE(
            v_12month_sales / 365.0 * v_curr_days * (v_standard / 100.0) * 1.1
        , 0);
    ELSE
        -- 공통 공식: 전전달 매출 / 전전달 일수 * 당월 일수 * (v_standard / 100.0) * 1.1
        IF v_prev_days > 0 THEN
            SET v_budget_total = TRUNCATE(
                v_prev_sales_total / v_prev_days * v_curr_days * (v_standard / 100.0) * 1.1
            , 0);
        ELSE
            SET v_budget_total = 0;
        END IF;
    END IF;

    -- 16. tb_account_budget_management upsert
    INSERT INTO tb_account_budget_management (
        `year`,
        `month`,
        account_id,
        total,
        utility_bills,
        day_use_amount,
        diet_price,
        food_budget,
        budget_total,
        budget_grant,
        update_dt
    ) VALUES (
        p_year,
        p_month,
        p_account_id,
        -- 산업체(meal_type=5)는 해당 월 첫날 lunch, 그 외는 기존 total 사용
        CASE
          WHEN v_is_special_account = 1 THEN v_first_lunch
          ELSE v_total_diners
        END,
        v_utility_bills,
        v_food_cost,
        v_diet_price,
        v_food_budget,
        v_budget_total,
        0, -- budget_grant 신규 입력 시 기본값 0
        DATE_FORMAT(NOW(), '%Y-%m-%d')
    )
    ON DUPLICATE KEY UPDATE
        total          = VALUES(total),
        utility_bills  = VALUES(utility_bills),
        day_use_amount = VALUES(day_use_amount),
        diet_price     = VALUES(diet_price),
        food_budget    = VALUES(food_budget),
        budget_total   = VALUES(budget_total),
        update_dt      = DATE_FORMAT(NOW(), '%Y-%m-%d');

    -- 17. budget_grant 기반 day_budget / use_ratio / day_use_ratio 계산
    SELECT IFNULL(budget_grant, 0)
      INTO v_budget_grant
      FROM tb_account_budget_management
     WHERE `year`     = p_year
       AND `month`    = p_month
       AND account_id = p_account_id
     LIMIT 1;

    IF v_budget_grant IS NOT NULL AND v_budget_grant > 0 THEN
        SET v_today = DAY(CURDATE());

        IF v_today > v_lastDay THEN
            SET v_today = v_lastDay;
        END IF;

        -- day_budget = budget_grant * 현재일자 / 마지막일자
        IF v_meals_number IS NULL OR v_meals_number = 0 THEN
            SET v_day_budget = 0;
        ELSE
            SET v_day_budget = TRUNCATE(
                v_budget_grant * v_today / v_lastDay
            , 0);
        END IF;

        -- use_ratio = 누적 사용금액 / 예산부여 * 100
        SET v_use_ratio = ROUND(
            (CASE
                WHEN v_budget_grant = 0 THEN 0
                ELSE (v_food_cost / v_budget_grant * 100)
             END)
        , 2);

        -- day_use_ratio = 누적 사용금액 / 일 예산 * 100
        SET v_day_use_ratio = ROUND(
            (CASE
                WHEN v_day_budget = 0 THEN 0
                ELSE (v_food_cost / v_day_budget * 100)
             END)
        , 2);

        UPDATE tb_account_budget_management
           SET day_budget    = v_day_budget,
               use_ratio     = v_use_ratio,
               day_use_ratio = v_day_use_ratio
         WHERE `year`     = p_year
           AND `month`    = p_month
           AND account_id = p_account_id;
    END IF;

    COMMIT;
    SET p_result = 1;

END
