/* Copyright 2026 VeoGeo. GPL 2.0. */
package org.veogeo.geoservercloud.keepalive;

import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;

/** Runs a bounded, authenticated warmup inside the existing gateway request. */
@AutoConfiguration
@ConditionalOnProperty(name = "noxt.keepalive.enabled", havingValue = "true")
public class GatewayKeepaliveConfiguration {
    @Bean
    FilterRegistrationBean<Filter> noxtKeepaliveFilter(Environment env) {
        String key = env.getRequiredProperty("noxt.keepalive.key");
        if (key.length() < 32) throw new IllegalArgumentException("Keepalive key is too short");
        Map<String, URI> targets = new LinkedHashMap<>();
        for (String name : new String[]{"ACL", "REST", "WMS", "WFS", "WPS", "WCS", "GWC"}) {
            String base = env.getRequiredProperty("targets." + name.toLowerCase(java.util.Locale.ROOT));
            String path = name.equals("ACL") ? "/acl/actuator/health/liveness" : "/actuator/health/liveness";
            targets.put(name, URI.create(base.replaceAll("/+$", "") + path));
        }
        ZoneId zone = ZoneId.of(env.getProperty("noxt.keepalive.time-zone", "America/Mexico_City"));
        LocalTime start = LocalTime.parse(env.getProperty("noxt.keepalive.start", "08:00"));
        LocalTime end = LocalTime.parse(env.getProperty("noxt.keepalive.end", "11:40"));
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
        Filter filter = (request, response, chain) -> {
            HttpServletRequest req = (HttpServletRequest) request;
            HttpServletResponse res = (HttpServletResponse) response;
            if (!req.getRequestURI().equals("/_noxt/keepalive")) {
                chain.doFilter(request, response);
                return;
            }
            String supplied = req.getHeader("X-Noxt-Keepalive-Key");
            if (!req.getMethod().equals("POST") || supplied == null ||
                    !MessageDigest.isEqual(key.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8))) {
                res.sendError(403);
                return;
            }
            res.setHeader("Cache-Control", "no-store");
            LocalTime now = LocalTime.now(zone);
            if (now.isBefore(start) || now.isAfter(end.plusMinutes(1))) {
                res.setStatus(200);
                res.getWriter().write("{\"status\":\"outside_window\"}");
                return;
            }
            Map<String, CompletableFuture<Integer>> calls = new LinkedHashMap<>();
            targets.forEach((name, uri) -> {
                HttpRequest probe = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(120)).GET().build();
                calls.put(name, client.sendAsync(probe, HttpResponse.BodyHandlers.discarding())
                        .thenApply(HttpResponse::statusCode).exceptionally(error -> 0));
            });
            CompletableFuture.allOf(calls.values().toArray(CompletableFuture[]::new)).join();
            boolean healthy = calls.values().stream().allMatch(call -> call.join() == 200);
            res.setStatus(healthy ? 200 : 503);
            res.setContentType("application/json");
            String results = calls.entrySet().stream().map(entry ->
                    "\"" + entry.getKey() + "\":" + entry.getValue().join())
                    .collect(java.util.stream.Collectors.joining(","));
            res.getWriter().write("{" + results + "}");
        };
        FilterRegistrationBean<Filter> registration = new FilterRegistrationBean<>(filter);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        registration.addUrlPatterns("/_noxt/keepalive");
        return registration;
    }
}
