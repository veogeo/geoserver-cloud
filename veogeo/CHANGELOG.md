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
- The deployed GeoServer Cloud image has not yet been rebuilt with this overlay;
  `/pdf/info.json` will remain 404 in that running image until the updated
  `cn-vg` build is published and deployed.
- MapStore needs no code change for this error. After activation, verify
  `/geoserver/pdf/info.json` returns JSON and then retry printing from MapStore.
