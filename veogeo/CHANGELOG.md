# VeoGeo overlay changelog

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
