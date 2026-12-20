package org.veogeo.geoservercloud.printing;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import java.io.IOException;
import org.springframework.core.Ordered;

/** Supplies MapFish with servlet path info for requests routed through Spring MVC. */
public final class GeoServerCloudPrintingPathInfoFilter implements Filter, Ordered {

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 20;
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (!(request instanceof HttpServletRequest httpRequest)) {
            chain.doFilter(request, response);
            return;
        }

        String pathInfo = pathInfoFor(httpRequest);
        if (pathInfo == null || pathInfo.equals(httpRequest.getPathInfo())) {
            chain.doFilter(request, response);
            return;
        }

        HttpServletRequest wrapped = new HttpServletRequestWrapper(httpRequest) {
            @Override
            public String getPathInfo() {
                return pathInfo;
            }
        };
        chain.doFilter(wrapped, response);
    }

    static String pathInfoFor(HttpServletRequest request) {
        String requestUri = request.getRequestURI();
        if (requestUri == null) {
            return null;
        }

        String contextPath = request.getContextPath();
        String applicationPath = requestUri;
        if (contextPath != null && !contextPath.isEmpty() && applicationPath.startsWith(contextPath)) {
            applicationPath = applicationPath.substring(contextPath.length());
        }

        int pdfPath = applicationPath.lastIndexOf("/pdf");
        if (pdfPath < 0) {
            return null;
        }

        int afterPdf = pdfPath + "/pdf".length();
        if (afterPdf != applicationPath.length() && applicationPath.charAt(afterPdf) != '/') {
            return null;
        }
        return applicationPath.substring(afterPdf);
    }
}
