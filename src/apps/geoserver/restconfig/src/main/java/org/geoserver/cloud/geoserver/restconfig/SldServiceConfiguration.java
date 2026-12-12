/* (c) 2026 VeoGeo - GeoServer Cloud SLDService integration. */
package org.geoserver.cloud.geoserver.restconfig;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportResource;

/** Registers the existing GeoServer SLDService controllers in the REST configuration service. */
@Configuration(proxyBeanMethods = false)
@ImportResource("classpath:/org/geoserver/cloud/restconfig/sldservice-context.xml")
public class SldServiceConfiguration {}
