package com.example.demo.controller;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.example.demo.WebConfig;
import com.example.demo.service.BusinessService;
import com.example.demo.service.S3FileStorageService;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

@RestController
public class BusinessController {
	private static final String uploadDir = System.getProperty("java.io.tmpdir");

	private final BusinessService businessService;
	@Autowired
	private S3FileStorageService fileStorageService;
	
    @Autowired
    public BusinessController(
            BusinessService businessService,
            WebConfig webConfig) {
    	this.businessService = businessService;
    }
    
    /* 
	 * part		: 영업
     * method 	: BusinessTeleAccountList
     * comment 	: 고객사 관리 -> TM영업 업체 조회
     */
    @GetMapping("Business/BusinessTeleAccountList")
    public String BusinessTeleAccountList(@RequestParam(required = false) Map<String, Object> paramMap) {
    	List<Map<String, Object>> resultList = new ArrayList<>();
    	resultList = businessService.BusinessTeleAccountList(paramMap);
    	
    	return new Gson().toJson(resultList);
    }
    
    /* 
	 * part		: 영업
     * method 	: AccountBusinessImgList
     * comment 	: 고객사 정보 -> 거래처 상세 이미지 조회
     */
    @GetMapping("Business/AccountBusinessImgList")
    public String AccountBusinessImgList(@RequestParam Map<String, Object> paramMap) {
    	List<Map<String, Object>> resultList = new ArrayList<>();
    	resultList = businessService.AccountBusinessImgList(paramMap);
    	
    	return new Gson().toJson(resultList);
    }
    
    /* 
	 * part		: 영업
     * method 	: AccountBusinessImgUpload
     * comment 	: 거래처 -> 영업관리 -> 파일업로드
     
    @PostMapping("Business/BusinessImgUpload")
    public void uploadFiles(
            @RequestParam("account_id") String accountId,
            @RequestParam(value = "business_report", required = false) MultipartFile businessReport,
            @RequestParam(value = "business_regist", required = false) MultipartFile businessRegist,
            @RequestParam(value = "kitchen_drawing", required = false) MultipartFile kitchenDrawing
    ) throws IOException {
        Map<String, String> filePathMap = new HashMap<>();

        if (businessReport != null && !businessReport.isEmpty()) {
            String path = saveFile(accountId, "business_report", businessReport);
            filePathMap.put("business_report", path);
        }

        if (businessRegist != null && !businessRegist.isEmpty()) {
            String path = saveFile(accountId, "business_regist", businessRegist);
            filePathMap.put("business_regist", path);
        }

        if (kitchenDrawing != null && !kitchenDrawing.isEmpty()) {
            String path = saveFile(accountId, "kitchen_drawing", kitchenDrawing);
            filePathMap.put("kitchen_drawing", path);
        }

        // Map을 MyBatis로 저장
        Map<String, Object> paramMap = new HashMap<>();
        paramMap.put("account_id", accountId);
        paramMap.putAll(filePathMap);

        businessService.insertOrUpdateFile(paramMap);
    }
    */
    /* 
	 * part		: 영업
     * method 	: saveFile
     * comment 	: 고객사 관리 -> 파일조회
     */
    @PostMapping("Business/BusinessImgUpload")
    private String saveFile( @RequestParam("file") MultipartFile file,
    	    @RequestParam("type") String type,
    	    @RequestParam("gubun") String gubun,
    	    @RequestParam("folder") String folder) throws IOException {
    	
    	int iResult = 0;
		String resultPath = fileStorageService.upload(file, type, gubun, folder);
        
        // 브라우저 접근용 경로 반환
        // resultPath는 S3 업로드가 반환한 기존 호환 경로(/image/**)를 사용한다.
        
        // Map을 MyBatis로 저장
        Map<String, Object> paramMap = new HashMap<>();
        
        if (type.equals("car")) {
        	paramMap.put("car_number", folder);
        	paramMap.put("service_dt", gubun);
			paramMap.put("exterior_image", resultPath);
        	
        	iResult += businessService.CarSave(paramMap);
        }
        
        JsonObject obj =new JsonObject();
    	
    	if(iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
			obj.addProperty("image_path", resultPath);
    	} else {
    		obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
    	}
    	
    	return obj.toString();
        //businessService.insertOrUpdateFile(paramMap);
    }
    
