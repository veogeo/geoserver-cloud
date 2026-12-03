ARG BASE_IMAGE=geoserver-cloud-rest-oidc:local
FROM ${BASE_IMAGE}

# PropertiesLauncher loads these libraries alongside the existing OIDC JARs.
COPY sldservice-libs/ /opt/additional_libs/
