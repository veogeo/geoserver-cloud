## 2026-12-25 — Synchronize with upstream GeoServer Cloud

Merge upstream `main` into an isolated branch based on `cn-vg-dev`, retaining
the VeoGeo overlays and selecting GeoServer `320638af`. Upstream already
provides ACL 3.1.0, CSP-compatible ACL action buttons, and the GWC Hazelcast
memory cache. Remove the obsolete ACL patches and GWC backport from the
build and PR validation jobs. PRs targeting `cn-vg-dev` now run tests and
build local service and overlay images without publishing them. The build
checks ACL version alignment, theme classes, and the GWC module before
applying the remaining VeoGeo patches. The default printing layout still has
the expected SHA-256.

## 2026-12-19 — Correct MapFish paths and revalidate direct GWC tiles

- Serialize keystore initialization and key access during concurrent catalog reads. Add a deterministic concurrent-reader regression test. See #44.

The printing wrapper previously left any non-null servlet path info untouched,
including the empty or full application path supplied by Spring MVC. MapFish
uses that value for dispatch and to remove the endpoint from advertised URLs.
Derive the path after `/pdf` for each printing request, preserving already
correct values. Tests cover empty and incorrect path info and non-print routes.

The gateway cache adjustment cannot affect direct browser requests to GWC.
Register a response filter after JWT processing that hashes successful small
GWC GetMap images after the downstream authorization checks. It enables private
revalidation and returns 304 for an unchanged representation. Errors and
non-tile requests keep their original policy. Tests cover changed, unchanged
and denied responses. Verify the direct Cloud Run route after deployment.

## 2026-12-18 — Stabilize gateway timeout verification

The amd64 build failed in `GatewayHttpClientAutoConfigurationIT` while
arm64 passed. Apply `gateway-pool-timeout-test-stability.patch` after the
export patches to allow a 30-second observation window and avoid missing the
exact count of completed requests. The test still verifies 24 successful and
8 failed responses. Bound Maven test parallelism and forks in the existing
Actions workflow to reduce competition among Spring contexts. Target Cloud
6ca94ec2 and GeoServer 201f1f88. Verify both architectures and the published
manifests in Actions.

## 2026-12-15 — Preserve WPS URL mapping and configure Mockito agent

Actions 49642270441 failed the /wps capabilities smoke test. The download JAR
made the WPS XML wildcard ambiguous, so the URL and security mappings now
select the core JAR explicitly. Configure Mockito as a startup agent for
Surefire and Failsafe, preserving JVM and coverage arguments. The ordered
VeoGeo patch targets Cloud 57cf70e3 and requires the full Actions build.

## 2026-12-15 — Limit WPS download transpilation to supported beans

Actions 49630557523 failed on the protected GeoPackage PPIO constructor.
Import only the status, watcher, estimator and download process from the
extension XML, skipping component scanning and optional PPIO, map and
animation beans. The WPS startup test asserts both required process beans.

## 2026-12-15 — Register WPS download beans in Cloud Run

The deployed WPS catalog lacked Download processes although the extension JAR
was packaged. Add an ordered VeoGeo patch to transpile the download extension
context and import it for WPS. Add a Spring startup assertion for the
`downloadEstimatorProcess` bean. Target Cloud `3517e317` and GeoServer
`201f1f88`. Verify in the full Actions build and against the deployed WPS.

# VeoGeo changelog

## 2026-12-14 — Fix WPS image verification pipe

### Fixed