    /* 
	 * part		: 영업
     * method 	: BusinessTeleAccountSave
     * comment 	: 고객사 관리 -> TM관리 저장
     */
    @PostMapping("Business/BusinessTeleAccountSave")
    private String BusinessTeleAccountSave(@RequestBody List<Map<String, Object>> param) {
    	
    	int iResult = 0;
    	
    	for (Map<String, Object> row : param) {	
    		// 이건 일자별 테이블 저장.
    		if (row.get("act_dt") != null || row.get("act_type") != null || row.get("memo") != null) {
    			Map<String,Object> dailyMap = new HashMap<String,Object>();
    			dailyMap.put("idx", Integer.parseInt(row.get("idx").toString()));
    			dailyMap.put("act_dt", row.get("act_dt").toString());
    			dailyMap.put("act_type", Integer.parseInt(row.get("act_type").toString()));
    			dailyMap.put("memo", row.get("memo").toString());
    			
    			iResult += BusinessDailySave(dailyMap);
    		}
    		// 상태가 계약완료이면 거래처 등록.
    		if (row.get("contract_type") != null && row.get("contract_type").equals(2)) {
    			Map<String,Object> accountMap = new HashMap<String,Object>();
    			accountMap.put("account_name", row.get("account_name").toString());
    			if (row.get("manager") != null) {
    				accountMap.put("manager_name", row.get("manager").toString());
    			}
    			
    			iResult += BusinessContractSuccessSave(accountMap);
    		}
    		
    		row.put("idx", Integer.parseInt(row.get("idx").toString()));
    		
    		if(row.get("contract_type") != null) {
    			row.put("contract_type", Integer.parseInt(row.get("contract_type").toString()));
    		}
    		
    		if (row.get("account_name") != null
    		        || row.get("sales_root") != null
    		        || row.get("manager") != null
    		        || row.get("region") != null
    		        || row.get("now_consignor") != null
    		        || row.get("end_dt") != null
    		        || row.get("contract_type") != null) {

    		    iResult += BusinessTeleInfoSave(row);
    		}
        }
    	
    	JsonObject obj =new JsonObject();
    	
    	if(iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
    	} else {
    		obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
    	}
    	
    	return obj.toString();
    }
    /* 
	 * part		: 영업
     * method 	: NowDateKey
     * comment 	: 거래처 저장을 위한 key 생성 
     */
    private String NowDateKey() {
    	String accountKey = businessService.NowDateKey();
    	return accountKey;
    }
    /* 
	 * part		: 영업
     * method 	: BusinessTeleInfoSave
     * comment 	: 고객사 관리 -> TM 업장 정보 저장
     */
    private int BusinessTeleInfoSave(Map<String, Object>param) {
    	int iResult = 0;
    	iResult = businessService.BusinessTeleInfoSave(param);
    	return iResult;
    }
    /* 
	 * part		: 영업
     * method 	: BusinessDailySave
     * comment 	: 고객사 관리 -> TM 일자별 저장
     */
    private int BusinessDailySave(Map<String, Object>param) {
    	int iResult = 0;
    	iResult = businessService.BusinessDailySave(param);
    	return iResult;
    }
    /* 
	 * part		: 영업
     * method 	: BusinessContractSuccessSave
     * comment 	: 고객사 관리 -> TM 업장 계약완료 거래처 등록, 거래처 정보까지 저장.
     */
    private int BusinessContractSuccessSave(Map<String, Object>param) {
    	String accountKey = NowDateKey();
    	int iResult = 0;
    	param.put("account_id", accountKey);
    	iResult += businessService.BusinessContractSuccessSave(param);
    	if(iResult > 0) {
    		iResult += businessService.BusinessContractSuccessSave_2(param);
    	}
    	return iResult;
    }
    /* 
	 * part		: 영업
     * method 	: CarSelectList
     * comment 	: 고객사 관리 -> 법인차량 Select box 조회.
     */
    @GetMapping("Business/CarSelectList")
    private String CarSelectList(@RequestParam Map<String, Object>param) {
    	List<Map<String, Object>> resultList = new ArrayList<>();
    	resultList = businessService.CarSelectList(param);
    	
    	return new Gson().toJson(resultList);
    }
    /* 
	 * part		: 영업
     * method 	: CarList
     * comment 	: 고객사 관리 -> 법인차량 조회.
     */
    @GetMapping("Business/CarList")
    private String CarList(@RequestParam Map<String, Object>param) {
    	List<Map<String, Object>> resultList = new ArrayList<>();
    	resultList = businessService.CarList(param);
    	
    	System.out.println("uploadDir :: " + uploadDir);
    	
    	for (Map<String, Object> row : resultList) {
    		
    		Map<String, Object> paramMap = new HashMap<String, Object>();
    		
    		paramMap.put("car_number", row.get("car_number"));
    		paramMap.put("service_dt", row.get("service_dt"));
    		
    		System.out.println("car_number ::" + row.get("car_number").toString());
    		
            if (row.get("car_number") != null) {
                List<Map<String, Object>> files = businessService.CarFileList(paramMap);
                row.put("images", files);   // 이미지 배열로 넣는다!
            }
        }
    	
    	return new Gson().toJson(resultList);
    }
    /* 
	 * part		: 영업
     * method 	: CarSave
     * comment 	: 고객사 관리 -> 법인차량 저장
     */
    @PostMapping("Business/CarSave")
    private String CarSave(@RequestBody List<Map<String, Object>> paramList) {
    	
    	int iResult = 0;
    	
    	for (Map<String, Object> paramMap : paramList) {
            iResult += businessService.CarSave(paramMap);
        }
    	
    	JsonObject obj = new JsonObject();
    	
    	if(iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
    	} else {
    		obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
    	}
    	
    	return obj.toString();
    }
    
