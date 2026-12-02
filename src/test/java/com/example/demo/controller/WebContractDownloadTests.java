package com.example.demo.controller;

import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.example.demo.service.OperateService;

class WebContractDownloadTests {

	private static final String TOKEN = "TestLink1234";
	private final OperateService service = mock(OperateService.class);
	private final MockMvc mvc = MockMvcBuilders.standaloneSetup(
			new OperateController(service, null, null, null, null, null)).build();

	@Test
	void verifiedFormDownloadsNamedPdf() throws Exception {
		String filename = "예시요양원_예시근로자_800101_파출 근로계약서.pdf";
		byte[] pdf = { 37, 80, 68, 70 };
		when(service.WebContractIdentify(eq(TOKEN), argThat(param -> "800101".equals(param.get("birth6")))))
				.thenReturn(Map.of("code", 200));
		when(service.WebContractPdf(anyMap())).thenReturn(new OperateService.WebContractDownload(pdf, filename));

		mvc.perform(post("/sign/{token}/pdf", TOKEN).contentType(MediaType.APPLICATION_FORM_URLENCODED)
				.param("birth6", "800101"))
				.andExpect(status().isOk())
				.andExpect(content().contentType(MediaType.APPLICATION_PDF))
				.andExpect(content().bytes(pdf))
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(result -> {
					String disposition = result.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION);
					org.junit.jupiter.api.Assertions.assertEquals(filename, ContentDisposition.parse(disposition).getFilename());
					org.junit.jupiter.api.Assertions.assertEquals("attachment", ContentDisposition.parse(disposition).getType());
				});
	}

	@Test
	void expiredLinkDoesNotReadPdf() throws Exception {
		when(service.WebContractIdentify(eq(TOKEN), anyMap())).thenReturn(Map.of("code", 410, "message", "만료된 링크입니다."));
		mvc.perform(post("/sign/{token}/pdf", TOKEN).contentType(MediaType.APPLICATION_FORM_URLENCODED)
				.param("birth6", "800101"))
				.andExpect(status().isGone());
		verify(service, never()).WebContractPdf(anyMap());
	}
}
