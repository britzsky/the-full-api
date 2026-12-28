package com.example.demo.controller;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.demo.WebConfig;
import com.example.demo.service.UserService;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

@RestController
public class UserController {

	private final UserService userService;

	@Autowired
	public UserController(UserService userService, WebConfig webConfig) {
		this.userService = userService;
	}

	// 내부 연동용 user_id 문자열 정규화
	private String normalizeText(Object value) {
		return value == null ? "" : String.valueOf(value).trim();
	}

	/*
	 * method : Login
	 * comment : 로그인
	 */
	@PostMapping("/User/Login")
	public String Login(@RequestBody HashMap<String, Object> map) {
		Map<String, Object> resultMap = userService.Login(map);
		JsonObject obj = new JsonObject();

		// null 안전 처리
		String statusCode = "400";
		if (resultMap != null && resultMap.get("status_code") != null) {
			statusCode = String.valueOf(resultMap.get("status_code"));
		}

		// ✅ 1) 아이디/비번 실패 OR ✅ 2) 미승인(use_yn='N') 차단
		if (!"200".equals(statusCode)) {
			obj.addProperty("code", statusCode);

			if ("400".equals(statusCode)) {
				obj.addProperty("msg", "아이디 혹은 비밀번호를 확인하세요.");
			} else {
				obj.addProperty("msg", "승인되지 않은 계정입니다. 관리자에게 문의해주세요.");
			}
			return obj.toString();
		}

		// ===== 성공 응답 =====
		// ✅ 로그인 이력 저장
		try {
			Map<String, Object> historyParam = new HashMap<>();
			historyParam.put("user_id", String.valueOf(resultMap.get("user_id")));
			// 로그인 구분 (앱은 ANDROID / IOS 전달, 값이 없는 웹 로그인은 WEB)
			String loginType = normalizeText(map.get("login_type")).toUpperCase();
			historyParam.put("login_type", "ANDROID".equals(loginType) || "IOS".equals(loginType) ? loginType : "WEB");
			userService.InsertLoginHistory(historyParam);
		} catch (Exception e) {
			e.printStackTrace();
		}

		obj.addProperty("user_id", String.valueOf(resultMap.get("user_id")));
		obj.addProperty("user_type", String.valueOf(resultMap.get("user_type")));
		obj.addProperty("position", String.valueOf(resultMap.get("position")));
		
		String userId = String.valueOf(resultMap.get("user_id"));
		int position = Integer.parseInt(String.valueOf(resultMap.get("position")));

		if ("ceo".equals(userId)) {
			obj.addProperty("position_name", "CEO");
		} else if (position == 4) {
			// 실장(직책 4) 표시명
			obj.addProperty("position_name", "Director");
		} else if (position == 1) {
			// 팀장(직책 1) 표시명
			obj.addProperty("position_name", "Team Leader");
		} else if (position == 2) {
			// 파트장(직책 2) 표시명
			obj.addProperty("position_name", "Part Leader");
		} else if (position == 8) {
			obj.addProperty("position_name", "Dietitian");
		} else {
			obj.addProperty("position_name", "Manager");
		}
		
		obj.addProperty("department", String.valueOf(resultMap.get("department")));
		obj.addProperty("account_id", String.valueOf(resultMap.get("account_id")));
		obj.addProperty("user_name", String.valueOf(resultMap.get("user_name")));
		obj.addProperty("web_position", normalizeText(resultMap.get("web_position")).toUpperCase());

		obj.addProperty("code", statusCode);

		return obj.toString();
	}

	/*
	 * method : ApprovalPendingList
	 * comment : 승인대기 목록 조회
	 */
	@GetMapping("/User/ApprovalPendingList")
	public Map<String, Object> ApprovalPendingList() {
		Map<String, Object> out = new HashMap<>();
		out.put("code", "200");
		out.put("list", userService.SelectApprovalPendingUsers(new HashMap<>()));
		return out;
	}