    /* 
	 * part		: 영업
     * method 	: CarNewSave
     * comment 	: 고객사 관리 -> 법인차량 등록 저장.
     */
    @PostMapping("Business/CarNewSave")
    private String CarNewSave(@RequestParam Map<String, Object> paramMap) {
    	
    	JsonObject obj =new JsonObject();
    	
    	if(businessService.CarNewSave(paramMap) > 0) {
    		obj.addProperty("code", 200);
    		obj.addProperty("message", "성공");
    	} else {
    		obj.addProperty("code", 400);
    		obj.addProperty("message", "실패");
    	}
    	
    	return obj.toString();
    }
    
    /*
	 * part		: 영업
     * method 	: CarFileLabelSave
     * comment 	: 고객사 관리 -> 법인차량 이미지 위치 라벨 수정 (image_id, car_number, image_label 목록)
     */
    @PostMapping("Business/CarFileLabelSave")
    private String CarFileLabelSave(@RequestBody List<Map<String, Object>> paramList) {

    	int iResult = 0;

    	for (Map<String, Object> paramMap : paramList) {
            iResult += businessService.CarFileLabelSave(paramMap);
        }

    	JsonObject obj = new JsonObject();

    	if(iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
    	} else {
    		obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
    	}

    	return obj.toString();
    }

    /*
	 * part		: 영업
     * method 	: CarFileDelete
     * comment 	: 고객사 관리 -> 법인차량 이미지 삭제
     */
    @DeleteMapping("Business/CarFileDelete")
    public String CarFileDelete(@RequestParam Map<String, Object> param) {
        JsonObject obj = new JsonObject();
        try {
            // ✅ 삭제할 파일 경로 구성
            if (fileStorageService != null) {
                String storedPath = String.valueOf(param.get("exterior_image"));
                if (!fileStorageService.exists(storedPath)) {
                    obj.addProperty("code", 404);
                    obj.addProperty("message", "파일이 존재하지 않습니다: " + storedPath);
                    return obj.toString();
                }
                // DB에 등록된 파일일 때만 저장소 파일도 삭제
                int s3Result = businessService.CarFileDelete(param);
                if (s3Result > 0) fileStorageService.delete(storedPath);
                obj.addProperty("code", s3Result > 0 ? 200 : 500);
                obj.addProperty("message", s3Result > 0 ? "파일 삭제 성공" : "DB 파일 정보 삭제 실패");
                return obj.toString();
            }
            Path filePath2 = Paths.get("src/main/resources/static" + param.get("exterior_image"));
            File file = filePath2.toFile();

            if (!file.exists()) {
                obj.addProperty("code", 404);
                obj.addProperty("message", "파일이 존재하지 않습니다: " + filePath2);
                return obj.toString();
            }

            boolean deleted = file.delete();
        	
        	int iResult = 0;
        	
        	iResult = businessService.CarFileDelete(param);

            if (deleted && iResult > 0) {
                obj.addProperty("code", 200);
                obj.addProperty("message", "파일 삭제 성공");
            } else {
                obj.addProperty("code", 500);
                obj.addProperty("message", "파일 삭제 실패 (삭제 권한 또는 잠금 확인)");
            }

        } catch (Exception e) {
            obj.addProperty("code", 500);
            obj.addProperty("message", "서버 오류: " + e.getMessage());
        }

        return obj.toString();
    }
    
