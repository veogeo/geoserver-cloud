package org.veogeo.geoservercloud.printing;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.geoserver.printing.PrintingServletWrappingController;
import org.springframework.web.servlet.ModelAndView;

/** Restores MapFish path info at the servlet boundary after Spring routing. */
public final class GeoServerCloudPrintingController extends PrintingServletWrappingController {

    @Override
    protected ModelAndView handleRequestInternal(HttpServletRequest request, HttpServletResponse response)
            throws Exception {
        return super.handleRequestInternal(withPrintPathInfo(request), response);
    }

    static HttpServletRequest withPrintPathInfo(HttpServletRequest request) {
        String pathInfo = GeoServerCloudPrintingPathInfoFilter.pathInfoFor(request);
        if (pathInfo == null || pathInfo.equals(request.getPathInfo())) {
            return request;
        }
        return new HttpServletRequestWrapper(request) {
            @Override
            public String getPathInfo() {
                return pathInfo;
            }
        };
    }
}
