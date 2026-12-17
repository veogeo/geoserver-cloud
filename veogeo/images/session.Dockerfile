ARG BASE_IMAGE
FROM ${BASE_IMAGE}
COPY session-libs/ /opt/additional_libs/
ENV AOT_MODE=off