	/*
	 * method : ApprovalSave
	 * comment : 저장(ApprovalSave) 엔드포인트 추가: 프론트의 /User/ApprovalSave 대응
	 */
	@PostMapping("/User/ApprovalSave")
	@SuppressWarnings("unchecked")
	public Map<String, Object> ApprovalSave(@RequestBody Map<String, Object> body) {
		Map<String, Object> out = new HashMap<>();
		try {
			// ✅ 승인 권한 체크: 개발팀(department=6) + 팀장(position=1)만 허용
			String requesterId = normalizeText(body.get("requester_id"));
			if (requesterId.isEmpty()) {
				out.put("code", "403");
				out.put("msg", "요청자 정보가 없습니다.");
				return out;
			}

			Map<String, Object> requesterParam = new HashMap<>();
			requesterParam.put("user_id", requesterId);
			List<Map<String, Object>> requesterInfoList = userService.SelectUserInfo(requesterParam);
			if (requesterInfoList == null || requesterInfoList.isEmpty()) {
				out.put("code", "403");
				out.put("msg", "요청자 정보를 확인할 수 없습니다.");
				return out;
			}

			Map<String, Object> requesterInfo = requesterInfoList.get(0);
			String department = normalizeText(requesterInfo.get("department"));
			String position = normalizeText(requesterInfo.get("position"));
			if (!"6".equals(department) || !"1".equals(position)) {
				out.put("code", "403");
				out.put("msg", "승인 권한이 없습니다.");
				return out;
			}

			Object listObj = body.get("list");
			List<Map<String, Object>> list = (List<Map<String, Object>>) listObj;

			int updated = userService.ApprovalSave(list, requesterId);
			out.put("code", "200");
			out.put("updated", updated);
		} catch (Exception e) {
			e.printStackTrace();
			out.put("code", "400");
			out.put("msg", "승인 저장 처리 중 오류가 발생했습니다: " + e.getMessage());
		}
		return out;
	}

	/*
	 * method : UserDelYnSave
	 * comment : 사용자 재직/퇴사 저장
	 */
	@PostMapping("/User/UserDelYnSave")
	public Map<String, Object> UserDelYnSave(@RequestBody Map<String, Object> body) {
		Map<String, Object> out = new HashMap<>();
		try {
			String userId = String.valueOf(body.get("user_id"));
			String delYn = String.valueOf(body.get("del_yn")).toUpperCase();

			if (userId == null || userId.trim().isEmpty()) {
				out.put("code", "400");
				out.put("msg", "user_id가 비어 있습니다.");
				return out;
			}

			if (!"Y".equals(delYn) && !"N".equals(delYn)) {
				out.put("code", "400");
				out.put("msg", "del_yn 값이 올바르지 않습니다. (Y 또는 N)");
				return out;
			}

			Map<String, Object> param = new HashMap<>();
			param.put("user_id", userId);
			param.put("del_yn", delYn);

			int updated = userService.UpdateUserDelYn(param);
			out.put("code", "200");
			out.put("updated", updated);
		} catch (Exception e) {
			out.put("code", "400");
			out.put("msg", "처리 중 오류가 발생했습니다.");
		}
		return out;
	}

	// 직책 코드의 서열을 반환 (작을수록 높음): 대표(0) > 실장(4) > 팀장(1) > 파트장(2) > 매니저(3,5,6,7) > 영양사(8)·미지정
	static int positionRank(String position) {
		switch (position) {
			case "0": return 0;
			case "4": return 1;
			case "1": return 2;
			case "2": return 3;
			case "3": case "5": case "6": case "7": return 4;
			case "8": case "": return 5;
			default: return -1; // 정의되지 않은 코드는 가장 높게 보아 변경을 막는다
		}
	}

