package com.bank.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Map;

/**
 * Passes /agent/** to the Ask CoreBank agent service (AGENT_URL), so the browser stays on one origin in production,
 * as the Angular dev proxy does locally. Only the caller's Authorization header and JSON body go through; the agent
 * checks that token with this API itself.
 */
@RestController
public class AgentProxy {
    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(10)).build();
    private final String agentUrl;
    public static final String UNREACHABLE = "The assistant service is not reachable. It may be starting up; try again in a minute.";

    public AgentProxy(@Value("${app.agent-url:}") String agentUrl) { this.agentUrl = agentUrl.replaceAll("/+$", ""); }

    @RequestMapping(path = "/agent/**", method = {RequestMethod.GET, RequestMethod.POST, RequestMethod.DELETE})
    public ResponseEntity<?> forward(HttpServletRequest req, @RequestBody(required = false) byte[] body) throws InterruptedException {
        if (agentUrl.isEmpty()) return problem(503, "The assistant is not set up on this server.");
        String query = req.getQueryString();
        HttpRequest.Builder out = HttpRequest.newBuilder(URI.create(agentUrl + req.getRequestURI() + (query == null ? "" : "?" + query)))
                .timeout(Duration.ofMinutes(3))  // an answer takes 30-60 s, plus the agent waking up on Render's free plan
                .method(req.getMethod(), body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(body));
        String auth = req.getHeader("Authorization");
        if (auth != null) out.header("Authorization", auth);
        if (body != null) out.header("Content-Type", MediaType.APPLICATION_JSON_VALUE);
        try {
            HttpResponse<byte[]> r = http.send(out.build(), HttpResponse.BodyHandlers.ofByteArray());
            // the agent always answers JSON; anything else is the host's own error page while the agent restarts or wakes
            if (!r.headers().firstValue("Content-Type").orElse("").startsWith(MediaType.APPLICATION_JSON_VALUE))
                return problem(502, UNREACHABLE);
            return ResponseEntity.status(r.statusCode()).contentType(MediaType.APPLICATION_JSON).body(r.body());
        } catch (HttpTimeoutException e) {
            return problem(504, "The assistant took too long to answer. Try again.");
        } catch (IOException e) {
            return problem(502, UNREACHABLE);
        }
    }

    private static ResponseEntity<Map<String, String>> problem(int status, String message) {
        return ResponseEntity.status(status).body(Map.of("message", message));
    }
}
