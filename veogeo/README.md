# GeoServer Cloud Veogeo overlays

This directory contains Veogeo-owned extensions for GeoServer Cloud. Java sources and tests stay under each module's own `src/main` and `src/test` directories. The service Bearer module stays in this overlay. A build-only patch adds that module to the GeoServer Maven reactor and each GeoServer application during image builds.

## Included overlays

- `security/oidc-login`: generic OpenID Connect browser login for the GeoServer WebUI. It reads the provider's discovery document and allows discovery endpoints, endpoint overrides, claims, scopes, filter name, redirect URL, and administrator mapping to be configured through `geoserver.extension.security.oidc-login.*` properties.
- `security/service-bearer-auth`: optional Bearer JWT validation executed inside each GeoServer application. It has no provider-specific default role-claim path; `groups` is the default and claim mappings are configurable.
- `gwc/multidimensional`: registers the WMTS multidimensional operations when GWC is enabled.
- `restconfig/sldservice`: registers GeoServer's existing SLDService plugin in the REST configuration service. It contains only GeoServer Cloud integration.
- `webui/printing`: registers GeoServer's existing Printing extension in the WebUI service and packages its runtime libraries as a second WebUI image layer after OIDC.

The authentication overlays declare Spring Boot `AutoConfiguration.imports` resources. The SLDService configuration is component-scanned by the REST configuration application. The Bearer validator is a normal Maven dependency of WFS, WMS, WCS, WPS, GWC, REST and WebUI; it is packaged inside each executable service JAR. It does not rely on a gateway, proxy, or runtime-added JAR.

## Build and deploy

For a VM deployment using Docker Compose, see [`deploy/vm/README.md`](deploy/vm/README.md). That stack supports published GHCR images or local source builds, optional OIDC WebUI login, local or external PostgreSQL, and an included or externally managed Nginx.

The VeoGeo modules inherit dependency versions from `../src/pom.xml`. The `manual-cn-vg-ghcr` workflow applies the ordered build-only patches documented in [`patches/README.md`](patches/README.md) to its isolated checkout before `make`; Maven then builds the validator and SLDService overlay in the service reactor and packages them into their respective apps. All project-specific integration stays under `veogeo/`; the tracked upstream source and GeoServer submodule remain unchanged. The corresponding GeoServer Cloud and GeoServer artifacts for the selected revision must already be available in the local Maven repository. Build the upstream base once, then run:

```sh
./veogeo/build-overlays.sh
```

The script adds Printing to the final WebUI image and builds the GWC multidimensional and service OIDC overlays. SLDService is a Maven dependency of `restconfig` and ships inside its application archive. The gateway routes the Printing endpoint to WebUI and `/rest/**` to `restconfig`.

The scripts stage dependency JARs and Docker build contexts under `veogeo/target/`. To edit an overlay, change its files under `veogeo/<area>/<name>/src/`. The [SLDService build notes](restconfig/sldservice/README.md) describe the published image and the local runtime mount. The service Bearer code is included whenever service applications are built.

For a different identity provider, configure the generic OIDC properties. At minimum set `GEOSERVER_EXTENSION_SECURITY_OIDC_LOGIN_ENABLED=true`, `..._CLIENT_ID`, `..._CLIENT_SECRET`, and `..._ISSUER_URI`; set `..._DISCOVERY_URI` only when the provider does not use the standard discovery path derived from its issuer. Configure endpoint overrides only when provider metadata advertises URLs that are unreachable from the service network.

## Upstream maintenance boundary

All product-specific Java, XML, Maven, image, and test files in this directory can be reviewed and released independently. Changes to upstream GeoServer Cloud versions are consumed through the inherited parent and dependency versions; no upstream source files need project-specific edits. The pinned GeoServer submodule `320638af` and GeoServer Cloud both use ACL 3.1.0. Upstream now supplies the ACL action-button visibility classes and the GWC Hazelcast memory cache, so the build verifies those features instead of applying the former ACL and GWC backports.

### Synchronizing upstream

Keep `main` as the upstream source, `cn-vg-dev` as the integration branch, and
`cn-vg` as the release branch. For each upstream update, create a branch from
`cn-vg-dev`, merge `main` into it, and resolve the GeoServer submodule pointer
against its integration branch. Check whether each build-only patch still
applies or has become part of upstream. Open a PR into `cn-vg-dev`; its CI runs
the Cloud tests and builds local VeoGeo overlay images without publishing
them. Promote a validated `cn-vg-dev` to `cn-vg` through a separate PR. The
`cn-vg` push workflow publishes images only after that merge. Keep VeoGeo
overlay and patch commits out of `main`.

