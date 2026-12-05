ARG BASE_IMAGE
FROM ${BASE_IMAGE}

# GeoNoXT-specific runtime configuration, applied after the shared service
# overlays and built in the same GitHub Actions run as the images it deploys.
COPY data_directory/ /opt/app/data_directory/
