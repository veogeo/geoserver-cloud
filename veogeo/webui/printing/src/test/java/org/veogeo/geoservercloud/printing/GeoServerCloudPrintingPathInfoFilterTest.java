package org.veogeo.geoservercloud.printing;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class GeoServerCloudPrintingPathInfoFilterTest {

    private final GeoServerCloudPrintingPathInfoFilter filter = new GeoServerCloudPrintingPathInfoFilter();

    @Test
    void suppliesPathInfoForPdfInfoEndpoint() throws Exception {
        assertFilteredPathInfo("/pdf/info.json", "", "/info.json");
    }

    @Test
    void removesGeoserverContextBeforeDerivingPathInfo() throws Exception {
        assertFilteredPathInfo("/geoserver/pdf/create.json", "/geoserver", "/create.json");
    }

    @Test
    void suppliesEmptyPathInfoForPdfRoot() throws Exception {
        assertFilteredPathInfo("/pdf", "", "");
    }

    @Test
    void correctsExistingPathInfoForPdfRequests() throws Exception {
        var request = new MockHttpServletRequest("GET", "/pdf/info.json");
        request.setPathInfo("/existing");
        var response = new MockHttpServletResponse();
        filter.doFilter(
                request, response, (filtered, ignored) -> assertThat(((HttpServletRequest) filtered).getPathInfo())
                        .isEqualTo("/info.json"));
    }

    @Test
    void correctsEmptyPathInfoForPdfRequests() throws Exception {
        var request = new MockHttpServletRequest("POST", "/pdf/create.json");
        request.setPathInfo("");
        filter.doFilter(request, new MockHttpServletResponse(), (filtered, ignored) ->
                assertThat(((HttpServletRequest) filtered).getPathInfo()).isEqualTo("/create.json"));
    }

    @Test
    void preservesAlreadyCorrectPathInfo() throws Exception {
        var request = new MockHttpServletRequest("POST", "/pdf/print.pdf");
        request.setPathInfo("/print.pdf");
        filter.doFilter(request, new MockHttpServletResponse(), (filtered, ignored) -> assertThat(filtered).isSameAs(request));
    }

    @Test
    void restoresPostPathAtServletBoundary() {
        var request = new MockHttpServletRequest("POST", "/pdf/print.pdf");
        request.setPathInfo("");
        var normalized = GeoServerCloudPrintingController.withPrintPathInfo(request);
        assertThat(normalized.getPathInfo()).isEqualTo("/print.pdf");
        assertThat(normalized.getMethod()).isEqualTo("POST");
    }

    @Test
    void leavesNonPdfRequestsUntouched() throws Exception {
        var request = new MockHttpServletRequest("GET", "/web/pdf/info.json");
        var response = new MockHttpServletResponse();
        filter.doFilter(
                request, response, (filtered, ignored) -> assertThat(((HttpServletRequest) filtered).getPathInfo())
                        .isNull());
    }

    private void assertFilteredPathInfo(String uri, String contextPath, String expected) throws Exception {
        var request = new MockHttpServletRequest("GET", uri);
        request.setContextPath(contextPath);
        var response = new MockHttpServletResponse();
        filter.doFilter(
                request, response, (filtered, ignored) -> assertThat(((HttpServletRequest) filtered).getPathInfo())
                        .isEqualTo(expected));
    }
}
