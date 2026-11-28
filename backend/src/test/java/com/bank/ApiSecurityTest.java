package com.bank;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import java.util.UUID;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ApiSecurityTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;

    private String register() throws Exception {
        String u = UUID.randomUUID().toString().substring(0, 8);
        String body = """
            {"fullName":"Api %s","email":"%s@api.com","phone":"9876543210","username":"api%s","password":"secret1"}
            """.formatted(u, u, u);
        String res = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return om.readTree(res).get("token").asText();
    }

    private long openAccount(String token) throws Exception {
        String res = mvc.perform(post("/api/accounts").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"SAVINGS\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return om.readTree(res).get("id").asLong();
    }

    @Test
    void unauthenticatedRequestsGet401() throws Exception {
        mvc.perform(get("/api/accounts")).andExpect(status().isUnauthorized());
    }

    @Test
    void customerCannotReachAdminEndpoints() throws Exception {
        mvc.perform(get("/api/admin/accounts").header("Authorization", "Bearer " + register()))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerCannotTouchSomeoneElsesAccount() throws Exception {
        String alice = register(), bob = register();
        long bobAcc = openAccount(bob);
        mvc.perform(post("/api/transactions/deposit").header("Authorization", "Bearer " + alice)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"accountId\":" + bobAcc + ",\"amount\":10}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void depositThenOverdraftReturns400() throws Exception {
        String t = register();
        long acc = openAccount(t);
        mvc.perform(post("/api/transactions/deposit").header("Authorization", "Bearer " + t)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"accountId\":" + acc + ",\"amount\":100}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.balanceAfter").value(100));
        mvc.perform(post("/api/transactions/withdraw").header("Authorization", "Bearer " + t)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"accountId\":" + acc + ",\"amount\":500}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Insufficient")));
    }

    private String adminToken() throws Exception {
        String res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin123\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return om.readTree(res).get("token").asText();
    }

    private JsonNode overview(String admin) throws Exception {
        return om.readTree(mvc.perform(get("/api/admin/reports/overview?days=7").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void adminOverviewCountsNewActivity() throws Exception {
        String admin = adminToken();
        JsonNode before = overview(admin);   // the test database is shared, so compare before and after
        String t = register();
        long acc = openAccount(t);
        mvc.perform(post("/api/transactions/deposit").header("Authorization", "Bearer " + t)
                .contentType(MediaType.APPLICATION_JSON).content("{\"accountId\":" + acc + ",\"amount\":100}")).andExpect(status().isCreated());
        mvc.perform(post("/api/transactions/withdraw").header("Authorization", "Bearer " + t)
                .contentType(MediaType.APPLICATION_JSON).content("{\"accountId\":" + acc + ",\"amount\":40}")).andExpect(status().isCreated());
        JsonNode after = overview(admin);

        java.util.function.BiFunction<String, String, java.math.BigDecimal> diff =
                (a, b) -> after.at(a).decimalValue().subtract(before.at(b).decimalValue());
        org.junit.jupiter.api.Assertions.assertAll(
                () -> org.junit.jupiter.api.Assertions.assertEquals(0, diff.apply("/moneyIn", "/moneyIn").compareTo(new java.math.BigDecimal("100"))),
                () -> org.junit.jupiter.api.Assertions.assertEquals(0, diff.apply("/moneyOut", "/moneyOut").compareTo(new java.math.BigDecimal("40"))),
                () -> org.junit.jupiter.api.Assertions.assertEquals(0, diff.apply("/moneyHeld", "/moneyHeld").compareTo(new java.math.BigDecimal("60"))),
                () -> org.junit.jupiter.api.Assertions.assertEquals(2, after.get("txnCount").asLong() - before.get("txnCount").asLong()),
                () -> org.junit.jupiter.api.Assertions.assertEquals(1, after.get("customers").asLong() - before.get("customers").asLong()),
                () -> org.junit.jupiter.api.Assertions.assertEquals(1, after.at("/accountsByType/SAVINGS").asLong() - before.at("/accountsByType/SAVINGS").asLong()),
                () -> org.junit.jupiter.api.Assertions.assertTrue(after.get("daily").size() > 0));

        mvc.perform(get("/api/admin/reports/overview").header("Authorization", "Bearer " + t))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanLoginAndFreezeAccount() throws Exception {
        long acc = openAccount(register());
        String res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin123\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode n = om.readTree(res);
        String admin = n.get("token").asText();
        mvc.perform(patch("/api/admin/accounts/" + acc + "/freeze").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("FROZEN"));
        mvc.perform(get("/api/admin/reports/top-accounts?n=3").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/reports/monthly-interest").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk());
    }
}
