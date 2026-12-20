package org.veogeo.geoservercloud.printing;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Properties;
import org.geoserver.platform.GeoServerExtensions;
import org.geoserver.platform.GeoServerResourceLoader;
import org.geoserver.platform.resource.Resource;
import org.geoserver.printing.PrintingServletWrappingController;
import org.springframework.web.servlet.ModelAndView;

/** Normalizes MapFish paths and initializes the stock print layout without remote images. */
public final class GeoServerCloudPrintingController extends PrintingServletWrappingController {
    private static final String STOCK_SHA256 =
            "24cd4b79f65e0e0d01cfc66f1bde96ff540d0e35e287dc58dcb8679542771ffc";

    @Override
    public void setInitParameters(Properties parameters) {
        // Match the upstream default directory only. Custom directories and layouts remain untouched.
        if (getPrintConfigEnvVariable() == null
                && lookupPrintConfigSystemProperty() == null
                && "config.yaml".equals(parameters.getProperty("config"))) {
            initializeStockLayout();
        }
        super.setInitParameters(parameters);
    }

    private static void initializeStockLayout() {
        Resource config = GeoServerExtensions.bean(GeoServerResourceLoader.class).get("printing/config.yaml");
        try {
            boolean replace = config.getType() == Resource.Type.UNDEFINED;
            if (config.getType() == Resource.Type.RESOURCE) {
                try (InputStream current = config.in()) {
                    byte[] bytes = current.readNBytes(4711);
                    String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
                    replace = STOCK_SHA256.equals(digest);
                }
            }
            if (!replace) {
                return;
            }
            // Read and validate the replacement before opening the resource for writing.
            byte[] replacement;
            try (InputStream stock = PrintingServletWrappingController.class.getResourceAsStream("default-config.yaml")) {
                if (stock == null) {
                    throw new IOException("Packaged printing configuration is missing");
                }
                replacement = stock.readAllBytes();
            }
            try (OutputStream out = config.out()) {
                out.write(replacement);
            }
        } catch (IOException | GeneralSecurityException error) {
            throw new IllegalStateException("Cannot initialize the stock printing configuration", error);
        }
    }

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
