# VeoGeo build patches

These patches carry VeoGeo-specific integration without committing edits to GeoServer Cloud or its GeoServer submodule. The GitHub Actions workflow applies them only to its disposable checkout before building; the developer checkout remains clean. Every patch is checked with git apply --check and the built REST image is inspected for the expected artifact.

## Application order

The order is defined in .github/workflows/manual-cn-vg-ghcr.yml. The workflow first patches the GeoServer submodule where required, then applies root-repository patches in this order:

1. cog-config-encrypted-fields.patch — preserves encrypted COG connection fields through GeoServer Cloud configuration transpilation.
2. 2. service-bearer-auth-apps.patch — registers the VeoGeo Bearer validator in each service application.
   3. 3. restconfig-sldservice-dependency.patch — integrates GeoServer's existing SLDService and VeoGeo REST configuration module into the REST service image, including the runtime libraries gs-sldservice, the VeoGeo integration JAR, and XOM 1.3.9. XOM supplies nu.xom.Node, required when classification rules are generated.
      4. 4. pubsub-anonymous-subscription-expiration.patch — sets an eight-day expiration policy for newly provisioned default Pub/Sub consumer subscriptions. Live subscription retention is seven days, so eight days is longer than retention. Pub/Sub applies this policy when a subscription is created; it does not rewrite existing subscriptions. No existing subscription or queued message is deleted by this patch.
         5. 5. gateway-cors-preflight-cache.patch — keeps gateway CORS preflight handling compatible with browser requests.
            6. 6. base-image-apt-https-retries.patch — uses HTTPS package sources and retries for reproducible base-image package installation.
               7. 7. test-datadir-temp-cleanup.patch — removes test data directories reliably after tests.
                 
                  8. The Pub/Sub patch targets GeoServer Cloud source commit 1a5e1ee633bcd6f49d17b026d07f43df029dabfa, the version pinned in deployments/cloud-run/overlays/geonode-cloud-runtime/environment.lock.json. Actions applies it to an isolated build checkout and verifies the packaged Spring profile in the REST image. The ACL container is configured separately by the GeoNoXT Cloud Run overlay.
                 
                  9. The GeoServer submodule patches and their ordering are also listed in the workflow's “Apply build-only … patches” step. Do not apply these changes by editing files under src/ or geoserver_submodule/geoserver/ and committing them. To change behavior, edit the VeoGeo overlay or its narrowlydate this inventory and CHANGELOG.md, and run the existing Actions workflow.