- Actions run [49390784788](https://github.com/veogeo/geoserver-cloud/actions/runs/49390784788) built and tested the updated image on amd64 and arm64, then failed at the WPS JAR assertion with `tar: stdout: write error`. The verifier piped `tar -tf` directly into `grep -q`; `grep -q` stops reading as soon as it finds the expected JAR, which closes the pipe while `tar` is still writing. With `pipefail`, that successful match was reported as a failed step. The error indicates the expected path was found; the image build itself was not the failing part.
- Changed the verifier to write the complete image file listing to `/tmp/wps-image-files.txt` first, then grep the saved listing. This preserves the strict JAR assertion while avoiding early pipe closure.
- Source commit: `4eca6ce5050a9e909c97495dd61c4e7fb6fd9d27`; no upstream source or GeoServer submodule files were modified. A new Actions run is required to confirm this verifier change and publish images.

## 2026-12-14 — Package DownloadEstimator in the shared runtime image

### Fixed

- Corrected `patches/wps-download-estimator.patch` after Actions run [49378918388](https://github.com/veogeo/geoserver-cloud/actions/runs/49378918388) passed Maven packaging and tests but failed its WPS image-content assertion. The first patch put `gs-wps-download` only in the WPS Maven app POM; the WPS Dockerfile inherits runtime libraries from the base `geoserver` image and copies only WPS classes, so that dependency never entered the image. The patch now adds `gs-wps-download` beside `gs-wps-core` in the shared `src/apps/geoserver/geoserver/pom.xml`, with `${gs.version}`.
- Added `veogeo/patches/**` and `veogeo/CHANGELOG.md` to the manual cn-vg workflow push paths so a merged patch correction starts a build. Existing verifier remains strict and checks the JAR in the finished WPS image.
- Source: `veogeo/geoserver-cloud`, `cn-vg` commit `0951985e267f68920db0d740a7937a9fce397690`; GeoServer submodule `201f1f88eba52a92a755c0a8db636ffe5bb1940c`. The source checkout and submodule remain unmodified; changes are confined to VeoGeo patch/docs/workflow. The failed run published no new images.

## 2026-12-14 — Restore WPS DownloadEstimator

### Fixed

- Added `patches/wps-download-estimator.patch` to include GeoServer's existing `gs-wps-download` extension in the WPS service. The initial Actions build exposed that the extension version is not managed by the Cloud dependency BOM; the patch now sets `${gs.version}`, matching the GeoServer module version. Target source: GeoServer Cloud `68e2506203f2ef7cea1dcb81b5b5b2502c3a9622` and GeoServer submodule `201f1f88eba52a92a755c0a8db636ffe5bb1940c`. No upstream source or submodule files are changed. The failed build `49371295504` did not publish images; rerun and runtime verification are pending.

## 2026-12-14 — Repair the Pub/Sub TTL patch and deploy the new image set

### Failure and correction

- GeoServer Cloud Actions run `49193468143` failed before build because `veogeo/patches/pubsub-anonymous-subscription-expiration.patch` had an invalid hunk count at line 15.
- Fixed the hunk header in the local `veogeo/geoserver-cloud` checkout. The patch now passes `git apply --check` and `git diff --check` against the pinned GeoServer Cloud source. No project change was applied to `src/` or `geoserver_submodule/geoserver`.
- Local VeoGeo commit: `33392dc695b9f812745dff756bbca36145723de7` (`fix(pubsub): correct subscription TTL patch hunk`).

### Actions build

- GeoServer Cloud source: `veogeo/geoserver-cloud`, branch `cn-vg`, source commit `1a5e1ee633bcd6f49d17b026d07f43df029dabfa`.
- VeoGeo build commit/tag: `33392dc695b9f812745dff756bbca36145723de7` / `cn-vg-33392dc695b9f812745dff756bbca36145723de7`.
- [Actions run 49209114015](https://github.com/veogeo/geoserver-cloud/actions/runs/49209114015) passed the amd64 and arm64 builds, full test suite, isolated patch application, packaged REST-profile assertion for `ttl: 8d`, image publication, and multiarchitecture manifests.
- The exact linux/amd64 Artifact Registry image digests are pinned in `deployments/cloud-run/overlays/geonode-cloud-runtime/environment.lock.json`; the ACL image remains the separately pinned `cloudrun-cn-vg-dcbef624f17b6e7d6c09864f698503dc4670475a` image.

### GeoNoXT image and Cloud Run activation

- Rebuilt the active GeoNoXT checkout locally at `e78e8e5c16d439194415bc30dfc1463e7d350fee`, using the lock-pinned GeoNode base and MapStore wheel. The MapStore client source remains `4410f320c22a615b88938c97f34656e0c1bf965b`; its MapStore2 submodule remains `de200ae0bce68bd24e146e84acd981d48115e5ea`.
- GeoNoXT image tag: `thumbnail-persist-from-location-e78e8e5c-20261214`. Artifact Registry OCI index digest: `sha256:121e97f7f288c40a8f705fae789c3bd19b919a163ec2c43439760f9989e46a59`; Cloud Run linux/amd64 manifest: `sha256:4bcb93329ac2df309a69178088e50d3aefac3208d45d59cf2dbaea30e6cc2348`.
- Updated the GeoNoXT environment lock, Terraform image tags, and local-storage image references to the exact Actions image set. Added `SPRING_CLOUD_STREAM_GCP_PUBSUB_DEFAULT_CONSUMER_EXPIRATION_POLICY_TTL=8d` to the Cloud Run ACL container.
- OpenTofu plan/application changed the GeoNoXT and GeoServer Cloud services in place: 0 resources added, 2 changed, 0 destroyed. No Pub/Sub subscription or message was deleted or drained. GeoServer Cloud stays at minimum 1 / maximum 2 instances.
- GeoNoXT revision `geonoxt-dev-geonode-1a7cdd94-f0f3ab` and GeoServer revision `geonoxt-dev-geoserver-00042-ngl` reached Ready and receive 100% of traffic.

### Verification and remaining issue

- Read-only GCP GETs returned HTTP 200 for GeoNoXT `/`, `/catalogue/`, `/api/v2/reqrules`, resource 7 thumbnail (58,465-byte JPEG with `private, no-store`), `/gsxt/pdf/info.json`, GeoServer WMS/WFS/WCS GetCapabilities, and the GeoServer WebUI.
- Firefox opened the catalogue dataset and rendered its map with direct browser requests to the deployed GeoServer `/ows`; observed WMS requests returned HTTP 200. Cold-start tiles took about 6–8 seconds; subsequent requests were under one second.
- During GeoServer scale-out, logs recorded `CannotGetJdbcConnectionException`, `CannotAcquireLockException` for `global_datadir_lock`, a WMS container exit code 255, and a single Cloud Run 503 after 187 seconds. Cloud SQL reported `RUNNABLE`; the temporary pgconfig connection failure's root cause is not established. The last observed pgconfig error was at 2026-12-14 07:08 UTC; afterward the revision remained Ready and the direct GET checks passed.
- Pub/Sub currently has 157 anonymous GeoServer subscriptions: 136 still have the pre-existing 31-day TTL and 21 have the new 8-day TTL. The new policy does not retroactively change old subscriptions. They and their queued messages were preserved; do not delete or drain them as part of this fix.
- Authenticated style classification and a thumbnail write were not repeated in this deployment verification. Treat those write paths and continued GeoServer connection stability as follow-up checks, not verified outcomes.

## 2026-12-13 — Bound anonymous Pub/Sub subscription lifetime

### Why

GeoServer Cloud logs showed repeated Pub/Sub deadline failures and JDBC connection errors while anonymous event-bus subscriptions accumulated. The evidence links the subscription buildup with reset/reload pressure, but it does not by itself prove a single root cause. The outage requires runtime verification after this change.

### Changes

- Added pubsub-anonymous-subscription-expiration.patch for the pinned GeoServer Cloud source commit 1a5e1ee633bcd6f49d17b026d07f43df029dabfa. It sets an eight-day TTL for newly created default consumer subscriptions, longer than the configured seven-day message retention.
- Updated manual-cn-vg-ghcr.yml to check and apply the patch only in the disposable Actions checkout, then inspect the REST image's gs-cloud-spring-boot-starter resource for ttl: 8d.
- Added the matching expiration-policy environment setting to the GeoNoXT Cloud Run ACL configuration. Existing subscriptions and queued messages are not deleted or drained. The setting applies to subscriptions provisioned with it; it does not retroactively update existing subscriptions.
- Documented patch purpose, source commit, order, rationale, and verification in patches/README.md.

### Verification and activation

- VeoGeo documentation commit: e025e0a4a729549e8e4065937e4d7942c17418d6.
- VeoGeo Actions workflow commit: af0aa1357c3222572a7f73fe596b25b319c8e333.
- At the end of 2026-12-13, the GitHub Actions build, immutable image provenance update, local GeoNoXT image build, environment-lock verification, Cloud Run deployment, and live runtime checks were pending. They completed on 2026-12-14; see the entry above for exact provenance and results. Do not treat source review as runtime verification.


## 2026-12-12 — Keep SLDService integration in VeoGeo build patches

### Why

Classification requests reached GeoServer's SLDService but failed with
`NoClassDefFoundError: nu/xom/Node`. The REST image did not contain XOM, and the
previous fix had put project-specific SLDService wiring directly into GeoServer
Cloud source files. This change moves that wiring back into VeoGeo's build-only
patch so the upstream checkout stays clean.

### Changes

- Restored `src/apps/geoserver/restconfig/.dockerignore`, `Dockerfile`, and
  `pom.xml`, plus the root `src/pom.xml`, to their pre-integration upstream
  state. Removed the directly added SLDService configuration class and XML
  resource from `src/`.
- Restored the VeoGeo-owned `restconfig/sldservice` Maven module, its Java/XML
  configuration, build helper, documentation, and parent POM registration.
- Updated `patches/restconfig-sldservice-dependency.patch` to add the VeoGeo
  SLDService module and stage `gs-sldservice`, the VeoGeo integration JAR, and
  XOM 1.3.9 into the REST application image.
- Updated `manual-cn-vg-ghcr.yml` to apply that patch in the disposable Actions
  checkout and verify the packaged integration JAR and `nu/xom/Node.class`.
- Added `patches/README.md` with patch ordering, purpose, rationale, and
  instructions; updated this overlay guide.

### Verification and activation

- `git apply --check` must pass for the SLDService patch against the pinned
  GeoServer Cloud source before the build.
- The multi-architecture Actions build must verify the SLDService JAR and
  `xom-1.3.9.jar` in the REST image.
- Deploy only the resulting immutable image set through the existing GeoNoXT
  Cloud Run process; confirm authenticated dataset classification through
  `/gsxt` and direct GeoServer WMS capabilities.

### Completed build and deployment

- GeoServer Cloud source repository: `veogeo/geoserver-cloud`, branch `cn-vg`,
  commit `1a5e1ee633bcd6f49d17b026d07f43df029dabfa`.
- GitHub Actions run
  [49038604621](https://github.com/veogeo/geoserver-cloud/actions/runs/49038604621)
  passed amd64, arm64, SLDService/XOM image assertions, and multi-architecture
  manifest publication.
- The eight linux/amd64 image digests are recorded in GeoNoXT's
  `deployments/cloud-run/overlays/geonode-cloud-runtime/environment.lock.json`.
  They were mirrored from the same GHCR tag by
  `deployments/cloud-run/mirror-geoserver-cloud-images.sh` and verified at
  Artifact Registry.
- The GeoNoXT environment-lock verifier passed before deployment. OpenTofu
  planned and applied one in-place Cloud Run service update: zero resources
  added, one changed, zero destroyed.
- Cloud Run revision `geonoxt-dev-geoserver-00041-pzr` became Ready and receives
  100% of traffic. REST configuration, WFS, WMS, WCS, WPS, WebUI, GWC, and the
  gateway logged successful startup. No `NoClassDefFoundError` or
  `nu/xom/Node` error was found in the revision logs.
- Direct WMS, WFS, and WCS GetCapabilities returned HTTP 200. The dataset 7
  GSXT classification endpoint returned HTTP 401 without authentication, as
  expected. The authenticated classify operation was previously confirmed in
  the user's browser; no browser JWT was available to replay it in this run.
- GeoServer Cloud upstream source files are restored; `git diff HEAD -- src` is
  empty. GeoServer submodule `201f1f88eba52a92a755c0a8db636ffe5bb1940c` is
  clean. The pre-existing untracked local `config/` directory was preserved.

## 2026-11-30 — Register GeoServer Printing in the Cloud WebUI

### Problem

GeoNoXT's MapStore requests the standard GeoServer Printing capabilities at
`/pdf/info.json` (through its `/gsxt/pdf/` integration route). GeoServer Cloud's
gateway already forwards that path to WebUI, but the Cloud WebUI application did
not load the upstream `gs-printing` extension. It therefore returned 404 even
though GeoServer's Printing module and its Spring XML configuration exist in
the pinned GeoServer submodule.

### Change

- Added the standalone `webui/printing` overlay. It uses GeoServer Cloud's XML
  configuration transpiler to register the upstream `gs-printing` beans in the
  WebUI application.
- Added a WebUI image layer containing the upstream extension and its runtime
  libraries. The layer is built on top of the existing OIDC WebUI overlay, so
  browser login and printing ship in the same final WebUI image.
- Updated the existing overlay build workflow and documentation. No GeoServer
  Cloud, GeoServer, MapStore, or GeoNode upstream source was modified.
- No extra gateway route is required: the existing WebUI catch-all already
  forwards `/pdf/**`.

### Verification and activation

- `mvn -DskipTests clean package` compiled the overlay and generated the
  Spring configuration from `gs-printing`'s upstream `applicationContext.xml`.
- Maven copied the selected runtime libraries, and a local Docker image build
  confirmed that the overlay JAR and `gs-printing`/MapFish libraries are present
  under `/opt/additional_libs`.
- Workflow run `46372987516` built and published the overlay image, but its
  Cloud Run candidate did not pass the WebUI startup check. Production traffic
  remained on the previous revision; see the follow-up below.
- MapStore needs no code change for this error. After activation, verify
  `/geoserver/pdf/info.json` returns JSON and then retry printing from MapStore.

## 2026-11-30 — Keep the Printing WebUI logging bridge compatible

### Failure observed

The WebUI candidate from build `74349a9b1f46946f477d3717f0318adef043e39c`
failed during startup in `loggingMetricsConfigurator`. Its root cause was a
`ClassCastException`: the optional Dropwizard `metrics-log4j2` reporter caused
GeoServer Cloud to receive an SLF4J-backed Log4j context where it expects its
own Log4j Core context. The candidate was never promoted; revision
`geonoxt-dev-geoserver-00012-vlx` continued serving 100% of traffic.

### Correction

- Excluded only the optional `metrics-log4j2` reporter from `gs-printing`'s
  transitive runtime dependencies and from the WebUI image's additional JARs.
- Retained the Printing extension, MapFish runtime and the remaining Metrics
  libraries used by Print.
- This change stays in the GeoServer Cloud overlay. Neither GeoServer Cloud nor
  GeoServer upstream source is modified.

### Verification and activation

- Maven's dependency tree confirmed `metrics-log4j2` comes from
  `gs-printing` → `print-lib`; the Cloud Run logs confirmed the corresponding
  WebUI startup exception.
- A new `cn-vg` build is required before deploying and checking
  `/pdf/info.json` and an actual MapStore print request. The failed candidate
  remains at 0% traffic, and the previous production revision remains active.

## 2026-11-30 — Remove the eager Printing logging reporter bean

### Follow-up failure

Build `f568b285ab79574d78c1e3f6c39aa4360b9a6bcd` excluded the incompatible
`metrics-log4j2` jar, but WebUI still failed during startup: the upstream
`gs-printing` Spring context eagerly created `LoggingMetricsConfigurator`, which
then failed to load `InstrumentedAppender` from the excluded jar. Keeping that
jar had caused the earlier Log4j context cast failure.

### Correction

- The printing overlay now patches only the copied `gs-printing` runtime jar to
  remove its eager `loggingMetricsConfigurator` bean. The printing servlet,
  PDF endpoint and other metrics beans remain available.
- A build-time guard requires exactly one matching bean, validates the edited
  XML and confirms that `metrics-log4j2` is absent from the runtime libraries.
- No upstream GeoServer Cloud or GeoServer files are modified.

### Verification and activation

- The next manual `cn-vg` build must complete its full build and test steps.
- Cloud Run traffic remains on revision `geonoxt-dev-geoserver-00012-vlx`; the
  failed candidate received no production traffic.

## 2026-11-30 — Use HTTPS mirrors and retries for Ubuntu image builds

### Failure

Build #38 failed on both architecture runners before the test suite ran. The
Spring Boot base-image build could not reach Ubuntu package mirrors over HTTP;
apt then continued with stale indexes and could not locate curl. The GeoServer
base-image Dockerfile uses the same package-install pattern and could have
failed at the next stage for the same reason.

### Correction

- Added a build-only overlay patch for the Spring Boot and GeoServer base-image
  Dockerfiles. It switches HTTP apt source URLs to HTTPS and enables apt retries
  for index refresh, upgrade, and package installation.
- The manual cn-vg workflow applies the patch to its temporary checkout before
  make. No Dockerfile change is committed to upstream GeoServer Cloud sources.
- The manual build workflow remains in place; its ACL/CSP/Bearer and image
  overlay steps remain intact.

### Verification

- git apply --check passes against the pinned GeoServer Cloud source tree.
- Full two-architecture build is pending; no images from failed build #38 were
  published or deployed.

## 2026-11-30 — Patch the Printing bean in its actual runtime JAR

The candidate revision geonoxt-dev-geoserver-cnvg206e494 imported the new
WebUI image but still failed its startup probe on
loggingMetricsConfigurator / InstrumentedAppender. It received no production
traffic; geonoxt-dev-geoserver-00012-vlx remains at 100%.

Inspection of the exact built image found the bean in
print-lib-2.5.2.jar!/mapfish-spring-application-context.xml, not in
gs-printing. The previous build guard successfully edited the wrong JAR,
which explains why the build passed while the runtime failure remained.
patch-printing-metrics.py now edits and validates the print-lib JAR that
contains the loaded bean. It still excludes only the incompatible
metrics-log4j2 runtime dependency from the WebUI overlay and retains the
Printing servlet and remaining metrics libraries. A new full build is required
before repeating the no-traffic Cloud Run check and the Compose check.


## 2026-11-30 — Patch the Printing beans before Spring transpilation

The `verify-print-dcbef` Cloud Run canary still failed in WebUI, although the
`print-lib` JAR in the image had the bean removed. Inspection of the exact
image showed that `gs-printing-*/applicationContext.xml` also defines the same
eager `loggingMetricsConfigurator` bean. GeoServer Cloud's XML transpiler had
already compiled that definition into
`GeoServerPrintingAutoConfiguration_Generated` before the previous post-build
JAR patch ran.

The overlay now temporarily patches both resolved `gs-printing` and `print-lib`
JARs in Maven's local cache before compiling the WebUI Printing integration,
then restores the cache on success or failure. The patched runtime copies are
included in the image. A build guard checks both XML files and the generated
configuration class, and verifies that `metrics-log4j2` stays excluded. This
keeps the Print extension and servlet while removing only the incompatible
logging reporter beans. The failed canary remained at zero production traffic;
a new image build and canary are required.


## 2026-11-30 — Adapt MapFish path info in the WebUI overlay

The first corrected canary now starts WebUI and serves `/web/` with HTTP 200,
but `/pdf/info.json` returned HTTP 500. The Cloud Run log identified a
`NullPointerException` in `MapPrinterServlet`: Spring MVC had passed a wrapped
servlet request with a null `getPathInfo()`, which MapFish assumes is non-null.

A first implementation replaced GeoServer's controller with an overlay
subclass, but Maven's XML transpiler loads bean classes before compiling this
module, so that implementation failed compilation and was discarded. The
revised overlay leaves GeoServer's bean intact and registers a servlet filter
from the WebUI auto-configuration. The filter supplies path info only for
/pdf requests where it is missing, after removing the servlet context prefix.
Focused tests cover /pdf/info.json, the /geoserver prefix, the PDF root,
existing path info, and unrelated requests. Build-time checks verify the filter
is packaged and both patched XML files have no incompatible metrics bean.

The revised implementation compiled and passed all five focused tests. The
build verifier checks that the filter is packaged and the transpiled upstream
controller remains in place. The canary check below records the runtime result;
a real MapStore print request remains unverified.

### Runtime check of the path-info fix — 2026-11-30

Built and pushed image
geoserver-cloud-webui:cloudrun-printing-pathinfo-8249c6f56
(sha256:42e27de6e31b27320eab09c23e6fc3964ea13191e65a1195e199a61648638157),
then created canary revision geonoxt-dev-geoserver-00025-qud. The canary served
/web/ with HTTP 200. GET /pdf/info.json also returned HTTP 200, confirming that
MapFish no longer fails on its missing path info, but took 131.8 seconds. At the
same timestamp Cloud Run reported 8,217 MiB used against the service's 8,192 MiB
aggregate limit. The system event has no container label, so this does not prove
that Printing alone caused the memory spike. Production stayed at 100% on
revision geonoxt-dev-geoserver-00012-vlx; the canary remains at 0%. A real
/pdf/create.json MapStore print request and the memory source still need
verification before promotion.
