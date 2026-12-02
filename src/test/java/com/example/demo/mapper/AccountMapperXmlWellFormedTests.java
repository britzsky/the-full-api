package com.example.demo.mapper;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.File;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Test;

// AccountMapper.xml이 XML 문법상 올바른지(부등호 CDATA 누락 등) 확인하는 테스트
class AccountMapperXmlWellFormedTests {

	@Test
	void AccountMapper_XML이_파싱된다() throws Exception {
		DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
		factory.setValidating(false);
		// MyBatis DTD를 인터넷에서 내려받지 않고 문법만 검사
		factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);

		assertNotNull(factory.newDocumentBuilder()
				.parse(new File("src/main/resources/mybatis-mapper/AccountMapper.xml")));
	}

	@Test
	void OperateMapper_XML이_파싱된다() throws Exception {
		DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
		factory.setValidating(false);
		factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);

		assertNotNull(factory.newDocumentBuilder()
				.parse(new File("src/main/resources/mybatis-mapper/OperateMapper.xml")));
	}
}