    /* 
	 * part		: 영업
     * method 	: AccountEventSave
     * comment 	: 고객사 관리 -> 법인차량 이미지 저장
     */
	@PostMapping("Business/CarFilesUpload")
	private String CarFilesUpload(
	        @RequestParam("car_number") String car_number,
	        @RequestParam("service_dt") String service_dt,
	        @RequestParam("files") MultipartFile[] files,
	        @RequestParam(value = "labels", required = false) String labels
	) throws IOException {

	    JsonObject obj = new JsonObject();

	    try {

	        // 파일 순서와 같은 순서의 위치 라벨 목록 (JSON 문자열 배열, 없으면 라벨 없이 저장)
	        String[] labelArr = (labels == null || labels.isEmpty()) ? new String[0] : new Gson().fromJson(labels, String[].class);

	        List<Map<String, Object>> insertedFiles = new ArrayList<>();
	        // ------------------------------
	        // 2) 업로드 파일 저장 처리
	        // ------------------------------
	        for (int i = 0; i < files.length; i++) {
	            MultipartFile file = files[i];

	            String originalFileName = file.getOriginalFilename();
	            String imagePath = fileStorageService.upload(file, "car", service_dt, car_number);

	            // ------------------------------
	            // 4) DB 저장
	            // ------------------------------
	            Map<String, Object> param = new HashMap<>();
	            param.put("car_number", car_number);
	            param.put("service_dt", service_dt);
	            param.put("exterior_image", imagePath);
	            param.put("image_name", originalFileName);
	            param.put("image_label", i < labelArr.length ? labelArr[i] : null);

	            businessService.SaveCarFile(param);

	            insertedFiles.add(param);
	        }

	        // ------------------------------
	        // 5) 응답 구성
	        // ------------------------------
	        obj.addProperty("code", 200);
	        obj.addProperty("message", "업로드 성공");
	        obj.add("images", new Gson().toJsonTree(insertedFiles));

	    } catch (Exception e) {
	        obj.addProperty("code", 400);
	        obj.addProperty("message", "업로드 실패: " + e.getMessage());
	    }

	    return obj.toString();
	}
    
    /* 
	 * part		: 영업
     * method 	: CookWearList
     * comment 	: 고객사 관리 -> 조리복 재고 조회.
     */
    @GetMapping("Business/CookWearList")
    private String CookWearList(@RequestParam Map<String, Object>param) {
    	List<Map<String, Object>> resultList = new ArrayList<>();
    	resultList = businessService.CookWearList(param);
    	
    	return new Gson().toJson(resultList);
    }
    
    /* 
	 * part		: 영업
     * method 	: CookWearList
     * comment 	: 고객사 관리 -> 조리복 분출 내역 조회.
     */
    @GetMapping("Business/CookWearOutList")
    private String CookWearOutList(@RequestParam Map<String, Object>param) {
    	List<Map<String, Object>> resultList = new ArrayList<>();
    	resultList = businessService.CookWearOutList(param);
    	
    	return new Gson().toJson(resultList);
    }
    
