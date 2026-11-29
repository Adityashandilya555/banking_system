package com.bank;

import com.bank.web.AgentProxy;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import java.net.InetSocketAddress;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

class AgentProxyTest {

    @Test
    void forwardsTokenBodyAndQueryOnlyAndKeepsTheAgentsStatus() throws Exception {
        HttpServer agent = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String[] seen = new String[4];
        agent.createContext("/", ex -> {
            seen[0] = ex.getRequestMethod() + " " + ex.getRequestURI();
            seen[1] = ex.getRequestHeaders().getFirst("Authorization");
            seen[2] = new String(ex.getRequestBody().readAllBytes(), UTF_8);
            seen[3] = String.valueOf(ex.getRequestHeaders().containsKey("Cookie"));
            ex.getResponseHeaders().set("Content-Type", "application/json");
            byte[] out = "{\"message\":\"Your session has expired. Sign in again.\"}".getBytes(UTF_8);
            ex.sendResponseHeaders(401, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        agent.start();
        try {
            AgentProxy proxy = new AgentProxy("http://127.0.0.1:" + agent.getAddress().getPort() + "/");
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/agent/ask");
            req.setQueryString("days=7");
            req.addHeader("Authorization", "Bearer t0ken");
            req.addHeader("Cookie", "other=1");
            var res = proxy.forward(req, "{\"question\":\"hi\"}".getBytes(UTF_8));
            assertEquals(401, res.getStatusCode().value());  // the app signs out on 401, as it does locally
            assertArrayEquals(new String[]{"POST /agent/ask?days=7", "Bearer t0ken", "{\"question\":\"hi\"}", "false"}, seen);
        } finally {
            agent.stop(0);
        }
    }

    @Test
    void missingOrUnreachableAgentGivesClearErrorsNot401() throws Exception {
        var health = new MockHttpServletRequest("GET", "/agent/health");
        assertEquals(503, new AgentProxy("").forward(health, null).getStatusCode().value());
        assertEquals(502, new AgentProxy("http://127.0.0.1:1").forward(health, null).getStatusCode().value());
    }

    @Test
    void hostErrorPageWhileTheAgentRestartsBecomesAReadableMessage() throws Exception {
        HttpServer host = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        host.createContext("/", ex -> {
            byte[] out = "<html>Bad Gateway</html>".getBytes(UTF_8);
            ex.getResponseHeaders().set("Content-Type", "text/html");
            ex.sendResponseHeaders(502, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        host.start();
        try {
            var res = new AgentProxy("http://127.0.0.1:" + host.getAddress().getPort())
                    .forward(new MockHttpServletRequest("POST", "/agent/ask"), "{}".getBytes(UTF_8));
            assertEquals(502, res.getStatusCode().value());
            assertEquals(java.util.Map.of("message", AgentProxy.UNREACHABLE), res.getBody());
        } finally {
            host.stop(0);
        }
    }
}