	// 내 정보 수정 시 구분·부서·승인 여부는 저장된 값으로 고정하고, 본인보다 높은 직책이면 오류 문구를 반환
	static String applyProfileLimits(Map<String, Object> info, Map<String, Object> saved) {
		String savedPosition = saved.get("position") == null ? "" : String.valueOf(saved.get("position")).trim();
		String newPosition = info.get("position") == null ? "" : String.valueOf(info.get("position")).trim();
		// 저장된 직책이 정의되지 않은 코드면 가장 낮은 직책으로 본다
		int savedRank = positionRank(savedPosition) < 0 ? 5 : positionRank(savedPosition);
		if (!newPosition.equals(savedPosition) && positionRank(newPosition) < savedRank) {
			return "본인 직책보다 높은 직책으로는 변경할 수 없습니다.";
		}
		info.put("user_type", saved.get("user_type"));
		info.put("department", saved.get("department"));
		info.remove("use_yn");
		return null;
	}

	/*
	 * method : UserRgt
	 * comment : 회원가입 신규 등록, 내 정보 수정(is_update) 저장
	 */
	@PostMapping("/User/UserRgt")
	public String UserRgt(@RequestBody Map<String, Object> paramMap) {

		JsonObject obj = new JsonObject();
		int iResult = 0;

		try {
			Map<String, Object> info = (Map<String, Object>) paramMap.get("info");
			Map<String, Object> detail = (Map<String, Object>) paramMap.get("detail");
			Map<String, Object> reqAccountMember = (Map<String, Object>) paramMap.get("account_member");
			Map<String, Object> accountMember = null;

			if (info == null || detail == null) {
				obj.addProperty("code", 400);
				obj.addProperty("message", "요청 형식이 올바르지 않습니다.");
				return obj.toString();
			}

			String userType = info == null ? "" : String.valueOf(info.getOrDefault("user_type", "")).trim();
			String userId = info == null ? "" : String.valueOf(info.getOrDefault("user_id", "")).trim();
			String isUpdateRaw = String.valueOf(paramMap.getOrDefault("is_update", "")).trim();
			boolean isUpdate = "true".equalsIgnoreCase(isUpdateRaw) || "y".equalsIgnoreCase(isUpdateRaw)
					|| "1".equals(isUpdateRaw);
			// 회원가입은 요청값과 관계없이 항상 승인 대기 상태로 저장
			if (!isUpdate) {
				info.put("use_yn", "N");
			}

			if (userId.isEmpty()) {
				obj.addProperty("code", 400);
				obj.addProperty("message", "user_id는 필수입니다.");
				return obj.toString();
			}

			Map<String, Object> userIdParam = new HashMap<>();
			userIdParam.put("user_id", userId);
			int existsUserId = userService.CountUserId(userIdParam);
			if (existsUserId > 0 && !isUpdate) {
				obj.addProperty("code", 400);
				obj.addProperty("message", "이미 사용 중인 아이디입니다.");
				return obj.toString();
			}

			// 내 정보 수정은 저장된 본인 정보를 기준으로 바꿀 수 있는 범위를 제한
			if (isUpdate) {
				List<Map<String, Object>> savedList = userService.SelectUserInfo(userIdParam);
				if (savedList == null || savedList.isEmpty()) {
					obj.addProperty("code", 400);
					obj.addProperty("message", "사용자 정보를 확인할 수 없습니다.");
					return obj.toString();
				}
				String limitMessage = applyProfileLimits(info, savedList.get(0));
				if (limitMessage != null) {
					obj.addProperty("code", 400);
					obj.addProperty("message", limitMessage);
					return obj.toString();
				}
				// 상세 정보도 확인한 본인 아이디로만 저장
				detail.put("user_id", userId);
				info.put("user_id", userId);
				userType = String.valueOf(info.get("user_type")).trim();
			}

			if ("4".equals(userType)) {
				info.put("department", 7); // 통합/유틸은 현장(7) 고정
				String positionType = "";
				if (reqAccountMember != null && reqAccountMember.get("position_type") != null) {
					positionType = String.valueOf(reqAccountMember.get("position_type")).trim();
				}
				if (positionType.isEmpty() && info != null && info.get("util_member_type") != null) {
					positionType = String.valueOf(info.get("util_member_type")).trim();
				}

				if (!"6".equals(positionType) && !"7".equals(positionType)) {
					obj.addProperty("code", 400);
					obj.addProperty("message", "통합/유틸 구분값이 필요합니다.");
					return obj.toString();
				}

				// 통합/유틸 인력의 member_id는 기존값 재사용, 없으면 기존 키 생성 로직으로 신규 발급
				String utilMemberId = userService.SelectUtilMemberIdByUserId(userIdParam);
				if (utilMemberId == null || utilMemberId.trim().isEmpty()) {
					utilMemberId = userService.NowDateKey();
				}

				accountMember = new HashMap<>();
				accountMember.put("member_id", utilMemberId);
				accountMember.put("account_id", "6".equals(positionType) ? "2" : "1"); // 유틸:2, 통합:1
				accountMember.put("name", info == null ? "" : info.get("user_name"));
				accountMember.put("join_dt", info == null ? null : info.get("join_dt"));
				accountMember.put("del_yn", "N");
				accountMember.put("display_yn", "Y");
				accountMember.put("position_type", Integer.valueOf(positionType)); // 유틸:6, 통합:7
				accountMember.put("address", detail == null ? null : detail.get("address"));
				accountMember.put("phone", detail == null ? null : detail.get("phone"));
				accountMember.put("note", reqAccountMember == null ? null : reqAccountMember.get("note"));
				accountMember.put("user_id", userId);
			}

			iResult += userService.UserRgtAll(info, detail, accountMember);

			if (iResult > 0) {
				obj.addProperty("code", 200);
				obj.addProperty("message", "성공");
			} else {
				obj.addProperty("code", 400);
				obj.addProperty("message", "실패");
			}
		} catch (Exception e) {
			e.printStackTrace();
			obj.addProperty("code", 400);
			obj.addProperty("message", e.getMessage() == null ? "실패" : e.getMessage());
		}

		return obj.toString();
	}

