# VeoGeo build patches

These patches carry VeoGeo-specific integration without committing project-specific changes to GeoServer Cloud or its GeoServer submodule. GitHub Actions applies them to a disposable checkout. It checks each patch before applying it and inspects the resulting image for required artifacts.

## Root repository patch order

The order is defined by .github/workflows/manual-cn-vg-ghcr.yml:

1. cog-config-encrypted-fields.patch preserves encrypted COG connection fields through configuration transpilation.
2. service-bearer-auth-apps.patch registers the VeoGeo Bearer validator in service applications.
3. restconfig-sldservice-dependency.patch packages GeoServer SLDService, the VeoGeo REST configuration integration, and XOM 1.3.9. XOM supplies nu.xom.Node, required by classification generation.
4. wps-download-estimator.patch adds GeoServer's existing gs-wps-download extension to the shared GeoServer application dependency set, so it is present in the base image inherited by the WPS service. It declares `${gs.version}` explicitly because the extension is not managed in the Cloud dependency BOM. The workflow verifies the JAR in the WPS image after make.
5. pubsub-anonymous-subscription-expiration.patch sets an eight-day TTL for newly provisioned default Pub/Sub consumer subscriptions. The configured message retention is seven days, so the TTL exceeds retention. Pub/Sub applies this policy to subscriptions created with the setting; it does not rewrite existing subscriptions. This change does not delete existing subscriptions or queued messages.
6. gateway-cors-preflight-cache.patch keeps gateway CORS preflight handling compatible with browser requests.
7. base-image-apt-https-retries.patch uses HTTPS package sources and retries during base-image package installation.
8. test-datadir-temp-cleanup.patch removes test data directories reliably after tests.

## Pub/Sub patch provenance and verification

Target source: GeoServer Cloud commit 1a5e1ee633bcd6f49d17b026d07f43df029dabfa, pinned in deployments/cloud-run/overlays/geonode-cloud-runtime/environment.lock.json. Actions must run git apply --check, apply the patch only in its isolated build checkout, and verify the packaged Spring profile contains ttl: 8d. The ACL Cloud Run container receives the same TTL through the GeoNoXT Terraform overlay. Existing subscriptions and their messages are preserved; this setting governs newly provisioned subscriptions.

GeoServer submodule patches are listed and applied separately by the same workflow. Keep upstream source checkouts clean: make product changes in VeoGeo patches or overlays, and document purpose, source version, application order, and verification here and in CHANGELOG.md.

## DownloadEstimator patch provenance and verification

Target source: GeoServer Cloud commit `0951985e267f68920db0d740a7937a9fce397690` and GeoServer submodule commit `201f1f88eba52a92a755c0a8db636ffe5bb1940c`. Purpose: put the existing `gs-wps-download` extension in the shared GeoServer application classpath used by service images, including WPS. Rationale: the WPS Dockerfile inherits the packaged libraries from the base `geoserver` image and only copies WPS `target/classes`; adding the dependency only to `src/apps/geoserver/wps/pom.xml` resolves it for Maven but does not place it in the inherited image. The patch therefore adds the dependency beside `gs-wps-core` in `src/apps/geoserver/geoserver/pom.xml`, which builds the base image. The extension is not version-managed by the Cloud dependency BOM, so the patch explicitly uses `${gs.version}`. Application order: after `restconfig-sldservice-dependency.patch` and before `pubsub-anonymous-subscription-expiration.patch`. Verification: Actions checks patch applicability, runs the full `make` build/test job, and inspects the built WPS image for `BOOT-INF/lib/gs-wps-download-*.jar`. Runtime verification of `gs:DownloadEstimator` requires deployment.

## WPS download bean registration

Apply `wps-download-bean-registration.patch` immediately after
`wps-download-estimator.patch`. Target GeoServer Cloud
`3517e31737c098424f89d87224c99ba2039d93ef` and GeoServer submodule
`201f1f88eba52a92a755c0a8db636ffe5bb1940c`. The WPS JAR was present in
the deployed image, but the Cloud XML transpiler had not registered the
download extension's beans. The patch adds the extension to the compiler
processor path, transpiles its context separately from WPS core, imports it
for the WPS service, and adds a Spring startup test for
`downloadEstimatorProcess`. The full Actions build must pass before
deployment. Verify WPS capabilities and the download process in runtime.

The transpiler cannot invoke protected GeoPackage and metadata PPIO
constructors. Limit this import to the download extension status, configuration
watcher, estimator and download process. Component scanning and the optional
map, animation and PPIO beans are excluded. The startup test checks both
download beans. The initial Actions run 49630557523 failed on the protected
GeopkgRasterPPIO constructor.

## WPS URL mapping and Mockito agent