    /* 
	 * part		: 영업
     * method 	: CookWearList
     * comment 	: 고객사 관리 -> 조리복 신규 주문 조회
     */
    @GetMapping("Business/CookWearNewList")
    private String CookWearNewList(@RequestParam Map<String, Object>param) {
    	List<Map<String, Object>> resultList = new ArrayList<>();
    	resultList = businessService.CookWearNewList(param);
    	
    	return new Gson().toJson(resultList);
    }
    
    /* 
	 * part		: 영업
     * method 	: CookWearSave
     * comment 	: 고객사 관리 -> 조리복 재고 저장
     */
    @SuppressWarnings("unchecked")
	@PostMapping("Business/CookWearSave")
    private String CookWearSave(@RequestBody Map<String, Object> payload) {
    	
    	int iResult = 0;
    	
    	// stockList 꺼내기
        Map<String, Object> stockList = (Map<String, Object>) payload.get("stockList");
        List<Map<String, Object>> stockItems = (List<Map<String, Object>>) stockList.get("list");

        // outList 꺼내기
        Map<String, Object> outList = (Map<String, Object>) payload.get("outList");
        List<Map<String, Object>> outItems = (List<Map<String, Object>>) outList.get("list");

        // newList 꺼내기
        Map<String, Object> newList = (Map<String, Object>) payload.get("newList");
        List<Map<String, Object>> newItems = (List<Map<String, Object>>) newList.get("list");
        
        // 조리복 재고현황 저장
        if (!stockItems.isEmpty()) {
        	for (Map<String, Object> paramMap : stockItems) {
        		paramMap.put("orign_qty", paramMap.get("current_qty"));
                iResult += businessService.CookWearSave(paramMap);
            }
        }
    	
        // 조리복 분출현황 저장
        if (!outItems.isEmpty()) {
        	for (Map<String, Object> paramMap : outItems) {
                iResult += businessService.CookWearOutSave(paramMap);
            }
        }
        
        // 조리복 주문현황 저장
        if (!newItems.isEmpty()) {
        	for (Map<String, Object> paramMap : newItems) {
                iResult += businessService.CookWearNewSave(paramMap);
            }
        }
        
    	JsonObject obj = new JsonObject();
    	
    	if(iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
    	} else {
    		obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
    	}
    	
    	return obj.toString();
    }
    
    /* 
	 * part		: 영업
     * method 	: CookWearSaveV2
     * comment 	: 고객사 관리 -> 조리복 품목 저장.
     */
    @PostMapping("Business/CookWearSaveV2")
    private String CookWearSaveV2(@RequestBody Map<String, Object> paramMap) {
    	
    	JsonObject obj =new JsonObject();
    	
    	if(businessService.CookWearSaveV2(paramMap) > 0) {
    		obj.addProperty("code", 200);
    		obj.addProperty("message", "성공");
    	} else {
    		obj.addProperty("code", 400);
    		obj.addProperty("message", "실패");
    	}
    	
    	return obj.toString();
    }
    
    /* 
	 * part		: 영업
     * method 	: AccountEventList
     * comment 	: 고객사 관리 -> 고객사 행사관리 조회
     */
    @GetMapping("Business/AccountEventList")
    private String AccountEventList(@RequestParam Map<String, Object> param) {

        List<Map<String, Object>> eventList = businessService.AccountEventList(param);

        for (Map<String, Object> row : eventList) {
            Object eventId = row.get("event_id");

            if (eventId != null) {
                List<Map<String, Object>> files = businessService.EventFileList(eventId);
                row.put("images", files);   // 이미지 배열로 넣는다!
            }
        }

        return new Gson().toJson(eventList);
    }
    
