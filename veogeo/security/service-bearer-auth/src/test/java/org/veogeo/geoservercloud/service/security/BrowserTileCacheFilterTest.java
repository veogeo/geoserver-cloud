package org.veogeo.geoservercloud.service.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class BrowserTileCacheFilterTest {

    private final BrowserTileCacheFilter filter = new BrowserTileCacheFilter();

    private MockHttpServletRequest tile() {
        var request = new MockHttpServletRequest("GET", "/gwc/service/wms");
        request.addParameter("REQUEST", "GetMap");
        request.addParameter("WIDTH", "256");
        request.addParameter("HEIGHT", "256");
        return request;
    }

    private MockHttpServletResponse render(MockHttpServletRequest request, String image, int status) throws Exception {
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> {
            var http = (jakarta.servlet.http.HttpServletResponse) res;
            http.setStatus(status);
            http.setContentType("image/png");
            http.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
            http.getOutputStream().write(image.getBytes(StandardCharsets.UTF_8));
        });
        return response;
    }

    @Test
    void revalidatesOnlyAfterDownstreamAuthorization() throws Exception {
        var first = render(tile(), "image-one", 200);
        assertThat(first.getStatus()).isEqualTo(200);
        assertThat(first.getHeader("Cache-Control"))
                .contains("private", "max-age=300", "must-revalidate")
                .doesNotContain("no-cache", "no-store");
        assertThat(first.getHeaders("Vary")).anyMatch(value -> value.contains("Authorization"));
        String etag = first.getHeader("ETag");
        assertThat(etag).isNotBlank();

        var conditional = tile();
        conditional.addHeader("If-None-Match", etag);
        var unchanged = render(conditional, "image-one", 200);
        assertThat(unchanged.getStatus()).isEqualTo(304);
        assertThat(unchanged.getContentAsByteArray()).isEmpty();

        var changed = render(conditional, "image-two", 200);
        assertThat(changed.getStatus()).isEqualTo(200);
        assertThat(changed.getHeader("ETag")).isNotEqualTo(etag);

        var denied = render(conditional, "denied", 403);
        assertThat(denied.getStatus()).isEqualTo(403);
        assertThat(denied.getHeader("Cache-Control")).contains("no-store");
        assertThat(denied.getHeader("ETag")).isNull();
    }

    @Test
    void credentialedRequestsAlwaysRevalidate() throws Exception {
        for (String header : new String[] {"Authorization", "Cookie", "X-GSC-Username", "X-GSC-Roles"}) {
            var request = tile();
            request.addHeader(header, "test-value");
            var response = render(request, "image", 200);
            assertThat(response.getHeader("Cache-Control")).contains("private", "no-cache", "must-revalidate");
            assertThat(response.getHeaders("Vary")).anyMatch(value -> value.contains(header));
        }
        var query = tile();
        query.addParameter("authkey", "test-value");
        assertThat(render(query, "image", 200).getHeader("Cache-Control")).contains("no-cache");
        var principal = tile();
        principal.setRemoteUser("test-user");
        assertThat(render(principal, "image", 200).getHeader("Cache-Control")).contains("no-cache");
    }

    @Test
    void recognizesTiledWmsAndWmts() throws Exception {
        var wms = new MockHttpServletRequest("GET", "/ows");
        wms.addParameter("request", "GetMap");
        wms.addParameter("width", "256");
        wms.addParameter("height", "256");
        assertThat(BrowserTileCacheFilter.isTileRequest(wms)).isFalse();
        wms.addParameter("tiled", "true");
        assertThat(BrowserTileCacheFilter.isTileRequest(wms)).isTrue();
        var wmts = new MockHttpServletRequest("GET", "/gwc/service/wmts");
        wmts.addParameter("request", "GetTile");
        assertThat(BrowserTileCacheFilter.isTileRequest(wmts)).isTrue();
        var response = render(wmts, "tile", 200);
        assertThat(response.getHeader("ETag")).isNotBlank();
        wmts.addParameter("request", "GetCapabilities");
        assertThat(BrowserTileCacheFilter.isTileRequest(wmts)).isFalse();
    }

    @Test
    void excludesNonTileRequestsAndLargeImages() {
        var request = tile();
        request.setParameter("WIDTH", "2048");
        assertThat(BrowserTileCacheFilter.isTileRequest(request)).isFalse();
        request.setParameter("WIDTH", "256");
        request.setParameter("REQUEST", "GetCapabilities");
        assertThat(BrowserTileCacheFilter.isTileRequest(request)).isFalse();
        request.setParameter("REQUEST", "GetMap");
        request.setMethod("POST");
        assertThat(BrowserTileCacheFilter.isTileRequest(request)).isFalse();
    }
}