### Browser sessions and tile caching

The optional [JDBC session overlay](security/session-jdbc/README.md) persists
gateway and WebUI sessions in PostgreSQL. The gateway browser-cache patch also
covers tiled GetMap requests to /ows and /wms. Responses remain private and
vary by Authorization and Cookie. CORS preflight permissions are cached by
the browser per URL, so distinct tile URLs can still produce OPTIONS requests.

### Bearer forwarding regression

The build-only `gateway-bearer-forwarding-test.patch` adds a WireMock test to
the gateway's shared-auth suite. It sends valid-shaped and opaque Bearer
strings, checks that the upstream receives the exact value, verifies that
identity headers are absent, and checks that no gateway session is created.
Service-side validation is covered separately. The patch is applied after
the existing gateway test stability patch and verified by the full Maven
build. See issue #28.

### Printing request paths and PDF generation

The WebUI servlet expects `/print.pdf` or `/create.json` as path info. The
printing filter now corrects empty or inconsistent path info for the exact
`/pdf` route while leaving unrelated routes unchanged. Unit tests cover POST,
existing path info, and unrelated paths.

MapFish print-lib 2.5.2 changes the Log4j Core logger level when creating its
HTTP client. Under the WebUI SLF4J bridge this casts the logger context to an
incompatible type and PDF generation fails. After the metrics patch and before
packaging, `patch-printing-log-level.py` replaces only the matching static call
inside `Config.getHttpClient` with an equivalent stack result. The returned
logger is discarded by the upstream code. It rejects unexpected versions,
signed JARs, and changes to the expected instruction. The build restores the
original Maven JARs on exit. Runtime acceptance requires a successful PDF
response from the canonical endpoint.

The build also replaces the `printingWrapper` bean class in the isolated
gs-printing XML with `GeoServerCloudPrintingController`. It normalizes path
info immediately before invoking MapFish, after Spring has routed the request.
This covers POST requests whose path info is reset downstream of the filter.
The packaging check verifies the generated bean and controller are included.

The printing controller and path filter are packaged in the printing-support
module. Spring's XML transpiler loads the controller while compiling the
printing auto-configuration, so the build installs the support JAR first and
adds it to the annotation processor classpath and WebUI image. The packaging
check verifies the generated reference and both support classes.

### Offline stock print layout

The pinned GeoServer 320638af default layout refers to remote MapFish and
GeoServer images. The MapFish logo endpoint can stall PDF rendering during
DNS lookup. The isolated build runs patch-print-default.py after the metrics
patch and before packaging. It checks the exact SHA-256 of the upstream
configuration and replaces the three image references with text. The image
verification rejects remaining remote references.

GeoServerCloudPrintingController initializes a missing default configuration
from the packaged resource. It replaces an existing configuration only when
its bytes match the exact upstream default, the default directory is in use,
and the requested filename is config.yaml. Customized files and explicitly
configured directories are preserved. Verify both A4 portrait and landscape
PDF responses on Cloud Run after deployment. The stock layout uses text in
place of remote logos and symbols. Custom layouts retain their own URLs.

### Revalidation for the served WMS and WMTS tiles

BrowserTileCacheFilter covers authorized tiled WMS GetMap requests and WMTS
GetTile requests as well as GWC WMS where available. The gateway preserves
revalidation for responses carrying an ETag. Other requests and denials retain
their existing cache policy. Tests cover route selection, unchanged and
changed bytes, and denied requests. Verify a real GetTile and tiled GetMap
through the gateway after deployment.


### Browser freshness for WMS and WMTS tiles

The service filter assigns anonymous successful tile images
`private, max-age=300, must-revalidate`. Within five minutes the browser may
reuse the image without a network request. After expiry, the content ETag
allows revalidation. Requests with credentials, cookies, identity headers or
known credential query parameters retain `private, no-cache, must-revalidate`
so authorization is checked on each request. Vary separates identities.
The gateway preserves the upstream cache policy and uses revalidation when
it is missing. A public permission or data change can take up to five minutes
to reach a browser holding a fresh tile. Browsers may evict tiles earlier.
