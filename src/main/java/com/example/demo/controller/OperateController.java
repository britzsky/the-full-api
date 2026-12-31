package com.example.demo.controller;

import org.springframework.web.bind.annotation.PutMapping;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.example.demo.WebConfig;
import com.example.demo.mapper.AccountMapper;
import com.example.demo.service.AccountService;
import com.example.demo.service.OperateService;
import com.example.demo.service.S3FileStorageService;
import com.example.demo.controller.BudgetNoteCarryOverScheduler;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import jakarta.servlet.http.HttpServletRequest;

@RestController
public class OperateController {
    private static final String uploadDir = System.getProperty("java.io.tmpdir");

    private final AccountService accountService;
    private final OperateService operateService;
    private final AccountMapper accountMapper;
    private final JdbcTemplate jdbcTemplate;
    @Autowired
    private S3FileStorageService fileStorageService;
    private final BudgetNoteCarryOverScheduler budgetNoteCarryOverScheduler;

    @Autowired
    public OperateController(
            OperateService operateService,
            AccountService accountService,
            AccountMapper accountMapper,
            JdbcTemplate jdbcTemplate,
            WebConfig webConfig,
            BudgetNoteCarryOverScheduler budgetNoteCarryOverScheduler) {
        this.accountService = accountService;
        this.operateService = operateService;
        this.accountMapper = accountMapper;
        this.jdbcTemplate = jdbcTemplate;
        this.budgetNoteCarryOverScheduler = budgetNoteCarryOverScheduler;
    }