Apply `wps-url-mapping-mockito-agent.patch` after the download bean registration
patch. The added download JAR made the WPS core wildcard ambiguous during XML
transpilation. Pin URL and security mapping imports to the core JAR. The patch
also resolves the managed Mockito core JAR with Maven Dependency Plugin 3.8.1
and starts Surefire and Failsafe forks with it as a Java agent. Existing JVM
and JaCoCo arguments remain in place. Target Cloud
`57cf70e331f1749e611a6d36f7a85fca95811477`. Verify with the full Actions
build, WPS capabilities tests and Mockito agent startup logs.

### Gateway browser tile cache

Apply gateway-browser-tile-cache.patch after the CORS patch in the isolated build of the pinned GeoServer Cloud source. Setting NOXT_BROWSER_TILE_CACHE_SECONDS enables handling for successful GWC tile images and their 304 responses. The gateway preserves the service Cache-Control policy and falls back to private revalidation when it is absent. Authorization and cookie vary the cache. Other responses retain their headers. Verify fresh anonymous reuse, credentialed revalidation and conditional GET after deployment. Target the current GeoServer Cloud source 66e56f383c6f16ae6f256e61d0edc268282a02b4. This patch follows gateway-cors-preflight-cache.patch.

## WPS download registration and GeoPackage

After `wps-download-bean-registration.patch`, apply
`wps-download-registration-order-and-geopackage.patch`. Target Cloud
`44ef1697e3d98348f76ee6a9a759658e83ac408d` and GeoServer
`201f1f88eba52a92a755c0a8db636ffe5bb1940c` (3.1.0-CLOUD-SNAPSHOT).

The process factory snapshots Spring marker beans at initialization. The patch
initializes Download before that factory and registers the upstream GeoPackage
encoders using public subclasses of their protected constructors. Startup tests
check both process names and encoder beans. The existing full Actions build
runs these tests. After deployment verify WPS DescribeProcess for both names
and execute a permitted vector GeoPackage download.

## Excel WFS and NetCDF WCS

Apply `excel-wfs-netcdf-wcs.patch` in the existing Cloud Actions build after
the WPS download patches. Target Cloud `f276ea3782b0e7f422f1a58f8fab3c0fd4064520`,
GeoServer `201f1f88eba52a92a755c0a8db636ffe5bb1940c` (3.1.0-CLOUD-SNAPSHOT).
The patch registers upstream Excel encoders and the NetCDF WCS delegate and
configuration initializers. KML/KMZ map output is already provided by KML
configuration. NetCDF requires compatible multidimensional coverage data.
NetCDF-4 additionally requires native NetCDF support in the runtime.
Verify WFS and WCS capabilities and open actual output files after deployment.
The patch does not provide COG encoding.

Apply `kmz-wfs-output.patch` after the Excel and NetCDF patch. It wraps the
upstream WFS KML encoder in a ZIP containing doc.kml. Verify the archive and
its KML in an independent reader, including filtered and restricted layers.

### WPS download parameter I/O

Apply `wps-download-parameter-io.patch` after the download registration and
GeoPackage patches. Target GeoServer Cloud `bf6b7db3badfe5744ff90d4e5e42db16d3c1846d`
and GeoServer `201f1f88eba52a92a755c0a8db636ffe5bb1940c`. The download extension's
JAXB parameter encoders are registered explicitly because its XML transpilation
only includes the process beans. WPS filters processes with unsupported input
types, which can hide Download even when its Spring bean exists. The startup
test requests DescribeProcess over HTTP. Verify the deployed endpoint too.

## ACL Data Rules stylesheet

Target GeoServer submodule `201f1f88eba52a92a755c0a8db636ffe5bb1940c`.
Apply `acl-data-rules-csp.patch` first in the isolated GeoServer checkout.
The panel previously requested `UpDownButtonsPanel.css` through
`getSimpleName()`, while Wicket packages `RulesTablePanel$UpDownButtonsPanel.css`.
The browser therefore received no visibility rule. The patch now resolves
the resource with the same `WebUtils.toResourceName` method used to detect it.
The build checks the materialized Java, HTML and CSS with
`verify-acl-webui-overlay.py`. The authenticated browser test checks computed
visibility, wrapping, pagination, search and editing under the strict CSP.


## Concurrent keystore initialization

Target Cloud 13f224b525d7d0e99ccf4a17959c3009c0207355 and
GeoServer submodule 201f1f88eba52a92a755c0a8db636ffe5bb1940c.
Apply geoserver-keystore-initialization.patch to the isolated submodule after
acl-version-3.0.5.patch, then apply keystore-concurrency-test.patch to the
isolated Cloud checkout. The provider previously exposed its KeyStore before
load completed. Synchronization protects initialization, key access and
reload, and a failed load clears the incomplete instance. The Cloud test
blocks the resource read while another thread requests a key, then verifies
both readers receive the loaded key. The full Maven test suite runs in Actions.
Issue https://github.com/veogeo/geoserver-cloud/issues/44 records the observed
WFS failures and deployment verification.
