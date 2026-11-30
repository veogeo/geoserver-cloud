ARG BASE_IMAGE=geoserver-cloud-webui-oidc:local
FROM ${BASE_IMAGE}

# Runtime-loaded GeoServer Printing overlay and its extension libraries.
COPY printing-libs/ /opt/additional_libs/
ENV AOT_MODE=off