    /* 
	 * part		: 영업
     * method 	: AccountEventFileDelete
     * comment 	: 고객사 관리 -> 고객사 행사관리 이미지 삭제
     */
    @DeleteMapping("Business/AccountEventFileDelete")
    public String AccountEventFileDelete(@RequestParam Map<String, Object> param) {
        JsonObject obj = new JsonObject();
        try {
            // ✅ 삭제할 파일 경로 구성
            if (fileStorageService != null) {
                String storedPath = String.valueOf(param.get("image_path"));
                if (!fileStorageService.exists(storedPath)) {
                    obj.addProperty("code", 404);
                    obj.addProperty("message", "파일이 존재하지 않습니다: " + storedPath);
                    return obj.toString();
                }
                // DB에 등록된 파일일 때만 저장소 파일도 삭제
                int s3Result = businessService.AccountEventFileDelete(param);
                if (s3Result > 0) fileStorageService.delete(storedPath);
                obj.addProperty("code", s3Result > 0 ? 200 : 500);
                obj.addProperty("message", s3Result > 0 ? "파일 삭제 성공" : "DB 파일 정보 삭제 실패");
                return obj.toString();
            }
            Path filePath2 = Paths.get("src/main/resources/static" + param.get("image_path"));
            File file = filePath2.toFile();

            if (!file.exists()) {
                obj.addProperty("code", 404);
                obj.addProperty("message", "파일이 존재하지 않습니다: " + filePath2);
                return obj.toString();
            }

            boolean deleted = file.delete();
        	
        	int iResult = 0;
        	
        	iResult = businessService.AccountEventFileDelete(param);

            if (deleted && iResult > 0) {
                obj.addProperty("code", 200);
                obj.addProperty("message", "파일 삭제 성공");
            } else {
                obj.addProperty("code", 500);
                obj.addProperty("message", "파일 삭제 실패 (삭제 권한 또는 잠금 확인)");
            }

        } catch (Exception e) {
            obj.addProperty("code", 500);
            obj.addProperty("message", "서버 오류: " + e.getMessage());
        }

        return obj.toString();
    }
    
    /* 
	 * part		: 영업
     * method 	: AccountEventSave
     * comment 	: 고객사 관리 -> 고객사 행사관리 저장
     */
	@PostMapping("Business/AccountEventSave")
    public Map<String, Object> AccountEventSave(@RequestBody Map<String, Object> param) {
		
        if (param.get("event_id") == null) {
            // 신규 저장
        	businessService.EventSave(param); 
            // param 안에 event_id 자동 매핑됨
        } else {
            // 수정 저장
        	businessService.EventUpdate(param);
        }
        return param; // event_id 포함됨
    }
	
	 /* 
	 * part		: 영업
     * method 	: AccountEventSave
     * comment 	: 고객사 관리 -> 고객사 행사관리 수정
     */
	@PostMapping("Business/AccountEventUpdate")
    public Map<String, Object> AccountEventUpdate(@RequestBody Map<String, Object> param) {
		
        if (param.get("event_id") == null) {
            // 신규 저장
        	businessService.EventSave(param); 
            // param 안에 event_id 자동 매핑됨
        } else {
            // 수정 저장
        	businessService.EventUpdate(param);
        }
        return param; // event_id 포함됨
    }
	
	/* 
	 * part		: 영업
     * method 	: AccountEventSave
     * comment 	: 고객사 관리 -> 고객사 행사관리 이미지 저장
     */
	@PostMapping("Business/AccountEventFilesUpload")
	private String uploadEventFiles(
	        @RequestParam("event_id") int eventId,
	        @RequestParam("files") MultipartFile[] files
	) throws IOException {

	    JsonObject obj = new JsonObject();

	    try {

	        // ------------------------------
	        // 2) DB에 저장할 image_order 조회
	        // ------------------------------
	        int nextOrder = businessService.GetNextImageOrder(eventId); 
	        // 없으면 1부터 시작

	        List<Map<String, Object>> insertedFiles = new ArrayList<>();

	        // ------------------------------
	        // 3) 업로드 파일 저장 처리
	        // ------------------------------
	        for (MultipartFile file : files) {

	            String originalFileName = file.getOriginalFilename();
	            String imagePath = fileStorageService.upload(file, "event", String.valueOf(eventId));

	            // ------------------------------
	            // 4) DB 저장
	            // ------------------------------
	            Map<String, Object> param = new HashMap<>();
	            param.put("event_id", eventId);
	            param.put("image_order", nextOrder++);
	            param.put("image_path", imagePath);
	            param.put("image_name", originalFileName);

	            businessService.SaveEventFile(param);

	            insertedFiles.add(param);
	        }

	        // ------------------------------
	        // 5) 응답 구성
	        // ------------------------------
	        obj.addProperty("code", 200);
	        obj.addProperty("message", "업로드 성공");
	        obj.add("images", new Gson().toJsonTree(insertedFiles));

	    } catch (Exception e) {
	        obj.addProperty("code", 400);
	        obj.addProperty("message", "업로드 실패: " + e.getMessage());
	    }

	    return obj.toString();
	}
	/*
     * part		: 영업
     * method 	: AccountEctDietList
     * comment 	: 급식사업부 -> 영업관리 -> 고객사 상세 추가 식단가 조회
     */
    @GetMapping("Business/AccountEctDietList")
    public String AccountEctDietList(@RequestParam Map<String, Object> paramMap) {
    	List<Map<String, Object>> resultList = new ArrayList<>();
    	resultList = businessService.AccountEctDietList(paramMap);
    	
    	return new Gson().toJson(resultList);
    }
    