	// 사용자 관리 화면(본사 관리 > 사용자 관리 탭)을 쓸 수 있는 사용자인지 판정
	// 화면 탭 권한과 같은 기준: 대표(0)·개발팀(6) 부서이거나 대표(0)·팀장(1)·실장(4) 직책, 또는 지정 아이디
	static boolean canManageUsers(Map<String, Object> saved) {
		if (saved == null) return false;
		String userId = saved.get("user_id") == null ? "" : String.valueOf(saved.get("user_id")).trim();
		String department = saved.get("department") == null ? "" : String.valueOf(saved.get("department")).trim();
		String position = saved.get("position") == null ? "" : String.valueOf(saved.get("position")).trim();
		return "si1".equals(userId) || "0".equals(department) || "6".equals(department)
				|| "0".equals(position) || "1".equals(position) || "4".equals(position);
	}

	/*
	 * method : UserRgt_v2
	 * comment : 사용자 일괄 등록 (배열), 사용자 관리 화면 전용
	 */
	@PostMapping("/User/UserRgt_v2")
	public String UserRgt_v2(@RequestBody List<Map<String, Object>> items,
			@RequestParam(value = "requester_id", required = false) String requesterIdRaw) {

		JsonObject obj = new JsonObject();

		try {
			// 요청자가 사용자 관리 권한을 가진 재직 계정인지 저장된 정보로 확인
			String requesterId = normalizeText(requesterIdRaw);
			Map<String, Object> requesterParam = new HashMap<>();
			requesterParam.put("user_id", requesterId);
			List<Map<String, Object>> requesterInfoList = requesterId.isEmpty() ? null
					: userService.SelectUserInfo(requesterParam);
			if (requesterInfoList == null || requesterInfoList.isEmpty()
					|| !canManageUsers(requesterInfoList.get(0))) {
				obj.addProperty("code", 403);
				obj.addProperty("message", "사용자 관리 권한이 없습니다.");
				return obj.toString();
			}

			if (items == null || items.isEmpty()) {
				obj.addProperty("code", 400);
				obj.addProperty("message", "요청 데이터가 없습니다.");
				return obj.toString();
			}

			List<Map<String, Object>> infoList = new java.util.ArrayList<>();
			List<Map<String, Object>> detailList = new java.util.ArrayList<>();
			List<Map<String, Object>> accountMemberList = new java.util.ArrayList<>();

			for (Map<String, Object> paramMap : items) {
				Map<String, Object> info = (Map<String, Object>) paramMap.get("info");
				Map<String, Object> detail = (Map<String, Object>) paramMap.get("detail");
				Map<String, Object> reqAccountMember = (Map<String, Object>) paramMap.get("account_member");
				Map<String, Object> accountMember = null;

				if (info == null || detail == null) {
					obj.addProperty("code", 400);
					obj.addProperty("message", "요청 형식이 올바르지 않습니다.");
					return obj.toString();
				}

				String userType = String.valueOf(info.getOrDefault("user_type", "")).trim();
				String userId = String.valueOf(info.getOrDefault("user_id", "")).trim();
				String isUpdateRaw = String.valueOf(paramMap.getOrDefault("is_update", "")).trim();
				boolean isUpdate = "true".equalsIgnoreCase(isUpdateRaw) || "y".equalsIgnoreCase(isUpdateRaw)
						|| "1".equals(isUpdateRaw);

				if (!isUpdate && !info.containsKey("use_yn")) {
					info.put("use_yn", "N");
				}

				if (userId.isEmpty()) {
					obj.addProperty("code", 400);
					obj.addProperty("message", "user_id는 필수입니다.");
					return obj.toString();
				}

				Map<String, Object> userIdParam = new HashMap<>();
				userIdParam.put("user_id", userId);
				int existsUserId = userService.CountUserId(userIdParam);
				if (existsUserId > 0 && !isUpdate) {
					obj.addProperty("code", 400);
					obj.addProperty("message", "이미 사용 중인 아이디입니다. (" + userId + ")");
					return obj.toString();
				}

				if ("4".equals(userType)) {
					info.put("department", 7);
					String positionType = "";
					if (reqAccountMember != null && reqAccountMember.get("position_type") != null) {
						positionType = String.valueOf(reqAccountMember.get("position_type")).trim();
					}
					if (positionType.isEmpty() && info.get("util_member_type") != null) {
						positionType = String.valueOf(info.get("util_member_type")).trim();
					}
					if (!"6".equals(positionType) && !"7".equals(positionType)) {
						obj.addProperty("code", 400);
						obj.addProperty("message", "통합/유틸 구분값이 필요합니다. (" + userId + ")");
						return obj.toString();
					}

					String utilMemberId = userService.SelectUtilMemberIdByUserId(userIdParam);
					if (utilMemberId == null || utilMemberId.trim().isEmpty()) {
						utilMemberId = userService.NowDateKey();
					}

					accountMember = new HashMap<>();
					accountMember.put("member_id", utilMemberId);
					accountMember.put("account_id", "6".equals(positionType) ? "2" : "1");
					accountMember.put("name", info.get("user_name"));
					accountMember.put("join_dt", info.get("join_dt"));
					accountMember.put("del_yn", "N");
					accountMember.put("display_yn", "Y");
					accountMember.put("position_type", Integer.valueOf(positionType));
					accountMember.put("address", detail.get("address"));
					accountMember.put("phone", detail.get("phone"));
					accountMember.put("note", reqAccountMember == null ? null : reqAccountMember.get("note"));
					accountMember.put("user_id", userId);
				}

				infoList.add(info);
				detailList.add(detail);
				accountMemberList.add(accountMember);
			}

			int iResult = userService.UserRgtAllBatch(infoList, detailList, accountMemberList);

			if (iResult > 0) {
				obj.addProperty("code", 200);
				obj.addProperty("message", "성공");
			} else {
				obj.addProperty("code", 400);
				obj.addProperty("message", "실패");
			}
		} catch (Exception e) {
			e.printStackTrace();
			obj.addProperty("code", 400);
			obj.addProperty("message", e.getMessage() == null ? "실패" : e.getMessage());
		}

		return obj.toString();
	}

