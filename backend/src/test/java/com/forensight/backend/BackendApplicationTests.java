package com.forensight.backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest(properties = {
        "APP_USERNAME=test-investigator",
        "APP_PASSWORD=local-test-password",
        "spring.mongodb.uri=mongodb://127.0.0.1:27017/forensight_test?serverSelectionTimeoutMS=1000",
        "forensight.trufor.enabled=false"
})
class BackendApplicationTests {

    @Autowired WebApplicationContext context;
    @Autowired FilterChainProxy security;

    @Test void contextLoads() {}

    @Test void authenticationProtectsPrivateApi() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
        mvc.perform(get("/api/auth/check")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/pdf/report/nonexistent")).andExpect(status().isUnauthorized());
        String auth = "Basic " + java.util.Base64.getEncoder().encodeToString(
                "test-investigator:local-test-password".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        mvc.perform(get("/api/auth/check").header("Authorization", auth)).andExpect(status().isNoContent());
    }

    @Test void corsAllowsConfiguredOriginAndRejectsUnrelatedOrigin() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
        mvc.perform(options("/api/cases").header("Origin", "https://sindhujakamban.github.io")
                .header("Access-Control-Request-Method", "GET").header("Access-Control-Request-Headers", "Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://sindhujakamban.github.io"));
        mvc.perform(options("/api/cases").header("Origin", "https://unrelated.github.io")
                .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }
}
