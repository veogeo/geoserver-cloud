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

The `veogeo/pom.xml` overlay lists this module. Before Maven runs, the
`manual-cn-vg-ghcr` workflow applies
`veogeo/patches/restconfig-sldservice-dependency.patch` to its build checkout.
That patch declares this module as a runtime dependency in the `restconfig` POM;
this module declares `gs-sldservice` as its own runtime dependency. Spring Boot
packages the two JARs and the extension's runtime dependencies inside
the normal `restconfig` application archive. The standard REST Dockerfile
builds the published image from that archive.