	/*
	 * method : SelectUserInfo
	 * comment : 직원 정보 조회
	 */
	@GetMapping("/User/SelectUserInfo")
	public String SelectUserInfo(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = userService.SelectUserInfo(paramMap);
		return new Gson().toJson(resultList);
	}

	/*
	 * method : UserRecordSheetList
	 * comment : 신사업(일단,...)근태관리 조회
	 */
	@GetMapping("User/UserRecordSheetList")
	public String UserRecordSheetList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = userService.UserRecordSheetList(paramMap);
		return new Gson().toJson(resultList);
	}

	/*
	 * method : UserMemberList
	 * comment : 신사업(일단,...)근태관리 직원정보 조회
	 */
	@GetMapping("User/UserMemberList")
	public String UserMemberList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = userService.UserMemberList(paramMap);
		return new Gson().toJson(resultList);
	}

	/*
	 * method : UserManageList
	 * comment : 사용자 목록 조회
	 */
	@GetMapping("/User/UserManageList")
	public String UserManageList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = userService.UserManageList(paramMap);
		return new Gson().toJson(resultList);
	}

	/*
	 * method : ContractEndAccountList
	 * comment : 3개월 이내 종료업장 조회
	 */
	@GetMapping("/User/ContractEndAccountList")
	public String ContractEndAccountList() {
		List<Map<String, Object>> resultList = userService.ContractEndAccountList();
		return new Gson().toJson(resultList);
	}

	/*
	 * 메서드 : BirthdayMemberList
	 * 설명 : 이달 생일자 목록 조회
	 */
	@GetMapping("/User/BirthdayMemberList")
	public String BirthdayMemberList() {
		List<Map<String, Object>> resultList = userService.BirthdayMemberList();
		return new Gson().toJson(resultList);
	}

	/*
	 * method : UserBookmarkList
	 * comment : 대시보드 사용자별 북마크 목록 조회
	 */
	@GetMapping("/User/Bookmarklist")
	public String UserBookmarkList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = userService.UserBookmarkList(paramMap);
		return new Gson().toJson(resultList);
	}

	/*
	 * method : UserBookmarkSave
	 * comment : 대시보드 사용자별 북마크 저장
	 */
	@PostMapping("/User/BookmarkAdd")
	public String UserBookmarkSave(@RequestBody Map<String, Object> paramMap) {
		int iResult = userService.UserBookmarkSave(paramMap);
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
	 * method : UserBookmarkDelete
	 * comment : 대시보드 사용자별 북마크 삭제 처리
	 */
	@PostMapping("/User/BookmarkDelete")
	public String UserBookmarkDelete(@RequestBody Map<String, Object> paramMap) {
		int iResult = userService.UserBookmarkDelete(paramMap);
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
	 * method : UserTodoList
	 * comment : 대시보드 사용자별 할 일 목록 조회
	 */
	@GetMapping("/User/Todoslist")
	public String UserTodoList(@RequestParam Map<String, Object> paramMap) {
		List<Map<String, Object>> resultList = userService.UserTodoList(paramMap);
		return new Gson().toJson(resultList);
	}

	/*
	 * method : UserTodoSave
	 * comment : 대시보드 사용자별 할 일 저장
	 */
	@PostMapping("/User/TodoAdd")
	public String UserTodoSave(@RequestBody Map<String, Object> paramMap) {
		int iResult = userService.UserTodoSave(paramMap);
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
	 * method : UserTodoDelete
	 * comment : 대시보드 사용자별 할 일 삭제 처리
	 */
	@PostMapping("/User/TodoDelete")
	public String UserTodoDelete(@RequestBody Map<String, Object> paramMap) {
		int iResult = userService.UserTodoDelete(paramMap);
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
}
