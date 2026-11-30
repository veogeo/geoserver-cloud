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
