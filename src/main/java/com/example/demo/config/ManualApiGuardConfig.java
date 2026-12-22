package com.example.demo.config;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// 화면에서 부르지 않는 수동 실행 API(매입·판가 재수집, 예산 비고 이월, 연차 프로시저)를 내부 키로 보호하는 설정
// 호출할 때 X-Internal-Secret 헤더에 internal.api.secret 값을 넣어야 하며, 서버에 값이 없으면 모두 거절한다.
@Configuration
public class ManualApiGuardConfig implements WebMvcConfigurer {

	private static final Logger log = LoggerFactory.getLogger(ManualApiGuardConfig.class);
	static final String HEADER = "X-Internal-Secret";
	static final String[] MANUAL_PATHS = {
			"/Account/WelstoryPurchaseSyncManual",
			"/Account/OurhomePurchaseSyncManual",
			"/Account/WelstoryPriceSyncManual",
			"/Account/WelstoryPriceExportManual",
			"/Account/OurhomePriceSyncManual",
			"/Operate/BudgetNoteCarryOverNow",
			"/Operate/AnnualLeaveRunProcedure"
	};

	private final String secret;

	public ManualApiGuardConfig(@Value("${internal.api.secret:}") String secret) {
		this.secret = secret.trim();
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(new HandlerInterceptor() {
			@Override
			public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
					throws Exception {
				if (matches(request.getHeader(HEADER))) return true;
				log.warn("수동 실행 API 거절: {} (내부 키 {})", request.getRequestURI(), secret.isEmpty() ? "미설정" : "불일치");
				response.setStatus(HttpServletResponse.SC_FORBIDDEN);
				response.setContentType("application/json;charset=UTF-8");
				response.getWriter().write("{\"code\":403,\"message\":\"실행 권한이 없습니다.\"}");
				return false;
			}
		}).addPathPatterns(MANUAL_PATHS);
	}

	// 요청 헤더의 키가 서버에 설정된 내부 키와 같은지 확인 (비교 시간으로 값을 추측하지 못하게 고정 시간 비교)
	private boolean matches(String given) {
		return !secret.isEmpty() && given != null && MessageDigest.isEqual(
				secret.getBytes(StandardCharsets.UTF_8), given.trim().getBytes(StandardCharsets.UTF_8));
	}
}
