# VeoGeo build patches

These patches carry VeoGeo-specific integration without committing project-specific changes to GeoServer Cloud or its GeoServer submodule. GitHub Actions applies them to a disposable checkout. It checks each patch before applying it and inspects the resulting image for required artifacts.

## Root repository patch order

The order is defined by .github/workflows/manual-cn-vg-ghcr.yml:

1. cog-config-encrypted-fields.patch preserves encrypted COG connection fields through configuration transpilation.
2. service-bearer-auth-apps.patch registers the VeoGeo Bearer validator in service applications.
3. restconfig-sldservice-dependency.patch packages GeoServer SLDService, the VeoGeo REST configuration integration, and XOM 1.3.9. XOM supplies nu.xom.Node, required by classification generation.
4. pubsub-anonymous-subscription-expiration.patch sets an eight-day TTL for newly provisioned default Pub/Sub consumer subscriptions. The configured message retention is seven days, so the TTL exceeds retention. Pub/Sub applies this policy to subscriptions created with the setting; it does not rewrite existing subscriptions. This change does not delete existing subscriptions or queued messages.
5. gateway-cors-preflight-cache.patch keeps gateway CORS preflight handling compatible with browser requests.
6. base-image-apt-https-retries.patch uses HTTPS package sources and retries during base-image package installation.
7. test-datadir-temp-cleanup.patch removes test data directories reliably after tests.

## Pub/Sub patch provenance and verification

Target source: GeoServer Cloud commit 1a5e1ee633bcd6f49d17b026d07f43df029dabfa, pinned in deployments/cloud-run/overlays/geonode-cloud-runtime/environment.lock.json. Actions must run git apply --check, apply the patch only in its isolated build checkout, and verify the packaged Spring profile contains ttl: 8d. The ACL Cloud Run container receives the same TTL through the GeoNoXT Terraform overlay. Existing subscriptions and their messages are preserved; this setting governs newly provisioned subscriptions.

GeoServer submodule patches are listed and applied separately by the same workflow. Keep upstream source checkouts clean: make product changes in VeoGeo patches or overlays, and document purpose, source version, application order, and verification here and in CHANGELOG.md.
