ARG REPOSITORY=geoservercloud
ARG TAG=latest

FROM $REPOSITORY/geoserver:$TAG

# The geoserver image has the application. This image adds the main class and the settings of the service.
COPY target/classes/ BOOT-INF/classes/
COPY target/sldservice-libs/ BOOT-INF/lib/

# LOADER_MAIN is the main class started by the launcher.
# The services run at the root context path, the geoserver image defaults to /geoserver.
ENV LOADER_MAIN=org.geoserver.cloud.restconfig.RestConfigApplication \
    GEOSERVER_CONTEXT_PATH=""

# The shared image's AOT cache was trained without the REST-only plugin.
ENV AOT_MODE=off

# No AOT training here: this image adds SLDService to the REST application.
