# VeoGeo build patches

These patches carry VeoGeo-specific integration without committing edits to
GeoServer Cloud or its GeoServer submodule. The GitHub Actions workflow applies
them only to its disposable checkout before building; the developer checkout
remains clean. Patch changes are validated with `git apply --check`, then the
workflow checks the resulting REST image contents.

## Application order

The order is defined in `.github/workflows/manual-cn-vg-ghcr.yml`. The workflow
first patches the GeoServer submodule where required, then applies root-repository
patches in this order:

1. `cog-config-encrypted-fields.patch` — preserves encrypted COG connection
   fields through GeoServer Cloud configuration transpilation.
2. `service-bearer-auth-apps.patch` — registers the VeoGeo Bearer validator in
   each service application.
3. `restconfig-sldservice-dependency.patch` — integrates GeoServer's existing
   SLDService and VeoGeo REST configuration module into the REST service image,
   including the runtime libraries `gs-sldservice`, the VeoGeo integration JAR,
   and XOM 1.3.9. XOM supplies `nu.xom.Node`, required when classification
   rules are generated.
4. `gateway-cors-preflight-cache.patch` — keeps gateway CORS preflight handling
   compatible with browser requests.
5. `base-image-apt-https-retries.patch` — uses HTTPS package sources and retries
   for reproducible base-image package installation.
6. `test-datadir-temp-cleanup.patch` — removes test data directories reliably
   after tests.

The GeoServer submodule patches and their ordering are also listed in the
workflow's “Apply build-only … patches” step. Do not apply these changes by
editing files under `src/` or `geoserver_submodule/geoserver/` and committing
them. To change behavior, edit the VeoGeo overlay or its narrowly scoped patch,
update this inventory and `CHANGELOG.md`, and run the existing Actions workflow.
