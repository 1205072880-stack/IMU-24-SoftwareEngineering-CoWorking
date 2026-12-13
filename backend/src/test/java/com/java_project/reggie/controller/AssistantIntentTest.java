package com.java_project.reggie.controller;

import com.java_project.reggie.service.impl.LLMServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class AssistantIntentTest {
    @Test void configuredModelAndOfflineFallback() {
        LLMServiceImpl llm = new LLMServiceImpl();
        String endpoint = "https://model.invalid/chat";
        ReflectionTestUtils.setField(llm, "apiUrl", endpoint);
        ReflectionTestUtils.setField(llm, "apiKey", "test-only");
        ReflectionTestUtils.setField(llm, "model", "test-model");
        RestTemplate http = (RestTemplate) ReflectionTestUtils.getField(llm, "restTemplate");
        MockRestServiceServer server = MockRestServiceServer.bindTo(http).build();
        assertEquals("local", llm.parseUserIntent("清淡").get("source"));
        ReflectionTestUtils.setField(llm, "enabled", true);
        server.expect(requestTo(endpoint)).andExpect(header("Authorization","Bearer test-only"))
                .andExpect(jsonPath("$.model").value("test-model"))
                .andExpect(jsonPath("$.messages[1].content").value("吃点清爽的"))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"{\\\"taste\\\":\\\"清淡\\\"}\"}}]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(endpoint)).andRespond(withServerError());
        Map<String,Object> result = llm.parseUserIntent("吃点清爽的");
        assertEquals("model", result.get("source"));
        assertEquals("清淡", result.get("taste"));
        assertEquals("local", llm.parseUserIntent("吃点清爽的").get("source"));
        server.verify();
    }
}
