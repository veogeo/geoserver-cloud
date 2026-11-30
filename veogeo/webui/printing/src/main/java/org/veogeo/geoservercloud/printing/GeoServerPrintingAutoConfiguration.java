/* (c) 2026 VeoGeo - overlay integration for GeoServer Cloud.
 * The GeoServer Printing extension itself remains upstream-owned.
 */
package org.veogeo.geoservercloud.printing;

import org.geoserver.spring.config.annotations.TranspileXmlConfig;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

@AutoConfiguration
@TranspileXmlConfig(locations = "jar:gs-printing-.*!/applicationContext.xml")
@Import(GeoServerPrintingAutoConfiguration_Generated.class)
public class GeoServerPrintingAutoConfiguration {

    @Bean
    GeoServerCloudPrintingPathInfoFilter geoServerCloudPrintingPathInfoFilter() {
        return new GeoServerCloudPrintingPathInfoFilter();
    }
}
