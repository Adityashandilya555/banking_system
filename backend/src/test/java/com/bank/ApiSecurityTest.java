package com.bank;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import com.bank.config.AdminSeeder;
import com.bank.repo.UserRepository;
import com.bank.security.JwtService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ApiSecurityTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired AdminSeeder seeder;
    @Autowired JwtService jwt;
    static final String ADMIN_PASSWORD = "test-admin-password";

    private String register() throws Exception {
        String u = UUID.randomUUID().toString().substring(0, 8);
        String body = """
            {"fullName":"Api %s","email":"%s@api.com","phone":"9876543210","username":"api%s","password":"secret-password-1"}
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
    void agentRouteReachesTheProxyAndSaysWhenNoAgentIsSetUp() throws Exception {
        mvc.perform(post("/agent/ask").header("Authorization", "Bearer " + register())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"hello\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("The assistant is not set up on this server."));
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
        mvc.perform(post("/api/transactions/withdraw").header("Authorization", "Bearer " + alice)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"accountId\":" + bobAcc + ",\"amount\":10}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void depositThenOverdraftReturns400() throws Exception {
        String t = register();
        long acc = openAccount(t);
        mvc.perform(post("/api/admin/deposits").header("Authorization", "Bearer " + adminToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"accountId\":" + acc + ",\"amount\":100}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.balanceAfter").value(100));
        mvc.perform(post("/api/transactions/withdraw").header("Authorization", "Bearer " + t)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"accountId\":" + acc + ",\"amount\":500}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Insufficient")));
    }

    private String adminToken() throws Exception {
        String res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"" + ADMIN_PASSWORD + "\"}"))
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
        mvc.perform(post("/api/admin/deposits").header("Authorization", "Bearer " + admin)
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
                        .content("{\"username\":\"admin\",\"password\":\"" + ADMIN_PASSWORD + "\"}"))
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

    @Test
    void customersCannotDepositIntoTheirOwnAccounts() throws Exception {   // issue #3
        String t = register();
        long acc = openAccount(t);
        mvc.perform(post("/api/admin/deposits").header("Authorization", "Bearer " + t)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"accountId\":" + acc + ",\"amount\":1000000}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/transactions/deposit").header("Authorization", "Bearer " + t)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"accountId\":" + acc + ",\"amount\":1000000}"))
                .andExpect(status().is4xxClientError());
        mvc.perform(get("/api/accounts/" + acc).header("Authorization", "Bearer " + t))
                .andExpect(jsonPath("$.balance").value(0));
    }

    @Test
    void oldPublicJwtSecretIsRefused() {   // issue #1
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> new JwtService("change-me-this-is-a-dev-only-secret-key-of-at-least-32-bytes", 60));
        org.junit.jupiter.api.Assertions.assertThrows(io.jsonwebtoken.security.WeakKeyException.class,
                () -> new JwtService("too-short", 60));
    }

    @Test
    void adminOnTheOldDefaultPasswordIsMovedToTheConfiguredOne() throws Exception {   // issue #2
        var admin = users.findByUsername("admin").orElseThrow();
        admin.setPasswordHash(encoder.encode("admin123"));
        users.save(admin);
        seeder.run();
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin123\"}"))
                .andExpect(status().isUnauthorized());
        adminToken();   // the configured password works
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> new AdminSeeder(users, encoder, "admin", "admin123"));
    }

    @Test
    void repeatedWrongPasswordsLockTheUsernameFor15Minutes() throws Exception {   // issue #4
        String u = UUID.randomUUID().toString().substring(0, 8);
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"fullName":"Lock %s","email":"%s@lock.com","phone":"9876543210","username":"lock%s","password":"right-password-1"}
                """.formatted(u, u, u))).andExpect(status().isCreated());
        for (int i = 0; i < 5; i++)
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"username\":\"lock" + u + "\",\"password\":\"wrong" + i + "\"}")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"lock" + u + "\",\"password\":\"right-password-1\"}"))
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Too many attempts")));
    }

    @Test
    void shortPasswordsAreRefusedAtSignUp() throws Exception {   // issue #4
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"fullName":"Short Pw","email":"short@pw.com","phone":"9876543210","username":"shortpw","password":"secret1"}
                """)).andExpect(status().isBadRequest());
    }

    @Test
    void interestRunRefusesBadAndFuturePeriods() throws Exception {   // issue #7
        String admin = adminToken();
        mvc.perform(post("/api/admin/interest/run?period=not-a-month").header("Authorization", "Bearer " + admin))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/interest/run?period=" + java.time.YearMonth.now().plusMonths(1)).header("Authorization", "Bearer " + admin))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("future")));
    }

    @Test
    void logoutEndsTheSessionOnTheServer() throws Exception {   // issue #9
        String t = register();
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + t)).andExpect(status().isOk());
        mvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + t)).andExpect(status().isNoContent());
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + t)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/logout").header("Authorization", "Bearer not-a-token")).andExpect(status().isNoContent());
        var p = new com.bank.security.BankPrincipal(1L, "same", "CUSTOMER", 1L);
        org.junit.jupiter.api.Assertions.assertNotEquals(jwt.issue(p), jwt.issue(p));   // same user, same second: still distinct
    }

    @Test
    void adminCanOnboardACustomerAndOpenTheirAccount() throws Exception {
        String admin = adminToken(), u = UUID.randomUUID().toString().substring(0, 8);
        String res = mvc.perform(post("/api/admin/customers").header("Authorization", "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {"fullName":"Branch %s","email":"%s@branch.com","phone":"","username":"branch%s","password":"temporary-pass-1"}
                            """.formatted(u, u, u)))   // phone left blank: optional
                .andExpect(status().isCreated()).andExpect(jsonPath("$.phone").doesNotExist()).andReturn().getResponse().getContentAsString();
        long id = om.readTree(res).get("id").asLong();
        mvc.perform(post("/api/admin/customers/" + id + "/accounts").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"CURRENT\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.accountNumber").value(org.hamcrest.Matchers.startsWith("CA")));
        String token = om.readTree(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"branch" + u + "\",\"password\":\"temporary-pass-1\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("token").asText();
        mvc.perform(get("/api/accounts").header("Authorization", "Bearer " + token)).andExpect(jsonPath("$.length()").value(1));
    }

    // the sign-in limits are per IP: these tests use their own addresses so they don't share 127.0.0.1's budget
    private static RequestPostProcessor from(String ip) { return r -> { r.setRemoteAddr(ip); return r; }; }

    private String signUpFrom(String ip) throws Exception {
        String u = "ip" + UUID.randomUUID().toString().substring(0, 8);
        mvc.perform(post("/api/auth/register").with(from(ip)).contentType(MediaType.APPLICATION_JSON).content("""
                {"fullName":"Ip %s","email":"%s@ip.com","phone":"","username":"%s","password":"right-password-1"}
                """.formatted(u, u, u))).andExpect(status().isCreated());
        return u;
    }

    private int loginFrom(String ip, String username, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").with(from(ip)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}")).andReturn().getResponse().getStatus();
    }

    @Test
    void parallelWrongPasswordsStillStopAtTheLimit() throws Exception {
        String u = signUpFrom("10.0.1.1");
        ExecutorService pool = Executors.newFixedThreadPool(15);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> tries = new ArrayList<>();
        for (int i = 0; i < 15; i++) {
            int k = i;
            tries.add(pool.submit(() -> { go.await(); return loginFrom("10.0.1.1", u, "wrong" + k); }));
        }
        go.countDown();
        Map<Integer, Integer> byStatus = new TreeMap<>();
        for (Future<Integer> t : tries) byStatus.merge(t.get(), 1, Integer::sum);
        pool.shutdown();
        assertEquals(Map.of(401, 5, 429, 10), byStatus);   // only 5 passwords are ever compared
    }

    @Test
    void correctPasswordsDontUseUpTheIpLimit() throws Exception {
        String u = signUpFrom("10.0.1.2");
        for (int i = 0; i < 25; i++) assertEquals(200, loginFrom("10.0.1.2", u, "right-password-1"));   // limit: 20 wrong
    }

    @Test
    void passwordsOver72BytesAreRefusedWith400() throws Exception {
        // BCrypt's limit; 30 emoji are 60 characters but 120 bytes
        for (String pw : List.of("a".repeat(73), "\uD83D\uDE00".repeat(30)))
            mvc.perform(post("/api/auth/register").with(from("10.0.1.3")).contentType(MediaType.APPLICATION_JSON).content("""
                    {"fullName":"Long Pw","email":"long@pw.com","phone":"","username":"longpw","password":"%s"}
                    """.formatted(pw))).andExpect(status().isBadRequest());
    }
}