    /*
     * part : 운영
     * method : AccountTallySheetList
     * comment : 운영파트 -> 집계표 조회
     */
    @GetMapping("/Operate/TallySheetList")
    public String TallySheetList(@RequestParam Map<String, Object> paramMap) {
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
        resultList = operateService.TallySheetList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : TallySheetAllList
     * comment : 운영파트 -> 집계표 전체 업장 조회 (엑셀 다운로드 전용)
     */
    @GetMapping("/Operate/TallySheetAllList")
    public String TallySheetAllList(@RequestParam Map<String, Object> paramMap) {
        String monthString = paramMap.get("month").toString();
        int monthValue = Integer.parseInt(monthString);
        String formattedNumber = String.format("%02d", monthValue);
        paramMap.put("month", formattedNumber);

        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.TallySheetAllList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : AccountVendorTallyList
     * comment : 급식사업부 -> 예산 -> 거래처 집계표 (삼성웰스토리/아워홈/경관식/거래처별 평균식수 통합 조회)
     */
    @GetMapping("/Operate/AccountVendorTallyList")
    public String AccountVendorTallyList(@RequestParam Map<String, Object> paramMap) {
        // tb_account_tally_sheet.count_month 는 "01"~"12" 형태로 저장되어 있어 zero-padding 필요
        Map<String, Object> tallySheetParam = new HashMap<>(paramMap);
        int monthValue = Integer.parseInt(tallySheetParam.get("month").toString());
        tallySheetParam.put("month", String.format("%02d", monthValue));

        Map<String, Object> resultMap = new HashMap<>();
        resultMap.put("wellstory", operateService.VendorTallyWellstoryList(tallySheetParam));
        resultMap.put("awhome", operateService.VendorTallyAwhomeList(tallySheetParam));
        resultMap.put("scenic", operateService.VendorTallyScenicList(paramMap));
        resultMap.put("lunchAvg", operateService.VendorTallyLunchAvgList(paramMap));

        return new Gson().toJson(resultMap);
    }

    /*
     * part : 운영
     * method : TallySheetNote
     * comment : 급식사업부 -> 운영관리 -> 집계표 메모 조회
     */
    @GetMapping("/Operate/TallySheetNote")
    public String TallySheetNote(@RequestParam Map<String, Object> paramMap) {
        int digits = 2;
        String monthString = String.valueOf(paramMap.get("month"));
        int monthValue = Integer.parseInt(monthString);
        String formattedNumber = String.format("%0" + digits + "d", monthValue);

        paramMap.put("month", formattedNumber);

        Map<String, Object> resultMap = operateService.TallySheetNote(paramMap);
        if (resultMap == null) {
            resultMap = new HashMap<String, Object>();
            resultMap.put("note", "");
            resultMap.put("note2", "");
        }
        return new Gson().toJson(resultMap);
    }

    /*
     * method : NowDateKey
     * comment : 거래처 저장을 위한 key 생성
     */
    private String NowDateKey() {
        String accountKey = operateService.NowDateKey();
        return accountKey;
    }

    /*
     * part : 운영
     * method : TallySheetSave
     * comment : 급식사업부 -> 운영관리 -> 집계표 저장
     */
    @SuppressWarnings("unchecked")
    @PostMapping("Operate/TallySheetSave")
    private String TallySheetSave(@RequestBody Map<String, Object> payload) {

        int iResult = 0;

        List<Map<String, Object>> nowList = (List<Map<String, Object>>) payload.get("nowList");
        List<Map<String, Object>> beforeList = (List<Map<String, Object>>) payload.get("beforeList");

        // 현장 화면 저장 요청이면 서버 시각(KST) 기준으로 본월·전월 마감 여부를 다시 확인
        if (payload.get("close_check_year") != null && payload.get("close_check_month") != null) {
            YearMonth nowYm = YearMonth.of(
                    Integer.parseInt(String.valueOf(payload.get("close_check_year")).trim()),
                    Integer.parseInt(String.valueOf(payload.get("close_check_month")).trim()));

            if ((!nowList.isEmpty() && isTallyMonthClosed(nowYm))
                    || (!beforeList.isEmpty() && isTallyMonthClosed(nowYm.minusMonths(1)))) {
                JsonObject closed = new JsonObject();
                closed.addProperty("code", 403);
                closed.addProperty("message", "말일 밤 11시(23:00) 이후에는 해당 월 집계표를 저장할 수 없습니다.");
                return closed.toString();
            }
        }

        // 집계표 요청 행별로 원가 상세에서 확정한 웰스토리 일자 보관
        Map<Map<String, Object>, Set<Integer>> detailBackedDays = new java.util.IdentityHashMap<>();
        List<Map<String, Object>> requestedRows = new ArrayList<>(nowList);
        requestedRows.addAll(beforeList);
        for (Map<String, Object> row : requestedRows) {
            if (!"1".equals(String.valueOf(row.get("type"))))
                continue;
            Set<Integer> days = new java.util.HashSet<>();
            for (Map<String, Object> purchase : accountMapper.WelstoryDetailBackedPurchaseDates(row)) {
                int day = ((Number) purchase.get("day_no")).intValue();
                Object requested = row.get("day_" + day);
                long total = ((Number) purchase.get("total")).longValue();
                // 입력한 판가와 상세 확정 금액이 다른 날짜의 저장 충돌 처리 (빈칸·누락은 0원으로 비교)
                String requestedText = requested == null ? "" : String.valueOf(requested).replace(",", "").trim();
                boolean sameAmount;
                try {
                    sameAmount = new java.math.BigDecimal(requestedText.isEmpty() ? "0" : requestedText)
                            .compareTo(java.math.BigDecimal.valueOf(total)) == 0;
                } catch (NumberFormatException e) {
                    sameAmount = false;
                }
                if (!sameAmount) {
                    JsonObject conflict = new JsonObject();
                    conflict.addProperty("code", 409);
                    conflict.addProperty("message", day + "일 웰스토리 금액은 회계 거래처 자료입력의 품목 상세에서 수정해 주세요.");
                    return conflict.toString();
                }
                days.add(day);
            }
            detailBackedDays.put(row, days);
        }

        // 본월 집계표 저장
        // 판가·원가 차액이 손익에 반영되도록 집계표 저장과 매입 연동 이후 손익 계산
        if (!nowList.isEmpty()) {
            for (Map<String, Object> paramMap : nowList) {
                iResult += operateService.TallyNowMonthSave(paramMap);
                syncTallySheetToPurchaseTally(paramMap, detailBackedDays.getOrDefault(paramMap, Set.of()));
                iResult += operateService.processProfitLoss(paramMap);
            }
        }

        // 이월 집계표 저장 (본월과 같은 순서: 집계표 저장 → 매입 연동 → 손익 계산)
        if (!beforeList.isEmpty()) {
            for (Map<String, Object> paramMap : beforeList) {
                iResult += operateService.TallyBeforeMonthSave(paramMap);
                syncTallySheetToPurchaseTally(paramMap, detailBackedDays.getOrDefault(paramMap, Set.of()));
                iResult += operateService.processProfitLoss(paramMap);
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

    // 해당 연월 말일 23:00(KST)이 지났는지 확인하는 함수 (현장 집계표 입력 마감 기준)
    private boolean isTallyMonthClosed(YearMonth ym) {
        LocalDateTime closeAt = ym.atEndOfMonth().atTime(23, 0);
        return !LocalDateTime.now(ZoneId.of("Asia/Seoul")).isBefore(closeAt);
    }

    /*
     * part : 운영
     * method : syncTallySheetToPurchaseTally
     * comment : 급식사업부 -> 운영관리 -> 집계표 저장(거래처 자료입력 저장)
     */
    /**
     * 타입 1~4(삼성웰스토리), 1042(아워홈) 집계표 행의 매입 연동
     * sale_id: 입력 당시 시각 yyyyMMddHHmmssSSS (AccountController와 동일한 방식)
     * saleDate: 해당 day_N의 실제 날짜 (YYYY-MM-DD)
     */
    private void syncTallySheetToPurchaseTally(Map<String, Object> paramMap, Set<Integer> detailBackedDays) {
        String typeStr = String.valueOf(paramMap.getOrDefault("type", ""));
        if (!typeStr.equals("1") && !typeStr.equals("2") && !typeStr.equals("3") && !typeStr.equals("4")
                && !typeStr.equals("1042"))
            return;

        String accountId = String.valueOf(paramMap.getOrDefault("account_id", ""));
        String countYear = String.valueOf(paramMap.getOrDefault("count_year", ""));
        String countMonth = String.valueOf(paramMap.getOrDefault("count_month", ""));
        String userId = String.valueOf(paramMap.getOrDefault("user_id", ""));

        System.out.println("[syncTallySheet] 시작 account_id=" + accountId + " type=" + typeStr + " count_year="
                + countYear + " count_month=" + countMonth);

        if (accountId.isEmpty() || countYear.isEmpty() || countMonth.isEmpty()) {
            System.out.println("[syncTallySheet] early return: account_id/count_year/count_month 비어있음");
            return;
        }

        int monthInt;
        try {
            monthInt = Integer.parseInt(countMonth.replace(",", "").trim());
        } catch (NumberFormatException e) {
            System.out.println("[syncTallySheet] early return: count_month 파싱 실패=" + countMonth);
            return;
        }
        String monthPadded = String.format("%02d", monthInt);

        DateTimeFormatter saleIdFmt = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

        for (int day = 1; day <= 31; day++) {
            // 품목 상세 확정 일자의 집계표 합계 기준 원가 역산 제외
            if (detailBackedDays.contains(day))
                continue;
            String dayKey = "day_" + day;
            Object dayVal = paramMap.get(dayKey);
            if (dayVal == null)
                continue;

            long total;
            try {
                String rawStr = String.valueOf(dayVal).replace(",", "").trim();
                if (rawStr.isEmpty())
                    continue;
                total = Long.parseLong(rawStr);
            } catch (NumberFormatException e) {
                System.out.println("[syncTallySheet] day_" + day + " 파싱 실패: " + dayVal);
                continue;
            }
            if (total == 0)
                continue;

            String dayPadded = String.format("%02d", day);
            String saleDate = countYear + "-" + monthPadded + "-" + dayPadded;

            Map<String, Object> lookupParam = new HashMap<>();
            lookupParam.put("account_id", accountId);
            lookupParam.put("saleDate", saleDate);
            lookupParam.put("type", typeStr);
            Map<String, Object> existing = accountMapper.AccountPurchaseTallyBySaleDateAndType(lookupParam);

            System.out.println("[syncTallySheet] saleDate=" + saleDate + " total=" + total + " existing=" + existing);

            try {
                if (existing != null && existing.get("sale_id") != null) {
                    System.out
                            .println("[syncTallySheet] UPDATE sale_id=" + existing.get("sale_id") + " total=" + total);
                    Map<String, Object> updateParam = new HashMap<>();
                    updateParam.put("sale_id", existing.get("sale_id"));
                    updateParam.put("total", total);
                    updateParam.put("totalCash", total);
                    updateParam.put("user_id", userId);
                    accountMapper.AccountPurchaseTallyTotalUpdate(updateParam);
                    // 집계표 금액은 판가이므로, 원가 사본(_cost)은 판가 / (1 + 이익률)로 맞춘다
                    updateParam.put("amount_basis", "sale");
                    accountService.CostSyncAfterMasterWrite(updateParam);
                } else {
                    String saleId = LocalDateTime.now().format(saleIdFmt);
                    System.out.println("[syncTallySheet] INSERT new sale_id=" + saleId + " saleDate=" + saleDate
                            + " total=" + total);
                    Map<String, Object> purchaseParam = new HashMap<>();
                    purchaseParam.put("account_id", accountId);
                    purchaseParam.put("sale_id", saleId);
                    purchaseParam.put("type", typeStr);
                    purchaseParam.put("saleDate", saleDate);
                    purchaseParam.put("total", total);
                    purchaseParam.put("discount", 0);
                    purchaseParam.put("vat", 0);
                    purchaseParam.put("taxFree", 0);
                    purchaseParam.put("tax", 0);
                    purchaseParam.put("payType", 1);
                    purchaseParam.put("totalCash", total);
                    purchaseParam.put("totalCard", 0);
                    purchaseParam.put("cardNo", "");
                    purchaseParam.put("cardBrand", "");
                    purchaseParam.put("bizNo", "");
                    purchaseParam.put("receipt_image", "");
                    purchaseParam.put("note", "");
                    purchaseParam.put("use_name", "");
                    purchaseParam.put("cashReceiptType", null);
                    purchaseParam.put("user_id", userId);
                    purchaseParam.put("receipt_type", "");
                    // 집계표 금액은 판가 (원가 사본은 저장 메서드가 판가 / (1 + 이익률)로 맞춘다)
                    purchaseParam.put("amount_basis", "sale");
                    accountService.AccountPurchaseSave(purchaseParam);
                }
            } catch (Exception e) {
                System.err.println("[syncTallySheet] 실패: " + saleDate + " type=" + typeStr + " / " + e.getMessage());
            }
        }
    }

    /*
     * part : 운영
     * method : TallySheetNoteSave
     * comment : 급식사업부 -> 운영관리 -> 집계표 메모 저장
     */
    @PostMapping("Operate/TallySheetNoteSave")
    private String TallySheetNoteSave(@RequestBody Map<String, Object> paramMap) {
        int digits = 2;
        String monthString = String.valueOf(paramMap.get("month"));
        int monthValue = Integer.parseInt(monthString);
        String formattedNumber = String.format("%0" + digits + "d", monthValue);
        paramMap.put("month", formattedNumber);

        Object noteValue = paramMap.get("note");
        paramMap.put("note", noteValue == null ? "" : noteValue.toString());

        int iResult = operateService.TallySheetNoteSave(paramMap);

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
     * part : 운영
     * method : TallySheetWeekOverList
     * comment : 급식사업부 -> 운영관리 -> 집계표 주차별 식자재 예산 초과 사유·개선 계획 조회
     */
    @GetMapping("/Operate/TallySheetWeekOverList")
    public String TallySheetWeekOverList(@RequestParam Map<String, Object> paramMap) {
        // 월은 2자리 문자열('01'~'12')로 저장되어 있어 같은 형식으로 맞춤
        paramMap.put("month", String.format("%02d", Integer.parseInt(String.valueOf(paramMap.get("month")))));
        List<Map<String, Object>> resultList = operateService.TallySheetWeekOverList(paramMap);
        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : TallySheetWeekOverSave
     * comment : 급식사업부 -> 운영관리 -> 집계표 주차별 식자재 예산 초과 사유·개선 계획 저장
     *           작성기한(해당 주 일요일, 주차 시작 주 월요일 + 6일)까지만 저장 가능
     */
    @PostMapping("Operate/TallySheetWeekOverSave")
    public String TallySheetWeekOverSave(@RequestBody Map<String, Object> paramMap) {
        JsonObject obj = new JsonObject();
        try {
            String accountId = String.valueOf(paramMap.getOrDefault("account_id", "")).trim();
            LocalDate startDt = LocalDate.parse(String.valueOf(paramMap.get("start_dt")));
            LocalDate endDt = LocalDate.parse(String.valueOf(paramMap.get("end_dt")));
            int weekNo = Integer.parseInt(String.valueOf(paramMap.get("week_no")));
            int monthValue = Integer.parseInt(String.valueOf(paramMap.get("month")));
            if (accountId.isEmpty() || weekNo < 1) throw new IllegalArgumentException();

            // 작성 가능 기한: 해당 주 일요일(주차 시작 주 월요일 + 6일)까지
            LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));
            LocalDate deadline = startDt.minusDays(startDt.getDayOfWeek().getValue() - 1).plusDays(6);
            if (today.isAfter(deadline)) {
                obj.addProperty("code", 400);
                obj.addProperty("message", "작성 기간이 아닙니다. (작성기한 " + deadline + ")");
                return obj.toString();
            }

            paramMap.put("account_id", accountId);
            paramMap.put("month", String.format("%02d", monthValue));
            paramMap.put("week_no", weekNo);
            Object reason = paramMap.get("over_reason");
            Object plan = paramMap.get("fix_plan");
            paramMap.put("over_reason", reason == null ? "" : reason.toString());
            paramMap.put("fix_plan", plan == null ? "" : plan.toString());

            int iResult = operateService.TallySheetWeekOverSave(paramMap);
            obj.addProperty("code", iResult > 0 ? 200 : 400);
            obj.addProperty("message", iResult > 0 ? "성공" : "실패");
        } catch (Exception e) {
            obj.addProperty("code", 400);
            obj.addProperty("message", "요청값이 올바르지 않습니다.");
        }
        return obj.toString();
    }

    /*
     * part : 운영
     * method : PropertiesSave
     * comment : 급식사업부 -> 운영관리 -> 기물리스트 저장
     */
    @PostMapping("Operate/PropertiesSave")
    private String PropertiesSave(@RequestBody List<Map<String, Object>> paramList) {

        int iResult = 0;

        for (Map<String, Object> paramMap : paramList) {
            iResult += operateService.PropertiesSave(paramMap);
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
     * part : 운영
     * method : AccountPropertiesList
     * comment : 급식사업부 -> 운영관리 -> 기물리스트 조회
     */
    @GetMapping("Operate/PropertiesList")
    public String AccountPropertiesList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.PropertiesList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : HolidayList
     * comment : 공휴일 목록 조회 (year, month 파라미터)
     */
    @GetMapping("Operate/HolidayList")
    public String HolidayList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.HolidayList(paramMap);
        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : AccountPropertiesList
     * comment : 급식사업부 -> 운영관리 -> 위생관리 조회
     */
    @GetMapping("Operate/HygieneList")
    public String HygieneList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.HygieneList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : saveFile
     * comment : 급식사업부 -> 운영관리 -> 파일업로드
     */
    @PostMapping("Operate/OperateImgUpload")
    private String saveFile(@RequestParam("file") MultipartFile file,
            @RequestParam("type") String type,
            @RequestParam("gubun") String gubun,
            @RequestParam("folder") String folder) throws IOException {

        if (fileStorageService != null) {
            String s3Path = fileStorageService.upload(file, type, gubun, folder);
            JsonObject s3Result = new JsonObject();
            s3Result.addProperty("code", 200);
            s3Result.addProperty("message", "성공");
            s3Result.addProperty("image_path", s3Path);
            return s3Result.toString();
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

        JsonObject obj = new JsonObject();

        if (!resultPath.isEmpty()) {
            obj.addProperty("code", 200);
            obj.addProperty("message", "성공");
            obj.addProperty("image_path", resultPath);
        } else {
            obj.addProperty("code", 400);
            obj.addProperty("message", "실패");
        }

        return obj.toString();
        // businessService.insertOrUpdateFile(paramMap);
    }

    /*
     * part : 운영
     * method : HygieneSave
     * comment : 급식사업부 -> 운영관리 -> 위생관리 저장
     */
    @PostMapping({"Operate/HygieneInspectionSave", "Operate/HygieneSave"})
    public Map<String, Object> saveHygieneInspections(@RequestBody List<Map<String, Object>> rows) {
        try {
            operateService.saveHygieneInspections(rows);
            return Map.of("code", 200, "message", "저장되었습니다.");
        } catch (IllegalArgumentException ex) {
            return Map.of("code", 400, "message", ex.getMessage());
        }
    }

    /*
     * part : 운영
     * method : BranchUploadList
     * comment : 현장관리 -> 지점업로드 식단표·식판 사진 조회 (start_date~end_date 기간 또는 연월, account_id 없으면 전체 거래처)
     */
    @GetMapping("Operate/BranchUploadList")
    public String BranchUploadList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = operateService.BranchUploadList(paramMap);
        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : BranchUploadSave
     * comment : 현장관리 -> 지점업로드 거래처·일자별 식단표/식판 사진 경로 저장 (구분은 일일 고정, 같은 건이 있으면 보낸 파일만 교체)
     */
    @PostMapping("Operate/BranchUploadSave")
    public String BranchUploadSave(@RequestBody Map<String, Object> paramMap) {
        JsonObject obj = new JsonObject();

        // 거래처·급식일자·구분은 한 건을 구분하는 필수값
        String accountId = String.valueOf(paramMap.getOrDefault("account_id", "")).trim();
        String mealDate = String.valueOf(paramMap.getOrDefault("meal_date", "")).trim();
        String mealType = String.valueOf(paramMap.getOrDefault("meal_type", "")).trim();
        if (accountId.isEmpty() || mealDate.isEmpty() || !"일일".equals(mealType)) {
            obj.addProperty("code", 400);
            obj.addProperty("message", "거래처, 급식일자, 구분을 확인해 주세요.");
            return obj.toString();
        }

        int iResult = operateService.BranchUploadSave(paramMap);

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
     * part : 운영
     * method : BranchUploadCommentSave
     * comment : 현장관리 -> 지점업로드 식판 사진에 영양사가 남기는 코멘트 저장
     *           (구분: 테마특식·메뉴개발·기타, 내용 최대 1000자, 구분·내용을 모두 비우면 코멘트 삭제, 식판 사진이 있는 날만 저장)
     */
    @PostMapping("Operate/BranchUploadCommentSave")
    public String BranchUploadCommentSave(@RequestBody Map<String, Object> paramMap) {
        JsonObject obj = new JsonObject();

        // 요청값 (null은 빈 문자열로 맞춤)
        String accountId = paramMap.get("account_id") == null ? "" : String.valueOf(paramMap.get("account_id")).trim();
        String mealDate = paramMap.get("meal_date") == null ? "" : String.valueOf(paramMap.get("meal_date")).trim();
        String mealType = paramMap.get("meal_type") == null ? "" : String.valueOf(paramMap.get("meal_type")).trim();
        String commentType = paramMap.get("plate_comment_type") == null ? "" : String.valueOf(paramMap.get("plate_comment_type")).trim();
        String comment = paramMap.get("plate_comment") == null ? "" : String.valueOf(paramMap.get("plate_comment")).trim();

        // 거래처·급식일자·구분은 한 건을 구분하는 필수값
        if (accountId.isEmpty() || mealDate.isEmpty() || !"일일".equals(mealType)) {
            obj.addProperty("code", 400);
            obj.addProperty("message", "거래처, 급식일자, 구분을 확인해 주세요.");
            return obj.toString();
        }
        // 코멘트가 있으면 구분은 정해진 3가지 중 하나, 내용은 1000자 이내
        if (!comment.isEmpty() && !List.of("테마특식", "메뉴개발", "기타").contains(commentType)) {
            obj.addProperty("code", 400);
            obj.addProperty("message", "코멘트 구분을 선택해 주세요.");
            return obj.toString();
        }
        if (comment.length() > 1000) {
            obj.addProperty("code", 400);
            obj.addProperty("message", "코멘트는 1000자까지 입력할 수 있습니다.");
            return obj.toString();
        }

        paramMap.put("plate_comment_type", comment.isEmpty() ? "" : commentType);
        paramMap.put("plate_comment", comment);

        int iResult = operateService.BranchUploadCommentSave(paramMap);

        if (iResult > 0) {
            obj.addProperty("code", 200);
            obj.addProperty("message", "성공");
        } else {
            obj.addProperty("code", 400);
            obj.addProperty("message", "식판 사진이 등록된 날에만 코멘트를 남길 수 있습니다.");
        }

        return obj.toString();
    }

    /*
     * part : 인사
     * method : ContractList
     * comment : 근로계약서 -> 계약서 현황 목록 조회 (account_id, status, name 조건, 삭제 건 제외)
     */
    @GetMapping("Operate/ContractList")
    public String ContractList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = operateService.ContractList(paramMap);
        return new Gson().toJson(resultList);
    }

    /*
     * part : 인사
     * method : ContractDetail
     * comment : 근로계약서 -> 계약서 1건 상세 조회 (ERP 작성 화면 불러오기용, 주민등록번호는 직원 정보에서 조회)
     */
    @GetMapping("Operate/ContractDetail")
    public String ContractDetail(@RequestParam Map<String, Object> paramMap) {
        // 본사 계약서는 인사팀·개발팀이 아니면 없는 계약서와 같게 빈 값 반환
        Map<String, Object> result = operateService.isContractHeadOfficeDenied(paramMap) ? null
                : operateService.ContractDetail(paramMap);
        return new Gson().toJson(result == null ? new HashMap<>() : result);
    }

    /*
     * part : 인사
     * method : ContractSave
     * comment : 근로계약서 -> 계약서 저장 (contract_id 없으면 신규, 있으면 수정 / 서명완료 건은 수정 불가)
     */
    @PostMapping("Operate/ContractSave")
    public String ContractSave(@RequestBody Map<String, Object> paramMap) {
        if (operateService.isContractHeadOfficeDenied(paramMap)) return contractHeadOfficeDenied();
        JsonObject obj = new JsonObject();

        String error = normalizeContract(paramMap);
        if (error != null) {
            obj.addProperty("code", 400);
            obj.addProperty("message", error);
            return obj.toString();
        }

        // 저장 전에 contract_id가 없으면 신규 등록 (신규만 근로자에게 앱 알림)
        Object beforeId = paramMap.get("contract_id");
        boolean isNew = beforeId == null || String.valueOf(beforeId).trim().isEmpty();

        int iResult = operateService.ContractSave(paramMap);

        if (iResult > 0) {
            obj.addProperty("code", 200);
            obj.addProperty("message", "성공");
            obj.addProperty("contract_id", String.valueOf(paramMap.get("contract_id")));
            if (isNew) {
                obj.addProperty("push_count", operateService.ContractPushNotify(List.of(paramMap.get("contract_id"))));
            }
        } else {
            obj.addProperty("code", 400);
            obj.addProperty("message", "저장하지 못했습니다. 서명이 완료됐거나 회수된 계약서는 수정할 수 없습니다.");
        }

        return obj.toString();
    }

    /*
     * part : 인사
     * method : ContractBulkSave
     * comment : 근로계약서 -> 요양원 일괄 작성 (공통 계약 조건 + 대상자 목록을 한 번에 신규 등록, 한 명이라도 실패하면 전체 취소)
     *           요청: 공통 입력값 + targets [{ member_id, member_type, name, rrn, address, job_name }]
     */
    @SuppressWarnings("unchecked")
    @PostMapping("Operate/ContractBulkSave")
    public String ContractBulkSave(@RequestBody Map<String, Object> paramMap) {
        JsonObject obj = new JsonObject();

        Object targetsObj = paramMap.remove("targets");
        List<Map<String, Object>> targets = targetsObj instanceof List ? (List<Map<String, Object>>) targetsObj : List.of();
        if (targets.isEmpty()) {
            obj.addProperty("code", 400);
            obj.addProperty("message", "계약서를 만들 대상자를 선택해 주세요.");
            return obj.toString();
        }

        // 대상자마다 공통 입력값에 개인 정보(성명·주민번호·주소·종사업무)를 덮어써 계약서 1건 구성
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> target : targets) {
            Map<String, Object> row = new HashMap<>(paramMap);
            row.putAll(target);
            row.remove("contract_id");
            // 권한 확인은 공통 값의 로그인 사용자 기준
            row.put("user_id", paramMap.get("user_id"));
            if (operateService.isContractHeadOfficeDenied(row)) return contractHeadOfficeDenied();
            String error = normalizeContract(row);
            if (error != null) {
                obj.addProperty("code", 400);
                obj.addProperty("message", "[" + row.get("name") + "] " + error);
                return obj.toString();
            }
            rows.add(row);
        }

        try {
            int count = operateService.ContractBulkSave(rows);
            obj.addProperty("code", 200);
            obj.addProperty("message", "성공");
            obj.addProperty("count", count);
            // 등록된 계약서마다 근로자에게 앱 알림 (트랜잭션이 끝난 뒤 발송)
            List<Object> ids = new ArrayList<>();
            for (Map<String, Object> row : rows) ids.add(row.get("contract_id"));
            obj.addProperty("push_count", operateService.ContractPushNotify(ids));
        } catch (Exception e) {
            e.printStackTrace();
            obj.addProperty("code", 500);
            obj.addProperty("message", "일괄 저장 중 오류가 발생해 저장하지 않았습니다.");
        }
        return obj.toString();
    }

    // 인사팀·개발팀이 아닌 사용자가 본사 계약서를 다루려 할 때의 응답
    private String contractHeadOfficeDenied() {
        JsonObject obj = new JsonObject();
        obj.addProperty("code", 403);
        obj.addProperty("message", "본사 직원 계약서는 인사팀과 개발팀만 사용할 수 있습니다.");
        return obj.toString();
    }

    // 근로계약서 저장 전 필수값 확인과 입력값 정리 (문제가 있으면 안내 문구, 정상이면 null 반환)
    private String normalizeContract(Map<String, Object> paramMap) {
        // 거래처·직원·성명·계약 시작일은 계약서 1건을 구성하는 필수값
        String accountId = String.valueOf(paramMap.getOrDefault("account_id", "")).trim();
        String memberId = String.valueOf(paramMap.getOrDefault("member_id", "")).trim();
        String name = String.valueOf(paramMap.getOrDefault("name", "")).trim();
        String startDt = String.valueOf(paramMap.getOrDefault("contract_start_dt", "")).trim();
        String kind = String.valueOf(paramMap.getOrDefault("contract_kind", "")).trim();
        if (accountId.isEmpty() || memberId.isEmpty() || name.isEmpty() || startDt.isEmpty()
                || !("정규직".equals(kind) || "계약직".equals(kind))) {
            return "거래처, 직원, 성명, 계약 시작일, 계약 구분을 확인해 주세요.";
        }

        // 근로자 구분 (직원: tb_account_members, 파출: tb_account_members_dispatch, 없으면 직원)
        String memberType = String.valueOf(paramMap.getOrDefault("member_type", "")).trim();
        if (memberType.isEmpty() || "null".equals(memberType)) memberType = "직원";
        if (!("직원".equals(memberType) || "파출".equals(memberType))) {
            return "근로자 구분을 확인해 주세요.";
        }
        paramMap.put("member_type", memberType);

        // 작성 화면을 열어 둔 사이 채용취소된 사람에게 계약서가 나가지 않도록 저장 직전에 확인
        if ("직원".equals(memberType) && operateService.isContractRecCanceled(memberId)) {
            return "채용취소된 인원이라 계약서를 저장할 수 없습니다.";
        }

        if ("파출".equals(memberType)) {
            for (String key : List.of("start_time", "end_time")) {
                Object raw = paramMap.get(key);
                if (raw == null || String.valueOf(raw).isBlank()) continue;
                String value = String.valueOf(raw).trim();
                if (!value.matches("([01]?\\d|2[0-3]):[0-5]?\\d(:[0-5]\\d)?")) {
                    return "근로 시작·종료 시각의 시와 분을 확인해 주세요.";
                }
                String[] parts = value.split(":");
                paramMap.put(key, String.format(java.util.Locale.ROOT, "%02d:%02d",
                        Integer.parseInt(parts[0]), Integer.parseInt(parts[1])));
            }
        }

        // 파출 전용 조건은 계약서에 저장해 이후 열람과 서명에서도 같은 값을 사용한다.
        Object dispatchTerms = paramMap.remove("dispatch_terms");
        if ("파출".equals(memberType) && dispatchTerms instanceof Map<?, ?> values) {
            JsonObject terms = new JsonObject();
            for (String key : List.of("phone", "duration_count", "duration_unit", "work_cycle", "weekly_holiday", "break_am_minutes",
                    "break_pm_minutes", "separate_breaks", "wage_unit", "bonus", "allowance", "allowance_name1",
                    "allowance_pay1", "allowance_name2", "allowance_pay2", "pay_cycle", "pay_day", "pay_method")) {
                if (!(values.get(key) instanceof String value)) continue;
                value = value.trim();
                if (value.length() > 100) return "파출 계약 조건은 항목별로 100자까지 입력해 주세요.";
                if (key.startsWith("allowance_pay") && !value.isEmpty()) {
                    value = value.replace(",", "");
                    if (!value.matches("[0-9]{1,10}")) return "기타 수당 금액을 확인해 주세요.";
                }
                if ("duration_count".equals(key) && !value.isEmpty() && !value.matches("[0-9]{1,3}")) {
                    return "계약기간의 일·주·월 수를 확인해 주세요.";
                }
                if (key.startsWith("break_") && !value.isEmpty() && !value.matches("[0-9]{1,3}")) {
                    return "휴게시간을 분 단위로 입력해 주세요.";
                }
                terms.addProperty(key, value);
            }
            paramMap.put("dispatch_terms", terms.toString());
        } else if ("직원".equals(memberType) && dispatchTerms instanceof Map<?, ?> values && "시".equals(values.get("wage_unit"))) {
            // 시급제 직원은 임금 단위만 저장하고 시급 금액은 base_pay에 저장한다 (월급제는 NULL)
            paramMap.put("dispatch_terms", "{\"wage_unit\":\"시\"}");
        }

        // 수기 입력 주민등록번호 (빈 값은 NULL → 직원·파출 정보의 주민번호 사용)
        String rrn = String.valueOf(paramMap.getOrDefault("rrn", "")).trim();
        if (rrn.length() > 50) {
            return "주민등록번호를 확인해 주세요.";
        }
        paramMap.put("rrn", rrn.isEmpty() || "null".equals(rrn) ? null : rrn);

        // 빈 문자열·콤마가 섞인 숫자 입력값을 DB 숫자 컬럼에 맞게 정리 (빈 값은 NULL)
        String[] numberKeys = {
            "day_work_hours", "month_work_hours", "week_work_days", "break_hours",
            "ot_hours", "night_hours", "holiday_hours",
            "total_pay", "base_pay", "meal_pay", "car_pay", "child_pay",
            "annual_leave_pay", "ot_pay", "holiday_pay", "night_pay", "probation_months"
        };
        for (String key : numberKeys) {
            String value = String.valueOf(paramMap.getOrDefault(key, "")).replace(",", "").trim();
            paramMap.put(key, value.isEmpty() || "null".equals(value) ? null : value);
        }
        // 숫자 입력칸별 허용 범위 확인 (DB 컬럼 DECIMAL·INT 범위를 넘거나 숫자가 아니면 어떤 칸인지 안내)
        // 항목: {컬럼, 화면 이름, 최대값, 단위}  주 근무일수만 업무 기준 0~7일, 나머지는 DB 컬럼 최대값
        String[][] numberRanges = {
            { "day_work_hours", "1일 소정근로시간", "999.999999", "시간" },
            { "month_work_hours", "1개월 소정근로시간", "99999.999999", "시간" },
            { "week_work_days", "주 근무일수", "7", "일" },
            { "break_hours", "휴게시간", "99.999999", "시간" },
            { "ot_hours", "연장근로시간", "9999.999999", "시간" },
            { "night_hours", "야간근로시간", "9999.999999", "시간" },
            { "holiday_hours", "휴일근로시간", "9999.999999", "시간" },
            { "base_pay", "기본급", "2147483647", "원" },
            { "meal_pay", "식대보조비", "2147483647", "원" },
            { "car_pay", "차량유지비", "2147483647", "원" },
            { "child_pay", "육아수당", "2147483647", "원" },
            { "annual_leave_pay", "연차수당", "2147483647", "원" },
            { "ot_pay", "연장수당", "2147483647", "원" },
            { "holiday_pay", "휴일수당", "2147483647", "원" },
            { "night_pay", "야간수당", "2147483647", "원" },
            { "total_pay", "월급여액", "2147483647", "원" },
            { "probation_months", "수습기간", "2147483647", "개월" },
        };
        for (String[] range : numberRanges) {
            Object value = paramMap.get(range[0]);
            if (value == null) continue;
            String guide = range[1] + " 값을 확인해 주세요. (입력값: " + value + ", 최대 " + range[2] + range[3] + ")";
            try {
                double number = Double.parseDouble(String.valueOf(value));
                double max = Double.parseDouble(range[2]);
                // 주 근무일수는 0~7일, 나머지는 DB 컬럼이 담을 수 있는 범위(±최대값)
                boolean outOfRange = "week_work_days".equals(range[0]) ? number < 0 || number > max : Math.abs(number) > max;
                if (outOfRange) return guide;
            } catch (NumberFormatException e) {
                return guide;
            }
        }
        // 휴게 시간대 (HH:MM, 빈 값은 NULL, 2차는 휴게 2회일 때만)
        for (String key : new String[] { "break_start1", "break_end1", "break_start2", "break_end2" }) {
            String value = String.valueOf(paramMap.getOrDefault(key, "")).trim();
            if (value.isEmpty() || "null".equals(value)) {
                paramMap.put(key, null);
            } else if (!value.matches("([01]?\\d|2[0-3]):[0-5]\\d")) {
                return "휴게 시간대를 확인해 주세요. (예: 12:00, 입력값: " + value + ")";
            } else {
                paramMap.put(key, value);
            }
        }
        // 날짜 빈 값은 NULL (정규직 종료일)
        for (String key : new String[] { "contract_end_dt" }) {
            String value = String.valueOf(paramMap.getOrDefault(key, "")).trim();
            paramMap.put(key, value.isEmpty() || "null".equals(value) ? null : value);
        }
        // 작성일자 (ERP 입력값, 기본은 실입사일 전날 / 비우면 근로자가 앱에서 서명한 날짜로 채움)
        String contractDt = String.valueOf(paramMap.getOrDefault("contract_dt", "")).trim();
        if (contractDt.isEmpty() || "null".equals(contractDt)) {
            paramMap.put("contract_dt", null);
        } else if (!contractDt.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return "작성일자를 확인해 주세요. (입력값: " + contractDt + ")";
        } else {
            paramMap.put("contract_dt", contractDt);
        }
        return null;
    }

    /*
     * part : 앱
     * method : AppPushTokenSave
     * comment : 앱 -> 로그인한 기기의 푸시 토큰 저장 (요청: push_token, login_type staff/cook, user_id 또는 account_id·user_name·phone_last4, platform, device_name)
     */
    @PostMapping("Operate/AppPushTokenSave")
    public String AppPushTokenSave(@RequestBody Map<String, Object> paramMap) {
        JsonObject obj = new JsonObject();

        String token = String.valueOf(paramMap.getOrDefault("push_token", "")).trim();
        String loginType = String.valueOf(paramMap.getOrDefault("login_type", "")).trim();
        boolean validToken = token.length() <= 255
                && (token.startsWith("ExponentPushToken[") || token.startsWith("ExpoPushToken["));
        if (!validToken || !("staff".equals(loginType) || "cook".equals(loginType))) {
            obj.addProperty("code", 400);
            obj.addProperty("message", "푸시 토큰 또는 로그인 구분을 확인해 주세요.");
            return obj.toString();
        }

        // 로그인 구분별로 쓰지 않는 식별값은 비움 (staff: user_id, cook: account_id·user_name·phone_last4)
        Map<String, Object> param = new HashMap<>();
        param.put("push_token", token);
        param.put("login_type", loginType);
        param.put("user_id", "staff".equals(loginType) ? trimOrNull(paramMap.get("user_id"), 100) : null);
        param.put("account_id", "cook".equals(loginType) ? trimOrNull(paramMap.get("account_id"), 100) : null);
        param.put("user_name", "cook".equals(loginType) ? trimOrNull(paramMap.get("user_name"), 50) : null);
        String last4 = "cook".equals(loginType) ? String.valueOf(paramMap.getOrDefault("phone_last4", "")).trim() : "";
        param.put("phone_last4", last4.length() > 4 ? last4.substring(0, 4) : last4);
        param.put("platform", trimOrNull(paramMap.get("platform"), 10));
        param.put("device_name", trimOrNull(paramMap.get("device_name"), 200));

        operateService.AppPushTokenSave(param);
        obj.addProperty("code", 200);
        obj.addProperty("message", "성공");
        return obj.toString();
    }

    /*
     * part : 앱
     * method : AppPushTokenDelete
     * comment : 앱 -> 로그아웃한 기기의 푸시 토큰 삭제 (요청: push_token)
     */
    @PostMapping("Operate/AppPushTokenDelete")
    public String AppPushTokenDelete(@RequestBody Map<String, Object> paramMap) {
        JsonObject obj = new JsonObject();
        operateService.AppPushTokenDelete(paramMap);
        obj.addProperty("code", 200);
        obj.addProperty("message", "성공");
        return obj.toString();
    }

    // 요청 문자열 값 정리 (앞뒤 공백 제거, 빈 값은 null, 최대 길이까지 자름)
    private String trimOrNull(Object value, int maxLength) {
        String text = value == null ? "" : String.valueOf(value).trim();
        if (text.isEmpty() || "null".equals(text)) return null;
        return text.length() > maxLength ? text.substring(0, maxLength) : text;
    }

    /*
     * part : 인사
     * method : ContractViewPdf
     * comment : 근로계약서 -> ERP 계약서 보기 PDF (서명 완료 건은 서명본, 서명 전 건은 현재 조항 양식으로 생성)
     */
    @GetMapping("Operate/ContractViewPdf")
    public ResponseEntity<byte[]> ContractViewPdf(@RequestParam Map<String, Object> paramMap) {
        // 본사 계약서는 인사팀·개발팀만 열람
        if (operateService.isContractHeadOfficeDenied(paramMap)) {
            return ResponseEntity.notFound().build();
        }
        byte[] pdf = operateService.ContractViewPdf(paramMap);
        if (pdf == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).body(pdf);
    }

    /*
     * part : 인사
     * method : ContractTemplate
     * comment : 근로계약서 -> 구분별 조항 양식 조회 (1 법인 / 2 개인 / 3 법인 파출)
     */
    @GetMapping("Operate/ContractTemplate")
    public String ContractTemplate(@RequestParam(value = "cor_type", required = false) String corType) {
        int type = OperateService.templateType(corType);
        Map<String, Object> template = operateService.ContractTemplate(type);
        JsonObject obj = new JsonObject();
        obj.addProperty("template_type", type);
        obj.add("clauses", JsonParser.parseString(String.valueOf(template.get("clauses"))));
        obj.addProperty("mod_dt", template.get("mod_dt") == null ? null : String.valueOf(template.get("mod_dt")));
        obj.addProperty("mod_user_id", template.get("mod_user_id") == null ? null : String.valueOf(template.get("mod_user_id")));
        obj.addProperty("unsigned_count", ((Number) template.get("unsigned_count")).intValue());
        return obj.toString();
    }

    /*
     * part : 인사
     * method : ContractTemplateSave
     * comment : 근로계약서 -> 구분별 조항 양식 저장 (1 법인 / 2 개인 / 3 법인 파출)
     */
    @PostMapping("Operate/ContractTemplateSave")
    public String ContractTemplateSave(@RequestBody Map<String, Object> paramMap) {
        JsonObject obj = new JsonObject();

        // 조항마다 제목은 필수, 본문은 문자열로 정리해서 [{title, body}] JSON으로 저장
        JsonArray clauses = new JsonArray();
        Object list = paramMap.get("clauses");
        if (list instanceof List<?> rows) {
            for (Object item : rows) {
                if (!(item instanceof Map<?, ?> clause)) continue;
                String title = String.valueOf(clause.get("title") == null ? "" : clause.get("title")).trim();
                String body = String.valueOf(clause.get("body") == null ? "" : clause.get("body")).replace("\r", "");
                if (title.isEmpty()) {
                    obj.addProperty("code", 400);
                    obj.addProperty("message", "조항 제목이 비어 있습니다.");
                    return obj.toString();
                }
                JsonObject row = new JsonObject();
                row.addProperty("title", title);
                row.addProperty("body", body);
                clauses.add(row);
            }
        }
        if (clauses.size() == 0) {
            obj.addProperty("code", 400);
            obj.addProperty("message", "조항이 하나 이상 있어야 합니다.");
            return obj.toString();
        }

        Map<String, Object> param = new HashMap<>();
        param.put("clauses", clauses.toString());
        param.put("user_id", paramMap.get("user_id"));
        param.put("cor_type", OperateService.templateType(paramMap.get("cor_type")));
        int iResult = operateService.ContractTemplateSave(param);

        obj.addProperty("code", iResult > 0 ? 200 : 400);
        obj.addProperty("message", iResult > 0 ? "성공" : "저장하지 못했습니다.");
        return obj.toString();
    }

    /*
     * part : 인사
     * method : ContractRecMemberList
     * comment : 근로계약서 -> 선택한 요양원의 채용 진행중 인원 목록 (account_id, 직원관리에 재직 중인 사람 제외)
     */
    @GetMapping("Operate/ContractRecMemberList")
    public String ContractRecMemberList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = operateService.ContractRecMemberList(paramMap);
        return new Gson().toJson(resultList);
    }

    /*
     * part : 인사
     * method : ContractHeadOfficeMemberList
     * comment : 근로계약서 -> 본사 직원 목록 (대표·퇴사·미승인 계정 제외, 인사팀·개발팀만 조회)
     */
    @GetMapping("Operate/ContractHeadOfficeMemberList")
    public String ContractHeadOfficeMemberList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = operateService.isContractHeadOfficeManager(paramMap)
                ? operateService.ContractHeadOfficeMemberList(paramMap) : new ArrayList<>();
        return new Gson().toJson(resultList);
    }

    /*
     * part : 인사
     * method : ContractDispatchMemberList
     * comment : 근로계약서 -> 선택한 요양원의 파출 직원 목록 (account_id, 퇴사 제외, 기준월 최신순)
     */
    @GetMapping("Operate/ContractDispatchMemberList")
    public String ContractDispatchMemberList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = operateService.ContractDispatchMemberList(paramMap);
        return new Gson().toJson(resultList);
    }

    /*
     * part : 인사
     * method : ContractPushResend
     * comment : 근로계약서 -> 서명 전 계약서의 근로자에게 "근로계약서 도착" 앱 알림 다시 보내기 (요청: contract_id, 응답: push_count 발송 기기 수)
     */
    @PostMapping("Operate/ContractPushResend")
    public String ContractPushResend(@RequestBody Map<String, Object> paramMap) {
        if (operateService.isContractHeadOfficeDenied(paramMap)) return contractHeadOfficeDenied();
        JsonObject obj = new JsonObject();
        Object contractId = paramMap.get("contract_id");
        if (contractId == null || String.valueOf(contractId).isBlank()) {
            obj.addProperty("code", 400);
            obj.addProperty("message", "계약서를 선택해 주세요.");
            return obj.toString();
        }
        obj.addProperty("code", 200);
        obj.addProperty("push_count", operateService.ContractPushNotify(List.of(contractId)));
        return obj.toString();
    }

    /*
     * part : 인사
     * method : ContractDelete
     * comment : 근로계약서 -> 계약서 삭제 처리 (del_yn = 'Y', 서명완료 건은 삭제 불가)
     */
    @PostMapping("Operate/ContractDelete")
    public String ContractDelete(@RequestBody Map<String, Object> paramMap) {
        if (operateService.isContractHeadOfficeDenied(paramMap)) return contractHeadOfficeDenied();
        JsonObject obj = new JsonObject();

        int iResult = operateService.ContractDelete(paramMap);

        if (iResult > 0) {
            obj.addProperty("code", 200);
            obj.addProperty("message", "성공");
        } else {
            // 처리되지 않은 이유를 다시 조회해 구분 (없으면 이미 회수된 건, 있으면 그 사이 서명완료된 건)
            obj.addProperty("code", 400);
            obj.addProperty("message", operateService.ContractDetail(paramMap) == null
                    ? "이미 회수된 계약서입니다."
                    : "근로자가 이미 서명을 완료한 계약서라 회수할 수 없습니다.");
        }

        return obj.toString();
    }

    /*
     * part : 앱
     * method : AppContractList
     * comment : 앱 전자계약 -> 로그인한 본인의 계약서 목록 (영양사: user_id → ERP 계정의 거래처 + 이름, 조리사/조리원: account_id + user_name + phone_last4)
     */
    @GetMapping("Operate/AppContractList")
    public String AppContractList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = operateService.AppContractList(paramMap);
        return new Gson().toJson(resultList);
    }

    /*
     * part : 앱
     * method : AppContractUnsignedCount
     * comment : 앱 홈 -> 서명 전 본인 계약서 수 (푸시 알림 대상과 같은 본인 기준, 주민번호 확인 없이 건수만 반환)
     */
    @GetMapping("Operate/AppContractUnsignedCount")
    public String AppContractUnsignedCount(@RequestParam Map<String, Object> paramMap) {
        JsonObject obj = new JsonObject();
        obj.addProperty("count", operateService.AppContractUnsignedCount(paramMap));
        return obj.toString();
    }

    /*
     * part : 앱
     * method : AppContractHtml
     * comment : 앱 전자계약 -> 본인 계약서를 엑셀 양식과 같은 HTML로 반환 (처음 열면 확인 상태로 변경)
     */
    @GetMapping("Operate/AppContractHtml")
    public String AppContractHtml(@RequestParam Map<String, Object> paramMap) {
        JsonObject obj = new JsonObject();

        Map<String, Object> contract = operateService.AppContractHtml(paramMap);
        if (contract == null) {
            obj.addProperty("code", 404);
            obj.addProperty("message", "계약서를 찾을 수 없습니다.");
            return obj.toString();
        }

        obj.addProperty("code", 200);
        obj.addProperty("html", (String) contract.get("html"));
        // 서명 전 계약서의 내용 지문 (앱이 서명할 때 그대로 다시 보냄)
        obj.addProperty("content_version", (String) contract.get("content_version"));
        return obj.toString();
    }

    /*
     * part : 앱
     * method : AppContractSign
     * comment : 앱 전자계약 -> 근로자 동의·손가락 서명 저장 (서명 이미지를 넣은 PDF 생성·저장, 서명완료 처리)
     */
    @PostMapping("Operate/AppContractSign")
    public String AppContractSign(@RequestBody Map<String, Object> paramMap, HttpServletRequest request) {
        JsonObject obj = new JsonObject();

        // 계약 내용 동의·전자문서 교부 동의와 서명 이미지(PNG)는 필수
        String signImage = String.valueOf(paramMap.getOrDefault("sign_image", ""));
        if (!"Y".equals(paramMap.get("agree_yn")) || !signImage.startsWith("data:image/png;base64,")) {
            obj.addProperty("code", 400);
            obj.addProperty("message", "동의 항목과 서명을 확인해 주세요.");
            return obj.toString();
        }

        // 서명 요청 IP (프록시를 거치면 X-Forwarded-For 첫 번째 값)
        String forwarded = request.getHeader("X-Forwarded-For");
        String ip = forwarded != null && !forwarded.isBlank() ? forwarded.split(",")[0].trim() : request.getRemoteAddr();
        paramMap.put("sign_ip", ip.length() > 45 ? ip.substring(0, 45) : ip);
        String device = String.valueOf(paramMap.getOrDefault("sign_device", ""));
        paramMap.put("sign_device", device.length() > 200 ? device.substring(0, 200) : device);

        try {
            Map<String, Object> result = operateService.AppContractSign(paramMap);
            obj.addProperty("code", (Integer) result.get("code"));
            obj.addProperty("message", String.valueOf(result.get("message")));
        } catch (Exception e) {
            e.printStackTrace();
            obj.addProperty("code", 500);
            obj.addProperty("message", "서명 처리 중 오류가 발생했습니다.");
        }
        return obj.toString();
    }

    /*
     * part : 앱
     * method : AppContractPdf
     * comment : 앱 전자계약 -> 본인 서명본 PDF 내려받기 (본인 확인 조건은 AppContractHtml과 동일)
     */
    @GetMapping("Operate/AppContractPdf")
    public ResponseEntity<InputStreamResource> AppContractPdf(@RequestParam Map<String, Object> paramMap) {
        String pdfPath = operateService.AppContractPdfPath(paramMap);
        if (pdfPath == null) {
            return ResponseEntity.notFound().build();
        }
        return fileStorageService.streamObject(pdfPath, true);
    }

    /*
     * part : 인사
     * method : ContractWebLink
     * comment : 근로계약서 -> 문자로 보낼 웹 서명 링크 열쇠 발급 (7일 유효, 쓸 수 있는 링크가 있으면 그대로 반환)
     */
    @PostMapping("Operate/ContractWebLink")
    public String ContractWebLink(@RequestBody Map<String, Object> paramMap) {
        if (operateService.isContractHeadOfficeDenied(paramMap)) return contractHeadOfficeDenied();
        return new Gson().toJson(operateService.ContractWebLink(paramMap));
    }

    /*
     * part : 웹 서명
     * method : WebContractPage
     * comment : 문자로 받은 링크(/sign/열쇠)를 열면 보이는 서명 화면 (앱 없이 주민번호 앞 6자리 확인 후 열람·서명)
     */
    @GetMapping(value = "sign/{token}", produces = "text/html;charset=UTF-8")
    public String WebContractPage() throws IOException {
        return operateService.WebContractPage();
    }

    /*
     * part : 웹 서명
     * method : WebContractHtml
     * comment : 웹 서명 화면 -> 링크 열쇠·주민번호 앞 6자리 확인 후 계약서 HTML 반환 (응답은 앱 AppContractHtml과 같음)
     */
    @PostMapping("sign/{token}/html")
    public String WebContractHtml(@PathVariable("token") String token, @RequestBody Map<String, Object> paramMap) {
        String denied = webContractDenied(token, paramMap);
        return denied != null ? denied : AppContractHtml(paramMap);
    }

    // 웹 서명 화면의 PDF 다운로드 (브라우저에서 첨부 파일로 저장)
    @PostMapping("sign/{token}/pdf")
    public ResponseEntity<?> WebContractPdf(@PathVariable("token") String token,
            @RequestParam("birth6") String birth6) {
        Map<String, Object> paramMap = new HashMap<>();
        paramMap.put("birth6", birth6);
        Map<String, Object> identification = operateService.WebContractIdentify(token, paramMap);
        int code = ((Number) identification.get("code")).intValue();
        if (code != 200) {
            return ResponseEntity.status(code).cacheControl(CacheControl.noStore())
                    .contentType(new MediaType("text", "plain", java.nio.charset.StandardCharsets.UTF_8))
                    .body(identification.get("message"));
        }
        var download = operateService.WebContractPdf(paramMap);
        if (download == null) {
            return ResponseEntity.notFound().cacheControl(CacheControl.noStore()).build();
        }
        String disposition = ContentDisposition.attachment()
                .filename(download.filename(), java.nio.charset.StandardCharsets.UTF_8)
                .build().toString();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .body(download.pdf());
    }

    /*
     * part : 웹 서명
     * method : WebContractSign
     * comment : 웹 서명 화면 -> 동의·손가락 서명 저장 (본인 확인 후 앱 AppContractSign과 같은 서명 처리)
     */
    @PostMapping("sign/{token}/sign")
    public String WebContractSign(@PathVariable("token") String token, @RequestBody Map<String, Object> paramMap,
            HttpServletRequest request) {
        String denied = webContractDenied(token, paramMap);
        if (denied != null) {
            return denied;
        }
        // 서명 기기 기록: 앱 서명과 구분되게 '웹 링크' + 브라우저 정보
        paramMap.put("sign_device", "웹 링크 / " + paramMap.getOrDefault("sign_device", ""));
        return AppContractSign(paramMap, request);
    }

    // 웹 서명 본인 확인 실패 시 화면에 돌려줄 응답 (통과하면 null)
    private String webContractDenied(String token, Map<String, Object> paramMap) {
        Map<String, Object> result = operateService.WebContractIdentify(token, paramMap);
        if (Integer.valueOf(200).equals(result.get("code"))) {
            return null;
        }
        return new Gson().toJson(result);
    }

    /*
     * part : 인사
     * method : ContractPdf
     * comment : 근로계약서 -> 서명 완료 계약서 PDF 내려받기 (ERP 계약서 현황용)
     */
    @GetMapping("Operate/ContractPdf")
    public ResponseEntity<InputStreamResource> ContractPdf(@RequestParam Map<String, Object> paramMap) {
        // 본사 계약서는 인사팀·개발팀만 내려받기
        String pdfPath = operateService.isContractHeadOfficeDenied(paramMap) ? null
                : operateService.ContractPdfPath(paramMap);
        if (pdfPath == null) {
            return ResponseEntity.notFound().build();
        }
        return fileStorageService.streamObject(pdfPath, true);
    }

    /*
     * part : 운영
     * method : HygieneCategoryList
     * comment : 앱 위생점검 -> 거래처별 카테고리 설정 조회 (account_id)
     */
    @GetMapping("Operate/HygieneCategoryList")
    public String HygieneCategoryList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = operateService.HygieneCategoryList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : HygieneCategorySave
     * comment : 앱 위생점검 -> 거래처 카테고리 목록 전체 저장 ({ account_id, categories: [...] })
     */
    @PostMapping("Operate/HygieneCategorySave")
    public String HygieneCategorySave(@RequestBody Map<String, Object> paramMap) {
        JsonObject obj = new JsonObject();
        Object categories = paramMap.get("categories");

        // 거래처와 카테고리 목록이 없으면 저장하지 않음 (전체 삭제 방지)
        if (paramMap.get("account_id") == null || !(categories instanceof List) || ((List<?>) categories).isEmpty()) {
            obj.addProperty("code", 400);
            obj.addProperty("message", "거래처 또는 카테고리 목록이 없습니다.");
            return obj.toString();
        }

        int iResult = operateService.HygieneCategorySave(paramMap);

        obj.addProperty("code", iResult > 0 ? 200 : 400);
        obj.addProperty("message", iResult > 0 ? "성공" : "실패");
        return obj.toString();
    }

    /*
     * part : 운영
     * method : HygieneCheckList
     * comment : 앱 위생점검 -> 거래처 카테고리별 점검 기록 누적 조회 (account_id)
     */
    @GetMapping("Operate/HygieneCheckList")
    public String HygieneCheckList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = operateService.HygieneCheckList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : HandOverSearch
     * comment : 급식사업부 -> 운영관리 -> 인수인계서 조회
     */
    @GetMapping("Operate/HandOverSearch")
    public String HandOverSearch(@RequestParam Map<String, Object> paramMap) {
        Map<String, Object> resultMap = new HashMap<String, Object>();
        resultMap = operateService.HandOverSearch(paramMap);

        return new Gson().toJson(resultMap);
    }

    /*
     * part : 운영
     * method : HygieneSave
     * comment : 급식사업부 -> 운영관리 -> 인수인계서 저장
     */
    @PostMapping("Operate/HandOverSave")
    private String HandOverSave(@RequestBody Map<String, Object> paramMap) {

        int iResult = 0;

        iResult += operateService.HandOverSave(paramMap);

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
     * part : 운영
     * method : AccountMappingList
     * comment : 급식사업부 -> 운영관리 -> 집계표 Modal 거래처 매핑 조회
     */
    @GetMapping("Operate/AccountMappingList")
    public String AccountMappingList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.AccountMappingList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : AccountMappingListV2
     * comment : 급식사업부 -> 운영관리 -> 집계표 Modal 거래처 매핑 조회 V2
     */
    @GetMapping("Operate/AccountMappingV2List")
    public String AccountMappingV2List(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.AccountMappingV2List(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : AccountMappingSave
     * comment : 급식사업부 -> 운영관리 -> 집계표 Modal 거래처 매핑 저장
     */
    @PostMapping("Operate/AccountMappingSave")
    private String AccountMappingSave(@RequestBody List<Map<String, Object>> paramList) {

        int iResult = 0;

        for (Map<String, Object> paramMap : paramList) {
            iResult += operateService.AccountMappingSave(paramMap);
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
     * part : 운영
     * method : AccountCreateSave
     * comment : 급식사업부 -> 운영관리 -> 집계표, 거래처 관리 Modal 거래처 저장
     */
    @PostMapping("Operate/AccountRetailBusinessSave")
    private String AccountRetailBusinessSave(@RequestBody Map<String, Object> paramMap) {

        int iResult = 0;
        iResult = operateService.AccountRetailBusinessSave(paramMap);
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
     * part : 운영
     * method : AccountCreateSave
     * comment : 급식사업부 -> 운영관리 -> 집계표 Modal 거래처 저장
     */
    @PostMapping("Operate/AccountRetailBusinessSaveV2")
    private String AccountRetailBusinessSaveV2(@RequestBody List<Map<String, Object>> list) {

        int iResult = 0;

        for (Map<String, Object> row : list) {
            iResult += operateService.AccountRetailBusinessSave(row);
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
     * part : 운영
     * method : AccountRetailBusinessList
     * comment : 급식사업부 -> 운영관리 -> 고객사관리 -> 거래처관리 조회
     */
    @GetMapping("Operate/AccountRetailBusinessList")
    public String AccountRetailBusinessList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.AccountRetailBusinessList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : AccountMembersFilesList
     * comment : 급식사업부 -> 운영관리 -> 고객사관리 -> 면허증 및 자격증 조회
     */
    @GetMapping("Operate/AccountMembersFilesList")
    public String AccountMembersFilesList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.AccountMembersFilesList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : AccountMembersFilesList
     * comment : 급식사업부 -> 운영관리 -> 고객사관리 -> 면허증 및 자격증 타입별 조회
     */
    @GetMapping("Operate/AccountTypeForFileList")
    public String AccountTypeForFileList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.AccountTypeForFileList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : AccountMembersFilesSave
     * comment : 급식사업부 -> 운영관리 -> 고객사관리 -> 면허증 및 자격증 저장
     */
    @PostMapping("Operate/AccountMembersFilesSave")
    private String AccountMembersFilesSave(@RequestBody List<Map<String, Object>> list) {

        int iResult = 0;

        for (Map<String, Object> row : list) {
            iResult += operateService.AccountMembersFilesSave(row);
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
     * part : 운영
     * method : AccountSubRestaurantList
     * comment : 급식사업부 -> 운영관리 -> 고객사관리 -> 대체업체 조회
     */
    @GetMapping("Operate/AccountSubRestaurantList")
    public String AccountSubRestaurantList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.AccountSubRestaurantList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : AccountSubRestaurantSave
     * comment : 급식사업부 -> 운영관리 -> 고객사관리 -> 대체업체 저장
     */
    @PostMapping("Operate/AccountSubRestaurantSave")
    private String AccountSubRestaurantSave(@RequestBody List<Map<String, Object>> list) {

        int iResult = 0;

        for (Map<String, Object> row : list) {
            iResult += operateService.AccountSubRestaurantSave(row);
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
     * part : 운영/인사
     * method : AccountMemberWorkSystemList
     * comment : 급식사업부 -> 근무형태 조회
     */
    @GetMapping("Operate/AccountMemberWorkSystemList")
    public String AccountMemberWorkSystemList() {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.AccountMemberWorkSystemList();

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영/인사
     * method : AccountMemberWorkSystemSave
     * comment : 급식사업부 -> 근무형태 저장
     */
    @PostMapping("Operate/AccountMemberWorkSystemSave")
    public String AccountMemberWorkSystemSave(@RequestBody List<Map<String, Object>> list) {

        int iResult = 0;

        for (Map<String, Object> row : list) {
            iResult += operateService.AccountMemberWorkSystemSave(row);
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
     * part : 운영/인사
     * method : AccountMemberWorkSystemDelete
     * comment : 급식사업부 -> 근무형태 삭제(del_yn=Y)
     */
    @PostMapping("Operate/AccountMemberWorkSystemDelete")
    public String AccountMemberWorkSystemDelete(@RequestBody Map<String, Object> paramMap) {
        int iResult = operateService.AccountMemberWorkSystemDelete(paramMap);

        JsonObject obj = new JsonObject();
        if (iResult > 0) {
            obj.addProperty("code", 200);
            obj.addProperty("message", "삭제 완료");
        } else {
            obj.addProperty("code", 400);
            obj.addProperty("message", "삭제 실패");
        }
        return obj.toString();
    }

    /*
     * part : 운영
     * method : AccountRecordMemberList
     * comment : 급식사업부 -> 운영관리 -> 고객사관리 -> 인사기록카드 조회
     */
    @GetMapping("Operate/AccountMemberSheetList")
    public String AccountMemberSheetList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.AccountMemberSheetList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영,인사
     * method : AccountMemberAllList
     * comment : 급식사업부 -> 운영->현장관리, 인사->현장관리 -> 직원관리 조회
     */
    @GetMapping("Operate/AccountMemberAllList")
    public String AccountMemberAllList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.AccountMemberAllList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영,인사
     * method : AccountMemberAllListExcel
     * comment : 급식사업부 -> 운영->현장관리, 인사->현장관리 -> 직원관리 전체 엑셀 조회
     */
    @GetMapping("Operate/AccountMemberAllListExcel")
    public String AccountMemberAllListExcel(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.AccountMemberAllListExcel(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영,인사
     * method : AccountSubRestaurantSave
     * comment : 급식사업부 -> 운영->현장관리, 인사->현장관리 -> 직원관리 저장
     */
    @PostMapping("Operate/AccountMembersSave")
    private String AccountMembersSave(@RequestBody Map<String, Object> paramMap) {

        List<Map<String, Object>> data = (List<Map<String, Object>>) paramMap.get("data");

        int iResult = 0;

        for (Map<String, Object> row : data) {

            // ✅ member_id가 없을 때만 생성
            Object memberIdObj = row.get("member_id");
            String memberId = memberIdObj == null ? "" : String.valueOf(memberIdObj).trim();

            if (memberId.isEmpty()) {
                memberId = operateService.NowDateKey();
                row.put("member_id", memberId);
            }

            iResult += operateService.AccountMembersSave(row);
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
     * part : 운영/인사
     * method : AccountRecMemberList
     * comment : 급식사업부 -> 운영 -> 채용관리 -> 현장 채용현황 조회
     */
    @GetMapping("Operate/AccountRecMemberList")
    public String AccountRecMemberList(@RequestParam Map<String, Object> paramMap) {
        paramMap.remove("join_start");
        paramMap.remove("join_end");
        if ("Y".equals(paramMap.get("join_today"))) {
            Map<String, Object> window = operateService.recruitmentJoinWindow(recruitmentToday());
            if (window.isEmpty()) return "[]";
            paramMap.putAll(window);
        }
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.AccountRecMemberList(paramMap);

        return new Gson().toJson(resultList);
    }

    // 상단 알림에 표시할 실입사 건수를 채용상태별로 조회합니다.
    @GetMapping("Operate/AccountRecJoinTodayCounts")
    public List<Map<String, Object>> AccountRecJoinTodayCounts(
            @RequestParam(name = "user_id", defaultValue = "") String userId) {
        if (userId.isBlank()) {
            return List.of();
        }
        Map<String, Object> window = operateService.recruitmentJoinWindow(recruitmentToday());
        if (window.isEmpty()) return List.of();
        Map<String, Object> params = new HashMap<>(window);
        params.put("user_id", userId.trim());
        return operateService.AccountRecJoinTodayCounts(params);
    }

    private LocalDate recruitmentToday() {
        return LocalDate.now(ZoneId.of("Asia/Seoul"));
    }

    /*
     * part : 운영/인사
     * method : AccountRecMembersSave
     * comment : 급식사업부 -> 운영 -> 채용관리 -> 현장 채용현황 저장
     */
    @PostMapping("Operate/AccountRecMembersSave")
    private String AccountRecMembersSave(@RequestBody Map<String, Object> paramMap) {

        List<Map<String, Object>> data = (List<Map<String, Object>>) paramMap.get("data");

        int iResult = 0;

        for (Map<String, Object> row : data) {

            // ✅ member_id가 없을 때만 생성
            Object memberIdObj = row.get("member_id");
            String memberId = memberIdObj == null ? "" : String.valueOf(memberIdObj).trim();

            if (memberId.isEmpty()) {
                memberId = operateService.NowDateKey();
                row.put("member_id", memberId);
            }

            iResult += operateService.AccountRecMembersSave(row);

            // 현장채용 관리에서 채용확정이면 직원정보를 저장.
            Object useynObj = row.get("use_yn");
            String useyn = "";

            if (useynObj != null && !useynObj.toString().isEmpty()) {

                useyn = useynObj.toString();

                if (useyn.toString().equals("Y")) {
                    row.put("del_yn", "N");
                    iResult += operateService.AccountMembersSave(row);
                    iResult += operateService.AccountRecordSetRecRecordDataSave(row);
                    iResult += operateService.AccountRecRecordDataDelete(row);
                }

                // 채용취소면 서명 전 근로계약서를 회수해 앱·문자 링크에서 서명할 수 없게 함.
                if (useyn.equals("N")) {
                    operateService.ContractRecCancelDelete(row);
                }

                // 현장채용 관리에서 채용취소면 현재 현장직원 테이블에 데이터 존재유무를 체크.
                // del_yn 을 Y로 업데이트.
                if (useyn.toString().equals("N") || useyn.toString().equals("D")) {
                    List<Map<String, Object>> resultList = new ArrayList<>();
                    resultList = operateService.AccountMemberAllList(row);
                    if (!resultList.isEmpty()) {
                        String today = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
                        row.put("del_yn", "Y");
                        row.put("del_dt", today);
                        iResult += operateService.AccountMembersSave(row);
                        // iResult += operateService.AccountRecRecordDataDelete(row); -> 월말 급여 지급을 위해 주석
                        // 처리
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
     * part : 운영,인사
     * method : AccountDispatchMemberAllList
     * comment : 급식사업부 -> 운영->현장관리, 인사->현장관리 -> 파출관리 조회
     */
    @GetMapping("Operate/AccountDispatchMemberAllList")
    public String AccountDispatchMemberAllList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.AccountDispatchMemberAllList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영,인사
     * method : AccountSubRestaurantSave
     * comment : 급식사업부 -> 운영->현장관리, 인사->현장관리 -> 파출관리 저장
     */
    @PostMapping("Operate/AccountDispatchMembersSave")
    private String AccountDispatchMembersSave(@RequestBody Map<String, Object> paramMap) {

        List<Map<String, Object>> data = (List<Map<String, Object>>) paramMap.get("data");

        int iResult = 0;

        for (Map<String, Object> row : data) {

            // ✅ member_id가 없을 때만 생성
            Object memberIdObj = row.get("member_id");
            String memberId = memberIdObj == null ? "" : String.valueOf(memberIdObj).trim();

            if (memberId.isEmpty()) {
                memberId = operateService.NowDateKey();
                row.put("member_id", memberId);
            }

            iResult += operateService.AccountDispatchMembersSave(row);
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
     * part : 운영
     * method : AccountDinnersNumberList
     * comment : 급식사업부 -> 운영관리 -> 거래처관리 -> 식수현황 조회
     */
    @GetMapping("Operate/AccountDinnersNumberList")
    public String AccountDinnersNumberList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.AccountDinnersNumberList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : AccountDinnersNumberAllList
     * comment : 식수관리 엑셀 "거래처 전체" 다운로드용 조회 (year, month)
     *           응답: { diners: 월 전체 거래처 일자별 식수, extraDiet: 거래처별 추가 식단가 이름 }
     */
    @GetMapping("Operate/AccountDinnersNumberAllList")
    public String AccountDinnersNumberAllList(@RequestParam Map<String, Object> paramMap) {
        return new Gson().toJson(operateService.AccountDinnersNumberAllList(paramMap));
    }

    /*
     * part : 운영
     * method : AccountDinnersNumberSave
     * comment : 급식사업부 -> 운영관리 -> 거래처관리 -> 식수현황 저장
     */
    @PostMapping("Operate/AccountDinnersNumberSave")
    private String AccountDinnersNumberSave(@RequestBody List<Map<String, Object>> paramList) {

        int iResult = 0;

        for (Map<String, Object> paramMap : paramList) {
            iResult += operateService.AccountDinnersNumberSave(paramMap);
        }

        if (iResult > 0) {
            // 같은 거래처의 월 예산 집계는 날짜별 식수 행과 관계없이 한 번만 처리
            Set<String> budgetSeen = new LinkedHashSet<>();
            for (Map<String, Object> paramMap : paramList) {
                String year = String.valueOf(paramMap.getOrDefault("diner_year", ""));
                String month = String.valueOf(paramMap.getOrDefault("diner_month", ""));
                String accountId = String.valueOf(paramMap.getOrDefault("account_id", ""));
                String key = year + "_" + month + "_" + accountId;
                if (year.isEmpty() || month.isEmpty() || accountId.isEmpty())
                    continue;
                if (!budgetSeen.add(key))
                    continue;

                try {
                    Map<String, Object> budgetParam = new HashMap<>(paramMap);
                    budgetParam.put("year", Integer.parseInt(year));
                    budgetParam.put("month", Integer.parseInt(month));
                    iResult += operateService.BudgetTotalSave(budgetParam);
                } catch (Exception e) {
                    System.err.println(
                            "[AccountDinnersNumberSave] BudgetTotalSave 실패: " + key + " / " + e.getMessage());
                }
            }

            // 마지막: 년/월+거래처 조합 중복 없이 ProfitLossTotalSave 호출
            Set<String> seen = new LinkedHashSet<>();
            for (Map<String, Object> paramMap : paramList) {
                String year = String.valueOf(paramMap.getOrDefault("diner_year", ""));
                String month = String.valueOf(paramMap.getOrDefault("diner_month", ""));
                String accountId = String.valueOf(paramMap.getOrDefault("account_id", ""));
                String key = year + "_" + month + "_" + accountId;
                if (year.isEmpty() || month.isEmpty() || accountId.isEmpty())
                    continue;
                if (!seen.add(key))
                    continue;

                try {
                    Map<String, Object> profitParam = new HashMap<>();
                    profitParam.put("year", Integer.parseInt(year));
                    profitParam.put("month", Integer.parseInt(month));
                    profitParam.put("account_id", accountId);
                    // callProfitLossTotalSave 내부에서 SuppliesBudgetSave까지 처리
                    operateService.callProfitLossTotalSave(profitParam);
                } catch (Exception e) {
                    System.err.println(
                            "[AccountDinnersNumberSave] ProfitLossTotalSave 실패: " + key + " / " + e.getMessage());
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
     * part : 운영
     * method : BudgetManageMentList
     * comment : 급식사업부 -> 운영관리 -> 예산관리 조회
     */
    @GetMapping("Operate/BudgetManageMentList")
    public String BudgetManageMentList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.BudgetManageMentList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : BudgetStandardList
     * comment : 급식사업부 -> 운영관리 -> 예산관리(예산기준) 조회
     */
    @GetMapping("Operate/BudgetStandardList")
    public String BudgetStandardList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.BudgetStandardList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : MealsNumberList
     * comment : 급식사업부 -> 운영관리 -> 예산관리(배식횟수) 조회
     */
    @GetMapping("Operate/MealsNumberList")
    public String MealsNumberList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.MealsNumberList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : PersonCostBudgetList
     * comment : 급식사업부 -> 운영관리 -> 예산관리(인건비, 매출대비 45% 이상) 조회
     */
    @GetMapping("Operate/PersonCostBudgetList")
    public String PersonCostBudgetList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.PersonCostBudgetList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : PersonCostBudgetProjectionList
     * comment : 급식사업부 -> 운영관리 -> 인건비 예산 현황 및 예상 계산 조회
     */
    @GetMapping("Operate/PersonCostBudgetProjectionList")
    public String PersonCostBudgetProjectionList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.PersonCostBudgetProjectionList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : PersonCostBudgetNoteSave
     * comment : 급식사업부 -> 운영관리 -> 인건비 예산 현황 비고 저장
     */
    @PostMapping("Operate/PersonCostBudgetNoteSave")
    private String PersonCostBudgetNoteSave(@RequestBody Map<String, Object> paramMap) {
        Object noteValue = paramMap.get("note");
        paramMap.put("note", noteValue == null ? "" : noteValue.toString());

        int iResult = operateService.PersonCostBudgetNoteSave(paramMap);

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
     * part : 운영
     * method : BudgetTableSave
     * comment : 급식사업부 -> 운영관리 -> 예산관리 저장
     */
    @PostMapping("Operate/BudgetTableSave")
    public String BudgetTableSave(@RequestBody Map<String, Object> payload) {

        // payload에서 rows만 꺼냄
        List<Map<String, Object>> rows = (List<Map<String, Object>>) payload.get("rows");

        int iResult = 0;

        for (Map<String, Object> paramMap : rows) {
            iResult += operateService.BudgetTableSave(paramMap);
        }

        if (iResult > 0) {
            for (Map<String, Object> paramMap : rows) {
                // BudgetTotalSave 내부에서 SuppliesBudgetSave까지 트랜잭션으로 처리
                iResult += operateService.BudgetTotalSave(paramMap);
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
     * part : 운영
     * method : SuppliesBudgetSave
     * comment : 소모품 예산 누계 저장 — 소모품 관련 저장 화면에서 저장 성공 시 호출
     * tb_account_supplies_budget 테이블의 예산/사용/잔여/누계를 갱신
     */
    @PostMapping("Operate/SuppliesBudgetSave")
    public String SuppliesBudgetSave(@RequestBody Map<String, Object> paramMap) {
        JsonObject obj = new JsonObject();
        try {
            int year = Integer.parseInt(String.valueOf(paramMap.get("year")));
            int month = Integer.parseInt(String.valueOf(paramMap.get("month")));
            String accountId = String.valueOf(paramMap.get("account_id"));

            Map<String, Object> param = new HashMap<>();
            param.put("year", year);
            param.put("month", month);
            param.put("account_id", accountId);

            operateService.SuppliesBudgetSave(param);

            obj.addProperty("code", 200);
            obj.addProperty("message", "성공");
        } catch (Exception e) {
            obj.addProperty("code", 400);
            obj.addProperty("message", e.getMessage());
        }
        return obj.toString();
    }

    /*
     * part : 운영
     * method : BudgetNoteCarryOverNow
     * comment : 예산관리 비고 이월 수동 실행 (year, month 기준으로 전달 비고 → 당월 복사)
     */
    @PostMapping("Operate/BudgetNoteCarryOverNow")
    public String BudgetNoteCarryOverNow(@RequestBody Map<String, Object> paramMap) {
        Map<String, Object> result = new HashMap<>();
        try {
            int year = Integer.parseInt(String.valueOf(paramMap.get("year")));
            int month = Integer.parseInt(String.valueOf(paramMap.get("month")));
            int updated = budgetNoteCarryOverScheduler.carryOver(year, month);
            result.put("code", 200);
            result.put("message", updated + "건 비고 이월 완료");
        } catch (Exception e) {
            result.put("code", 500);
            result.put("message", e.getMessage());
        }
        return new Gson().toJson(result);
    }

    /*
     * part : 운영
     * method : MealsNumberList
     * comment : 현장관리 -> 근태관리 -> 연차 정보 조회
     */
    @GetMapping("Operate/AnnualLeaveList")
    public String AnnualLeaveList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.AnnualLeaveList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : AnnualLeaveSave
     * comment : 현장관리 -> 근태관리 -> 연차 항목 저장(INSERT/UPDATE)
     */
    @PostMapping("Operate/AnnualLeaveSave")
    public String AnnualLeaveSave(@RequestBody Map<String, Object> paramMap) {
        List<Map<String, Object>> list = (List<Map<String, Object>>) paramMap.get("list");
        int iResult = 0;
        try {
            for (Map<String, Object> row : list) {
                iResult += operateService.AnnualLeaveSave(row);
            }
            JsonObject obj = new JsonObject();
            if (iResult > 0) {
                obj.addProperty("code", 200);
                obj.addProperty("message", "저장되었습니다.");
            } else {
                obj.addProperty("code", 400);
                obj.addProperty("message", "저장 실패");
            }
            return obj.toString();
        } catch (Exception e) {
            JsonObject obj = new JsonObject();
            obj.addProperty("code", 500);
            obj.addProperty("message", e.getMessage());
            return obj.toString();
        }
    }

    /*
     * part : 운영
     * method : AnnualLeaveDelete
     * comment : 현장관리 -> 근태관리 -> 연차 항목 삭제
     */
    @PostMapping("Operate/AnnualLeaveDelete")
    public String AnnualLeaveDelete(@RequestBody Map<String, Object> paramMap) {
        Map<String, Object> result = new HashMap<>();
        try {
            int iResult = operateService.AnnualLeaveDelete(paramMap);
            if (iResult > 0) {
                result.put("code", 200);
                result.put("message", "삭제되었습니다.");
            } else {
                result.put("code", 400);
                result.put("message", "삭제 대상이 없습니다.");
            }
        } catch (Exception e) {
            result.put("code", 500);
            result.put("message", e.getMessage());
        }
        return new Gson().toJson(result);
    }

    /*
     * part : 운영
     * method : AnnualLeaveDeleteProcedureRecords
     * comment : 현장관리 -> 근태관리 -> 프로시저로 자동 생성된 연차 레코드 일괄 삭제 (사용 기록 등 수동 등록 데이터는 제외)
     */
    @PostMapping("Operate/AnnualLeaveDeleteProcedureRecords")
    public String AnnualLeaveDeleteProcedureRecords(@RequestBody Map<String, Object> paramMap) {
        Map<String, Object> result = new HashMap<>();
        try {
            operateService.AnnualLeaveDeleteProcedureRecords(paramMap);
            result.put("code", 200);
            result.put("message", "삭제되었습니다.");
        } catch (Exception e) {
            result.put("code", 500);
            result.put("message", e.getMessage());
        }
        return new Gson().toJson(result);
    }

    /*
     * part : 운영
     * method : AnnualLeaveLedgerYnSave
     * comment : 현장관리 -> 근태관리 -> 연차부여여부 저장
     */
    @PostMapping("Operate/AnnualLeaveLedgerYnSave")
    public String AnnualLeaveLedgerYnSave(@RequestBody Map<String, Object> paramMap) {
        Map<String, Object> result = new HashMap<>();
        try {
            operateService.AnnualLeaveLedgerYnSave(paramMap);
            result.put("code", 200);
            result.put("message", "저장되었습니다.");
        } catch (Exception e) {
            result.put("code", 500);
            result.put("message", e.getMessage());
        }
        return new Gson().toJson(result);
    }

    /*
     * part : 운영
     * method : AnnualLeaveRunProcedure
     * comment : 현장관리 -> 근태관리 -> 연차부여여부 Y 복구 시 프로시저 수동 실행
     */
    @PostMapping("Operate/AnnualLeaveRunProcedure")
    public String AnnualLeaveRunProcedure() {
        Map<String, Object> result = new HashMap<>();
        try {
            jdbcTemplate.update("CALL AnnualLeaveDailyJob()");
            result.put("code", 200);
            result.put("message", "프로시저가 실행되었습니다.");
        } catch (Exception e) {
            result.put("code", 500);
            result.put("message", e.getMessage());
        }
        return new Gson().toJson(result);
    }

    /*
     * part : 운영
     * method : OverTimeDelete
     * comment : 현장관리 -> 근태관리 -> 시간 외 근무 항목 삭제
     */
    @PostMapping("Operate/OverTimeDelete")
    public String OverTimeDelete(@RequestBody Map<String, Object> paramMap) {
        Map<String, Object> result = new HashMap<>();
        try {
            int iResult = operateService.OverTimeDelete(paramMap);
            if (iResult > 0) {
                result.put("code", 200);
                result.put("message", "삭제되었습니다.");
            } else {
                result.put("code", 400);
                result.put("message", "삭제 대상이 없습니다.");
            }
        } catch (Exception e) {
            result.put("code", 500);
            result.put("message", e.getMessage());
        }
        return new Gson().toJson(result);
    }

    /*
     * part : 운영
     * method : MealsNumberList
     * comment : 현장관리 -> 근태관리 -> 초과근무 조회
     */
    @GetMapping("Operate/OverTimeList")
    public String OverTimeList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.OverTimeList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : AccountRecordStandardList
     * comment : 운영 -> 긴급인력 -> 업장별 요일 인력 기준 조회
     */
    @GetMapping("Operate/AccountRecordStandardList")
    public String AccountRecordStandardList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.AccountRecordStandardList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : AccountRecordStandardSave
     * comment : 운영 -> 긴급인력 -> 업장별 요일 인력 기준 저장
     */
    @PostMapping("Operate/AccountRecordStandardSave")
    private String AccountRecordStandardSave(@RequestBody Map<String, Object> payload) {

        // payload에서 rows만 꺼냄
        List<Map<String, Object>> rows = (List<Map<String, Object>>) payload.get("data");

        int iResult = 0;

        for (Map<String, Object> paramMap : rows) {
            iResult += operateService.AccountRecordStandardSave(paramMap);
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
     * part : 운영
     * method : TallySheetPointList
     * comment : 집계표 -> 셀 포인트 조회
     */
    @GetMapping("Operate/TallySheetPointList")
    public String TallySheetPointList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.TallySheetPointList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : TallySheetPointSave
     * comment : 집계표 -> 셀 포인트 저장
     */
    @PostMapping("Operate/TallySheetPointSave")
    public String TallySheetPointSave(@RequestBody Map<String, Object> paramMap) {

        int iResult = 0;
        iResult = operateService.TallySheetPointSave(paramMap);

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
     * part : 운영
     * method : TallySheetUseList
     * comment : 집계표 -> type 입력가능여부 조회
     */
    @GetMapping("Operate/TallySheetUseList")
    public String TallySheetUseList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.TallySheetUseList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : TallySheetUseSave
     * comment : 집계표 -> type 입력가능여부 저장
     */
    @PostMapping("Operate/TallySheetUseSave")
    public String TallySheetUseSave(@RequestBody Map<String, Object> paramMap) {

        int iResult = 0;
        iResult = operateService.TallySheetUseSave(paramMap);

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
     * part : 운영
     * method : TallySheetOtherHideList
     * comment : 집계표 -> 거래처·연월의 0원 기타 항목 숨김 여부 조회
     */
    @GetMapping("Operate/TallySheetOtherHideList")
    public String TallySheetOtherHideList(@RequestParam Map<String, Object> paramMap) {
        return new Gson().toJson(operateService.TallySheetOtherHideList(paramMap));
    }

    /*
     * part : 운영
     * method : TallySheetOtherHideSave
     * comment : 집계표 -> 거래처·연월의 0원 기타 항목 숨김 여부 저장 (hide_yn Y/N)
     */
    @PostMapping("Operate/TallySheetOtherHideSave")
    public String TallySheetOtherHideSave(@RequestBody Map<String, Object> paramMap) {
        // ON DUPLICATE KEY UPDATE는 값이 같으면 0건을 돌려주므로 예외가 없으면 성공으로 봄
        operateService.TallySheetOtherHideSave(paramMap);

        JsonObject obj = new JsonObject();
        obj.addProperty("code", 200);
        obj.addProperty("message", "성공");

        return obj.toString();
    }

    /*
     * part : 운영
     * method : SidoList
     * comment : 긴급인력관리 -> 근무가능지역 관리 -> 시도 조회
     */
    @GetMapping("Operate/SidoList")
    public String SidoList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.SidoList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : SigunguList
     * comment : 긴급인력관리 -> 근무가능지역 관리 -> 시군구 조회
     */
    @GetMapping("Operate/SigunguList")
    public String SigunguList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.SigunguList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : EupmyeondongList
     * comment : 긴급인력관리 -> 근무가능지역 관리 -> 읍면동 조회
     */
    @GetMapping("Operate/EupmyeondongList")
    public String EupmyeondongList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.EupmyeondongList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : RootList
     * comment : 긴급인력관리 -> 근무가능지역 관리 -> 권역루트 조회
     */
    @GetMapping("Operate/RootList")
    public String RootList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.RootList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : RootSave
     * comment : 긴급인력관리 -> 근무가능지역 관리 -> 권역루트 저장
     */
    @PostMapping("Operate/RootSave")
    public String RootSave(@RequestBody Map<String, Object> payload) {

        // payload에서 rows만 꺼냄
        List<Map<String, Object>> rows = (List<Map<String, Object>>) payload.get("list");

        int iResult = 0;

        for (Map<String, Object> paramMap : rows) {
            iResult += operateService.RootSave(paramMap);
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
     * part : 운영
     * method : RecordSituationList
     * comment : 긴급인력관리 -> 현재 출근부 현황 조회
     */
    @GetMapping("Operate/RecordSituationList")
    public String RecordSituationList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.RecordSituationList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : RecordStandardList
     * comment : 긴급인력관리 -> 필수인력 조회
     */
    @GetMapping("Operate/RecordStandardList")
    public String RecordStandardList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.RecordStandardList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : FieldPersonMasterList
     * comment : 긴급인력관리 -> 인력정보 조회
     */
    @GetMapping("Operate/FieldPersonMasterList")
    public String FieldPersonMasterList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.FieldPersonMasterList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : PersonToRootList
     * comment : 긴급인력관리 -> 인력, 루트 매핑 조회
     */
    @GetMapping("Operate/PersonToRootList")
    public String PersonToRootList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.PersonToRootList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : EmergencyPersonList
     * comment : 긴급인력관리 -> 긴급인력 조회
     */
    @GetMapping("Operate/EmergencyPersonList")
    public String EmergencyPersonList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = new ArrayList<>();
        resultList = operateService.EmergencyPersonList(paramMap);

        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : PersonToRootSave
     * comment : 긴급인력관리 -> 인력, 근무가능지역 매핑 저장
     */
    @PostMapping("Operate/PersonToRootSave")
    public String PersonToRootSave(@RequestBody Map<String, Object> payload) {

        // payload에서 rows만 꺼냄
        List<Map<String, Object>> rows = (List<Map<String, Object>>) payload.get("list");

        int iResult = 0;

        for (Map<String, Object> paramMap : rows) {
            iResult += operateService.PersonToRootSave(paramMap);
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
     * part : 운영
     * method : FieldPersonSave
     * comment : 긴급인력관리 -> 인력정보 저장
     */
    @PostMapping("Operate/FieldPersonSave")
    public String FieldPersonSave(@RequestBody Map<String, Object> payload) {

        // payload에서 rows만 꺼냄
        List<Map<String, Object>> rows = (List<Map<String, Object>>) payload.get("data");

        int iResult = 0;

        for (Map<String, Object> paramMap : rows) {
            iResult += operateService.FieldPersonSave(paramMap);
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
     * part : 운영
     * method : EmergencyPersonEmployment
     * comment : 긴급인력관리 -> 긴급인력 채용여부 저장
     */
    @PostMapping("Operate/EmergencyPersonEmployment")
    public String EmergencyPersonEmployment(@RequestBody Map<String, Object> paramMap) {

        int iResult = 0;

        Object objUseYn = paramMap.get("use_yn");
        // ✅ member_id가 없을 때만 생성
        Object memberIdObj = paramMap.get("member_id");
        String memberId = memberIdObj == null ? "" : String.valueOf(memberIdObj).trim();
        // ✅ member_id가 없을 때만 생성
        if (memberId.isEmpty()) {
            memberId = operateService.NowDateKey();
            paramMap.put("member_id", memberId);
        }

        // 채용여부가 선택된 경우에만 employment 테이블 저장
        if (objUseYn != null && !String.valueOf(objUseYn).trim().isEmpty()) {
            iResult += operateService.EmergencyPersonEmployment(paramMap);
        }

        // 연락 이력 저장 — call_status가 있을 때만, call_dt 미입력 시 오늘 날짜 자동 세팅
        Object callStatusObj = paramMap.get("call_status");
        String callStatusStr = callStatusObj == null ? "" : String.valueOf(callStatusObj).trim();
        if (!callStatusStr.isEmpty()) {
            Object callDtObj = paramMap.get("call_dt");
            String callDt = callDtObj == null ? "" : String.valueOf(callDtObj).trim();
            if (callDt.isEmpty()) {
                paramMap.put("call_dt", LocalDate.now().toString());
            }
            paramMap.put("person_idx", paramMap.get("idx"));
            iResult += operateService.SaveCallHistory(paramMap);
        }

        if (objUseYn != null && !String.valueOf(objUseYn).trim().isEmpty()) {
            String strUseYn = objUseYn.toString();
            int iUseYn = Integer.parseInt(strUseYn);
            if (iUseYn == 3) {

                paramMap.put("del_yn", "N");

                // 채용여부 확정일 때, 파출직원, 파출출근부 저장.
                iResult += accountService.AccountDispatchMemberSave(paramMap);
                iResult += accountService.AccountDispatchRecordSave(paramMap);
            } else {

                // 채용여부 확정일 때, 파출직원, 파출출근부 저장.
                iResult += accountService.AccountDispatchMemberDelete(paramMap);
                iResult += accountService.AccountDispatchRecordDelete(paramMap);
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
     * part : 운영
     * method : MenuList
     * comment : 운영관리 -> 메뉴 관리 -> 메뉴 목록 조회
     */
    @GetMapping("/operate/menulist")
    public String MenuList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = operateService.MenuList(paramMap);
        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : MenuListCount
     * comment : 운영관리 -> 메뉴 관리 -> 메뉴 목록 전체 건수 (페이지네이션용, MenuList와 동일한 검색 조건)
     */
    @GetMapping("/operate/menulistcount")
    public String MenuListCount(@RequestParam Map<String, Object> paramMap) {
        int count = operateService.MenuListCount(paramMap);
        return new Gson().toJson(count);
    }

    /*
     * part : 운영
     * method : MenuSave
     * comment : 운영관리 -> 메뉴 관리 -> 메뉴 신규 등록/수정
     */
    @PostMapping("/MenuRecipe/MenuSave")
    public String MenuSave(@RequestBody Map<String, Object> paramMap) {
        Map<String, Object> result = operateService.MenuSave(paramMap);
        return new Gson().toJson(result);
    }

    /*
     * part : 운영
     * method : MenuDelete
     * comment : 운영관리 -> 메뉴 관리 -> 메뉴 논리삭제
     */
    @PostMapping("/MenuRecipe/MenuDelete")
    public String MenuDelete(@RequestBody Map<String, Object> paramMap) {
        int result = operateService.MenuDelete(paramMap);
        return new Gson().toJson(result);
    }

    /*
     * part : 운영
     * method : RecipeDetailList
     * comment : 운영관리 -> 메뉴/레시피 관리 -> menu_id 기준 식재료 상세 목록 조회
     */
    @GetMapping("/MenuRecipe/RecipeDetailList")
    public String RecipeDetailList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = operateService.RecipeDetailList(paramMap);
        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : RecipeDetailSave
     * comment : 운영관리 -> 메뉴/레시피 관리 -> 식재료 상세 행 일괄 저장(upsert)
     * payload : { menu_id, user_id, rows: [ {recipe_detail_id?, ingredient_id,
     * qty_raw, ...}, ... ] }
     */
    @SuppressWarnings("unchecked")
    @PostMapping("/MenuRecipe/RecipeDetailSave")
    public String RecipeDetailSave(@RequestBody Map<String, Object> payload) {
        String menuId = (String) payload.get("menu_id");
        String userId = (String) payload.get("user_id");
        List<Map<String, Object>> rows = (List<Map<String, Object>>) payload.getOrDefault("rows", new ArrayList<>());

        List<Map<String, Object>> resultList = operateService.RecipeDetailSaveAll(menuId, rows, userId);
        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : RecipeDetailDelete
     * comment : 운영관리 -> 메뉴/레시피 관리 -> 식재료 상세 행 삭제
     */
    @PostMapping("/MenuRecipe/RecipeDetailDelete")
    public String RecipeDetailDelete(@RequestBody Map<String, Object> paramMap) {
        int result = operateService.RecipeDetailDelete(paramMap);
        return new Gson().toJson(result);
    }

    /*
     * part : 운영
     * method : IngredientList
     * comment : 운영관리 -> 식재료 관리 -> 식재료 목록 조회 (page/pageSize 있으면 해당 페이지만)
     */
    @GetMapping("/MenuRecipe/IngredientList")
    public String IngredientList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = operateService.IngredientList(paramMap);
        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : IngredientListCount
     * comment : 운영관리 -> 식재료 관리 -> 식재료 목록 전체 건수 (페이지네이션용, IngredientList와 동일한 검색 조건)
     */
    @GetMapping("/MenuRecipe/IngredientListCount")
    public String IngredientListCount(@RequestParam Map<String, Object> paramMap) {
        int count = operateService.IngredientListCount(paramMap);
        return new Gson().toJson(count);
    }

    /*
     * part : 운영
     * method : IngredientSave
     * comment : 운영관리 -> 식재료 관리 -> 식재료 신규 등록/수정
     */
    @PostMapping("/MenuRecipe/IngredientSave")
    public String IngredientSave(@RequestBody Map<String, Object> paramMap) {
        Map<String, Object> result = operateService.IngredientSave(paramMap);
        return new Gson().toJson(result);
    }

    /*
     * part : 운영
     * method : IngredientDelete
     * comment : 운영관리 -> 식재료 관리 -> 식재료 삭제 (레시피에서 사용 중이면 거부)
     */
    @PostMapping("/MenuRecipe/IngredientDelete")
    public String IngredientDelete(@RequestBody Map<String, Object> paramMap) {
        int result = operateService.IngredientDelete(paramMap);
        return new Gson().toJson(result);
    }

    /*
     * part : 운영
     * method : IngredientSearchList
     * comment : 운영관리 -> 메뉴/레시피 관리 -> 식재료 자동완성 검색
     */
    @GetMapping("/MenuRecipe/IngredientSearchList")
    public String IngredientSearchList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = operateService.IngredientSearchList(paramMap);
        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : IngredientQuickSave
     * comment : 운영관리 -> 메뉴/레시피 관리 -> 식재료 즉석 등록
     */
    @PostMapping("/MenuRecipe/IngredientQuickSave")
    public String IngredientQuickSave(@RequestBody Map<String, Object> paramMap) {
        Map<String, Object> result = operateService.IngredientQuickSave(paramMap);
        return new Gson().toJson(result);
    }

    /*
     * part : 운영
     * method : IngredientGet
     * comment : 운영관리 -> 메뉴/레시피 관리 -> 식재료 단건 상세 조회
     */
    @GetMapping("/MenuRecipe/IngredientGet")
    public String IngredientGet(@RequestParam Map<String, Object> paramMap) {
        Map<String, Object> result = operateService.IngredientGet(paramMap);
        return new Gson().toJson(result);
    }

    /*
     * part : 운영
     * method : IngredientUpdate
     * comment : 운영관리 -> 메뉴/레시피 관리 -> 식재료 상세정보 수정
     */
    @PostMapping("/MenuRecipe/IngredientUpdate")
    public String IngredientUpdate(@RequestBody Map<String, Object> paramMap) {
        Map<String, Object> result = operateService.IngredientUpdate(paramMap);
        return new Gson().toJson(result);
    }

    /*
     * part : 운영
     * method : RecipeInfoGet
     * comment : 운영관리 -> 레시피 관리 -> menu_id 기준 레시피 정보 조회
     */
    @GetMapping("/MenuRecipe/RecipeInfoGet")
    public String RecipeInfoGet(@RequestParam Map<String, Object> paramMap) {
        Map<String, Object> result = operateService.RecipeInfoGet(paramMap);
        return new Gson().toJson(result);
    }

    /*
     * part : 운영
     * method : RecipeInfoSave
     * comment : 운영관리 -> 레시피 관리 -> 레시피 정보(제목/조리순서/보관방법/알레르기) 저장
     */
    @PostMapping("/MenuRecipe/RecipeInfoSave")
    public String RecipeInfoSave(@RequestBody Map<String, Object> paramMap) {
        Map<String, Object> result = operateService.RecipeInfoSave(paramMap);
        return new Gson().toJson(result);
    }

    /*
     * part : 운영
     * method : RecipeVideoList
     * comment : 운영관리 -> 레시피 관리 -> menu_id 기준 레시피 영상(유튜브 링크) 목록 조회
     */
    @GetMapping("/MenuRecipe/RecipeVideoList")
    public String RecipeVideoList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = operateService.RecipeVideoList(paramMap);
        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : RecipeVideoSave
     * comment : 운영관리 -> 레시피 관리 -> 레시피 영상 신규 등록/수정
     */
    @PostMapping("/MenuRecipe/RecipeVideoSave")
    public String RecipeVideoSave(@RequestBody Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = operateService.RecipeVideoSave(paramMap);
        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : RecipeVideoDelete
     * comment : 운영관리 -> 레시피 관리 -> 레시피 영상 삭제
     */
    @PostMapping("/MenuRecipe/RecipeVideoDelete")
    public String RecipeVideoDelete(@RequestBody Map<String, Object> paramMap) {
        int result = operateService.RecipeVideoDelete(paramMap);
        return new Gson().toJson(result);
    }

    /*
     * part : 운영
     * method : RecipeImageList
     * comment : 운영관리 -> 레시피 관리 -> menu_id 기준 레시피 이미지 목록 조회
     */
    @GetMapping("/MenuRecipe/RecipeImageList")
    public String RecipeImageList(@RequestParam Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = operateService.RecipeImageList(paramMap);
        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : RecipeImageSave
     * comment : 운영관리 -> 레시피 관리 -> 레시피 이미지 메타정보 등록(파일 자체는 공용 업로드 API로 먼저 업로드)
     */
    @PostMapping("/MenuRecipe/RecipeImageSave")
    public String RecipeImageSave(@RequestBody Map<String, Object> paramMap) {
        List<Map<String, Object>> resultList = operateService.RecipeImageSave(paramMap);
        return new Gson().toJson(resultList);
    }

    /*
     * part : 운영
     * method : RecipeImageSetPrimary
     * comment : 운영관리 -> 레시피 관리 -> 대표 이미지 지정
     */
    @PostMapping("/MenuRecipe/RecipeImageSetPrimary")
    public String RecipeImageSetPrimary(@RequestBody Map<String, Object> paramMap) {
        int result = operateService.RecipeImageSetPrimary(paramMap);
        return new Gson().toJson(result);
    }

    /*
     * part : 운영
     * method : RecipeImageDelete
     * comment : 운영관리 -> 레시피 관리 -> 레시피 이미지 삭제
     */
    @PostMapping("/MenuRecipe/RecipeImageDelete")
    public String RecipeImageDelete(@RequestBody Map<String, Object> paramMap) {
        int result = operateService.RecipeImageDelete(paramMap);
        return new Gson().toJson(result);
    }

    /*
     * part : 운영
     * method : RecipeBundleGet
     * comment : 운영관리 -> 레시피 관리 -> menu_id 기준 레시피 정보/식재료 상세/영상/이미지를 한 번에 조회
     * (메뉴 선택 시 RecipeInfoGet+RecipeDetailList+RecipeVideoList+RecipeImageList 4번
     * 호출을 1번으로 축소)
     */
    @GetMapping("/MenuRecipe/RecipeBundleGet")
    public String RecipeBundleGet(@RequestParam Map<String, Object> paramMap) {
        Map<String, Object> result = operateService.RecipeBundleGet(paramMap);
        return new Gson().toJson(result);
    }

    // 공고사본 목록을 조회합니다.
    @GetMapping("/Operate/RecruitmentPosts")
    public Map<String, Object> RecruitmentPostList() {
        try {
            return Map.of("code", 200, "list", operateService.RecruitmentPostList());
        } catch (IllegalArgumentException error) {
            return Map.of("code", 400, "message", error.getMessage());
        }
    }

    // 새 공고사본을 등록합니다.
    @PostMapping("/Operate/RecruitmentPosts")
    public Map<String, Object> RecruitmentPostCreate(@RequestBody Map<String, Object> row) {
        try {
            row.remove("id");
            return Map.of("code", 200, "id", operateService.RecruitmentPostSave(row));
        } catch (IllegalArgumentException error) {
            return Map.of("code", 400, "message", error.getMessage());
        }
    }

    // 선택한 공고사본을 수정합니다.
    @PutMapping("/Operate/RecruitmentPosts/{id}")
    public Map<String, Object> RecruitmentPostUpdate(@PathVariable("id") long id, @RequestBody Map<String, Object> row) {
        try {
            row.put("id", id);
            return Map.of("code", 200, "id", operateService.RecruitmentPostSave(row));
        } catch (IllegalArgumentException error) {
            return Map.of("code", 400, "message", error.getMessage());
        }
    }

    // 지역별 파출업체 목록을 조회합니다.
    @GetMapping("/Operate/DispatchAgencies")
    public Map<String, Object> DispatchAgencyList() {
        try {
            return Map.of("code", 200, "list", operateService.DispatchAgencyList());
        } catch (IllegalArgumentException error) {
            return Map.of("code", 400, "message", error.getMessage());
        }
    }

    // 새 파출업체를 등록합니다.
    @PostMapping("/Operate/DispatchAgencies")
    public Map<String, Object> DispatchAgencyCreate(@RequestBody Map<String, Object> row) {
        try {
            row.remove("id");
            return Map.of("code", 200, "id", operateService.DispatchAgencySave(row));
        } catch (IllegalArgumentException error) {
            return Map.of("code", 400, "message", error.getMessage());
        }
    }

    // 파출업체 정보를 수정합니다.
    @PutMapping("/Operate/DispatchAgencies/{id}")
    public Map<String, Object> DispatchAgencyUpdate(@PathVariable("id") long id, @RequestBody Map<String, Object> row) {
        try {
            row.put("id", id);
            return Map.of("code", 200, "id", operateService.DispatchAgencySave(row));
        } catch (IllegalArgumentException error) {
            return Map.of("code", 400, "message", error.getMessage());
        }
    }

    // 우클릭으로 고른 파출업체 안 쓰는 사유를 바로 저장합니다. (빈 값이면 취소)
    @PutMapping("/Operate/DispatchAgencies/{id}/UnusedReason")
    public Map<String, Object> DispatchAgencyUnusedReasonUpdate(@PathVariable("id") long id, @RequestBody Map<String, Object> row) {
        try {
            return Map.of("code", 200, "id", operateService.DispatchAgencyUnusedReasonSave(id, row));
        } catch (IllegalArgumentException error) {
            return Map.of("code", 400, "message", error.getMessage());
        }
    }

    // 인력관리 목록을 조회합니다.
    @GetMapping("/Operate/DispatchPeople")
    public Map<String, Object> DispatchPeopleList(@RequestParam(value = "name", defaultValue = "") String name) {
        try {
            return Map.of("code", 200, "list", operateService.DispatchPeopleList(name, false));
        } catch (IllegalArgumentException error) {
            return Map.of("code", 400, "message", error.getMessage());
        }
    }

    // 인력관리 시트의 날짜 칸에 펼쳐 보일 전체 인력의 실제 파출 근무일을 조회합니다.
    @GetMapping("/Operate/DispatchPeople/WorkDays")
    public Map<String, Object> DispatchPeopleWorkDays() {
        return Map.of("code", 200, "list", operateService.DispatchPeopleWorkDays());
    }

    // 선택한 인력의 파출 이력을 조회합니다.
    @GetMapping("/Operate/DispatchPeople/{memberId}/History")
    public Map<String, Object> DispatchPersonHistory(@PathVariable("memberId") String memberId) {
        try {
            return Map.of("code", 200, "list", operateService.DispatchPersonHistory(memberId));
        } catch (IllegalArgumentException error) {
            return Map.of("code", 400, "message", error.getMessage());
        }
    }

    // 인력관리 입력 목록을 저장합니다.
    @PostMapping("/Operate/DispatchPeople")
    public Map<String, Object> DispatchPeopleSave(@RequestBody Map<String, Object> body) {
        try {
            return Map.of("code", 200, "member_ids", operateService.DispatchPeopleSave(body));
        } catch (IllegalArgumentException error) {
            return Map.of("code", 400, "message", error.getMessage());
        }
    }

    // 선택한 인력 정보를 수정합니다.
    @PutMapping("/Operate/DispatchPeople/{memberId}")
    public Map<String, Object> DispatchPersonUpdate(@PathVariable("memberId") String memberId, @RequestBody Map<String, Object> row) {
        try {
            row.put("member_id", memberId);
            return Map.of("code", 200, "member_ids", operateService.DispatchPeopleSave(row));
        } catch (IllegalArgumentException error) {
            return Map.of("code", 400, "message", error.getMessage());
        }
    }

    // 인력관리 우클릭 행삭제 (인력 마스터 삭제 표시만, 파출명부·출근기록은 유지)
    @PutMapping("/Operate/DispatchPeople/{memberId}/Delete")
    public Map<String, Object> DispatchPersonDelete(@PathVariable("memberId") String memberId, @RequestBody Map<String, Object> body) {
        try {
            operateService.DispatchPersonDelete(memberId, String.valueOf(body.getOrDefault("user_id", "")));
            return Map.of("code", 200);
        } catch (IllegalArgumentException error) {
            return Map.of("code", 400, "message", error.getMessage());
        }
    }
}
