package org.veogeo.geoservercloud.service.security;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.util.ContentCachingResponseWrapper;

/** Caches public tiles briefly and revalidates credentialed tiles after authorization. */
public final class BrowserTileCacheFilter implements Filter {

    // Anonymous tiles can be reused locally for five minutes. Credentialed requests
    // must reach the authorization chain on every request, including after logout.
    private static final String ANONYMOUS_CACHE = "private, max-age=300, must-revalidate";
    private static final String REVALIDATE_CACHE = "private, no-cache, must-revalidate";
    private static final String IDENTITY_VARY = "Authorization, Cookie, X-GSC-Username, X-GSC-Roles";

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (!(request instanceof HttpServletRequest httpRequest)
                || !(response instanceof HttpServletResponse httpResponse)
                || !isTileRequest(httpRequest)) {
            chain.doFilter(request, response);
            return;
        }

        var cached = new ContentCachingResponseWrapper(httpResponse);
        chain.doFilter(request, cached);
        String contentType = cached.getContentType();
        if (cached.getStatus() == 200 && contentType != null
                && contentType.toLowerCase(Locale.ROOT).startsWith("image/")
                && cached.getContentSize() > 0 && !httpResponse.isCommitted()) {
            String etag = imageEtag(cached.getContentAsByteArray());
            httpResponse.setHeader("Cache-Control", isAnonymousRequest(httpRequest)
                    ? ANONYMOUS_CACHE
                    : REVALIDATE_CACHE);
            httpResponse.setHeader("Pragma", null);
            httpResponse.setHeader("Expires", null);
            httpResponse.addHeader("Vary", IDENTITY_VARY);
            // The downstream security chain has already authorized this request.
            if (new ServletWebRequest(httpRequest, httpResponse).checkNotModified(etag)) {
                return;
            }
        }
        cached.copyBodyToResponse();
    }

    static boolean isAnonymousRequest(HttpServletRequest request) {
        if (request.getRemoteUser() != null || request.getUserPrincipal() != null) {
            return false;
        }
        for (String header : new String[] {"Authorization", "Cookie", "X-GSC-Username", "X-GSC-Roles"}) {
            if (request.getHeader(header) != null) {
                return false;
            }
        }
        // Some deployments accept an authkey in the URL. Never give such
        // requests a freshness lifetime, even if no identity header is present.
        for (String key : request.getParameterMap().keySet()) {
            if (key.toLowerCase(Locale.ROOT).matches(
                    "authkey|access_token|token|authorization|username|password|j_username|j_password|user|api_key|apikey")) {
                return false;
            }
        }
        return true;
    }

    static boolean isTileRequest(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (!"GET".equals(request.getMethod()) || path == null) {
            return false;
        }
        String normalized = path.toLowerCase(Locale.ROOT);
        String operation = parameter(request, "request");
        if (normalized.endsWith("/gwc/service/wmts")) {
            // WMTS GetTile dimensions are defined by the server's tile matrix.
            return "GetTile".equalsIgnoreCase(operation);
        }
        boolean gwc = normalized.endsWith("/gwc/service/wms");
        boolean tiledWms = (normalized.endsWith("/wms") || normalized.endsWith("/ows"))
                && "true".equalsIgnoreCase(parameter(request, "tiled"));
        return (gwc || tiledWms) && "GetMap".equalsIgnoreCase(operation)
                && dimension(parameter(request, "width")) && dimension(parameter(request, "height"));
    }

    private static String parameter(HttpServletRequest request, String name) {
        return request.getParameterMap().entrySet().stream()
                .filter(entry -> name.equalsIgnoreCase(entry.getKey()))
                .map(entry -> entry.getValue().length == 1 ? entry.getValue()[0] : "")
                .findFirst().orElse("");
    }

    private static boolean dimension(String value) {
        try {
            int size = Integer.parseInt(value);
            return size > 0 && size <= 512;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private static String imageEtag(byte[] bytes) {
        try {
            return "\"" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)) + "\"";
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime", exception);
        }
    }
}
