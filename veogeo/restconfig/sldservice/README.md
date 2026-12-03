# GeoServer Cloud REST SLDService overlay

This Cloud-owned module registers GeoServer's existing SLDService extension
inside the restconfig service. It contains only GeoServer Cloud and Spring
integration; it has no GeoNode imports or permission logic. GeoNode owns the
external /gsxt gateway and its dataset authorization.

The SLDService controllers and status bean are loaded from the plugin JAR. The
configuration class is under org.geoserver.cloud.restconfig, which is scanned
by the REST configuration application.

Build the runtime libraries after installing the matching
org.geoserver.extension:gs-sldservice artifact in the local Maven repository:

    ./veogeo/build-sldservice-libs.sh

The script writes generated JARs under the ignored `veogeo/target/` directory.
The GeoNode local stack can mount these libraries read-only into `restconfig`.

The `manual-cn-vg-ghcr` workflow runs `make` to install GeoServer's extension
artifacts from the pinned submodule, then calls `veogeo/build-overlays.sh`.
That script compiles the integration JAR, copies Maven's matching
`gs-sldservice` JAR, and applies
[`restconfig-sldservice.Dockerfile`](../../images/restconfig-sldservice.Dockerfile)
on top of the REST image with OIDC. The Dockerfile copies the JARs to
`/opt/additional_libs/`, which is already on the application's `LOADER_PATH`.
The workflow publishes the result as the normal `geoserver-cloud-rest` tag
for both architectures. That image contains the extension for Cloud Run and
does not require a runtime JAR mount.