    /* 
	 * part		: 영업
     * method 	: AccountEctDietSave
     * comment 	: 고객사 상세 관리 -> 추가 식단가 저장
     */
    @SuppressWarnings("unchecked")
	@PostMapping("Business/AccountEctDietSave")
    public String AccountInfoSave(@RequestBody Map<String, Object> payload) {
    	
    	int iResult = 0;
    	
    	//List<Map<String, Object>> payloadList = new ArrayList<>();
    	
    	Map<String, Object> formData = (Map<String, Object>) payload.get("formData");
        Map<String, Object> payloadMap = new HashMap<String, Object>();
        
        payloadMap.putAll(formData);
        
        System.out.println("payloadMap ==================== :: " + payloadMap);
        
        iResult = businessService.AccountEctDietSave(payloadMap);
        
        JsonObject obj = new JsonObject();
    	
    	if(iResult > 0) {
    		obj.addProperty("code", 200);
    		obj.addProperty("message", "성공");
    	} else {
    		obj.addProperty("code", 400);
    		obj.addProperty("message", "실패");
    	}
    	
    	return obj.toString();
    }
    
    /*
     * part		: 영업
     * method 	: BusinessMemberList
     * comment 	: 영업관리 -> 일정관리 -> 영업팀 조회
     */
    @GetMapping("Business/BusinessMemberList")
    public String BusinessMemberList(@RequestParam Map<String, Object> paramMap) {
    	List<Map<String, Object>> resultList = new ArrayList<>();
    	resultList = businessService.BusinessMemberList(paramMap);
    	
    	return new Gson().toJson(resultList);
    }
    
    /*
     * part		: 영업
     * method 	: BusinessScheduleList
     * comment 	: 영업관리 -> 일정관리 -> 캘린더 조회
     */
    @GetMapping("Business/BusinessScheduleList")
    public String BusinessScheduleList(@RequestParam Map<String, Object> paramMap) {
    	List<Map<String, Object>> resultList = new ArrayList<>();
    	resultList = businessService.BusinessScheduleList(paramMap);
    	
    	return new Gson().toJson(resultList);
    }
    
    /*
     * part		: 영업
     * method 	: BusinessScheduleTodayList
     * comment 	: 메인화면 -> 당일 영업팀 일정 조회
     */
    @GetMapping("Business/BusinessScheduleTodayList")
    public String BusinessScheduleTodayList(@RequestParam Map<String, Object> paramMap) {
    	List<Map<String, Object>> resultList = new ArrayList<>();
    	resultList = businessService.BusinessScheduleTodayList(paramMap);
    	
    	return new Gson().toJson(resultList);
    }
    
    /* 
	 * part		: 영업
     * method 	: BusinessScheduleSave
     * comment 	: 영업관리 -> 일정관리 -> 캘린더 저장
     */
	@PostMapping("Business/BusinessScheduleSave")
	public String BusinessScheduleSave(@RequestBody Map<String, Object> paramMap) {
		
		int iResult = 0;
		iResult = businessService.BusinessScheduleSave(paramMap);
		
		JsonObject obj =new JsonObject();
    	
    	if(iResult > 0) {
			obj.addProperty("code", 200);
			obj.addProperty("message", "성공");
    	} else {
    		obj.addProperty("code", 400);
			obj.addProperty("message", "실패");
    	}
    	
    	return obj.toString();
	}
}
