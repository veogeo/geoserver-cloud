#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
veogeo_dir="$repo_root/veogeo"
revision="${REVISION:-3.1.0-SNAPSHOT}"

build_module() {
  local module_path="$1"
  local artifact_id="$2"
  local image_context_name="$3"
  local image_tag="$4"
  local dockerfile="$5"
  local base_image="$6"
  local include_artifacts="$7"
  local library_dir="${8:-${image_context_name}-libs}"
  local output_dir="$veogeo_dir/target/image-contexts/$image_context_name"
  local postprocess="${9:-}"
  local skip_tests="${10:-true}"
  local test_args=()
  if [[ "$skip_tests" == "true" ]]; then
    test_args=(-DskipTests)
  elif [[ "$skip_tests" != "false" ]]; then
    echo "skip_tests must be true or false" >&2
    return 1
  fi

  rm -rf "$output_dir"
  mkdir -p "$output_dir"
  mkdir -p "$output_dir/$library_dir"
  "$repo_root/mvnw" -f "$veogeo_dir/pom.xml" -pl "$module_path" -Drevision="$revision" "${test_args[@]}" clean package
  "$repo_root/mvnw" -f "$veogeo_dir/pom.xml" -pl "$module_path" -Drevision="$revision" dependency:copy-dependencies -DincludeScope=runtime -DincludeArtifactIds="$include_artifacts" -DoutputDirectory="$output_dir/$library_dir"
  cp "$veogeo_dir/$module_path/target/$artifact_id-$revision.jar" "$output_dir/$library_dir/"
  if [[ -n "$postprocess" ]]; then
    python3 "$veogeo_dir/$postprocess" "$output_dir/$library_dir"
  fi
  cp "$veogeo_dir/images/$dockerfile" "$output_dir/Dockerfile"
  docker build -f "$output_dir/Dockerfile" \
    --build-arg "BASE_IMAGE=$base_image" \
    -t "$image_tag" "$output_dir"
}

# Patch both runtime JARs before Maven's XML config transpiler compiles the
# Spring bean definitions into the WebUI overlay. The patched copies are then
# copied into the image; the shared Maven cache is restored on every exit.
build_printing_module() (
  set -euo pipefail

  local module_path="$1"
  local artifact_id="$2"
  local image_context_name="$3"
  local image_tag="$4"
  local dockerfile="$5"
  local base_image="$6"
  local include_artifacts="$7"
  local library_dir="$8"
  local output_dir="$veogeo_dir/target/image-contexts/$image_context_name"
  local maven_repo="${MAVEN_REPO_LOCAL:-$HOME/.m2/repository}"
  local resolved_dir backup_dir gs_printing_jar="" print_lib_jar=""

  resolved_dir="$(mktemp -d)"
  backup_dir="$(mktemp -d)"
  restore_maven_jars() {
    set +e
    if [[ -n "$gs_printing_jar" && -f "$backup_dir/gs-printing.jar" ]]; then
      cp "$backup_dir/gs-printing.jar" "$gs_printing_jar"
    fi
    if [[ -n "$print_lib_jar" && -f "$backup_dir/print-lib.jar" ]]; then
      cp "$backup_dir/print-lib.jar" "$print_lib_jar"
    fi
    rm -rf "$resolved_dir" "$backup_dir"
  }
  trap restore_maven_jars EXIT

  # The XML transpiler loads controller classes in its own classloader.
  # Install the support JAR before compiling the auto-configuration module.
  "$repo_root/mvnw" -f "$veogeo_dir/pom.xml" -pl webui/printing-support \
    -Drevision="$revision" -DskipTests clean install

  "$repo_root/mvnw" -f "$veogeo_dir/pom.xml" -pl "$module_path" \
    -Drevision="$revision" dependency:copy-dependencies \
    -DincludeScope=runtime -DincludeArtifactIds=gs-printing,print-lib \
    -DoutputDirectory="$resolved_dir"

  local gs_printing_deps=("$resolved_dir"/gs-printing-*.jar)
  local print_lib_deps=("$resolved_dir"/print-lib-*.jar)
  if [[ "${#gs_printing_deps[@]}" -ne 1 || "${#print_lib_deps[@]}" -ne 1 ]]; then
    echo "Expected one resolved gs-printing and print-lib JAR" >&2
    exit 1
  fi

  local gs_printing_name print_lib_name gs_printing_version print_lib_version
  gs_printing_name="$(basename "${gs_printing_deps[0]}")"
  print_lib_name="$(basename "${print_lib_deps[0]}")"
  gs_printing_version="${gs_printing_name#gs-printing-}"
  gs_printing_version="${gs_printing_version%.jar}"
  print_lib_version="${print_lib_name#print-lib-}"
  print_lib_version="${print_lib_version%.jar}"
  gs_printing_jar="$maven_repo/org/geoserver/extension/gs-printing/$gs_printing_version/$gs_printing_name"
  print_lib_jar="$maven_repo/org/mapfish/print/print-lib/$print_lib_version/$print_lib_name"
  if [[ ! -f "$gs_printing_jar" || ! -f "$print_lib_jar" ]]; then
    echo "Resolved printing artifacts are missing from Maven's local repository" >&2
    exit 1
  fi

  cp "$gs_printing_jar" "$backup_dir/gs-printing.jar"
  cp "$print_lib_jar" "$backup_dir/print-lib.jar"
  python3 "$veogeo_dir/scripts/patch-printing-metrics.py" "$gs_printing_jar"
  python3 "$veogeo_dir/scripts/patch-print-default.py" "$gs_printing_jar"
  python3 "$veogeo_dir/scripts/patch-printing-metrics.py" "$print_lib_jar"
  python3 "$veogeo_dir/scripts/patch-printing-log-level.py" "$print_lib_jar"

  build_module "$module_path" "$artifact_id" "$image_context_name" \
    "$image_tag" "$dockerfile" "$base_image" "$include_artifacts" "$library_dir" "" false
  python3 "$veogeo_dir/scripts/verify-printing-overlay.py" \
    "$output_dir/$library_dir" "$output_dir/$library_dir/$artifact_id-$revision.jar"
)

OIDC_WEBUI_ARTIFACTS="gs-sec-oidc-core,gs-sec-oidc-web,spring-security-oauth2-core,spring-security-oauth2-client,spring-security-oauth2-resource-server,spring-security-oauth2-jose,oauth2-oidc-sdk,jcip-annotations,content-type,lang-tag,nimbus-jose-jwt,json-path,json-smart,accessors-smart,asm,httpclient5,httpcore5,httpcore5-h2"
OIDC_SERVICE_ARTIFACTS="gs-sec-oidc-core,spring-security-oauth2-core,spring-security-oauth2-client,spring-security-oauth2-resource-server,spring-security-oauth2-jose,oauth2-oidc-sdk,jcip-annotations,content-type,lang-tag,nimbus-jose-jwt,json-path,json-smart,accessors-smart,asm,httpclient5,httpcore5,httpcore5-h2"

build_module security/oidc-login veogeo-geoserver-cloud-oidc-login webui \
  "${WEBUI_OVERLAY_IMAGE:-geoserver-cloud-webui-oidc:local}" webui.Dockerfile \
  "${WEBUI_BASE_IMAGE:-ghcr.io/veogeo/geoserver-cloud-webui:latest}" \
  "$OIDC_WEBUI_ARTIFACTS" webui-libs

# Printing is an independent WebUI integration overlay. Keep the OIDC image as
# its base so both features are available in the same WebUI image.
PRINTING_WEBUI_ARTIFACTS="veogeo-geoserver-cloud-webui-printing-support,gs-printing,print-lib,xercesImpl,pdfbox,pdfbox-io,fontbox,pdfbox-tools,jai_imageio,batik-transcoder,batik-anim,batik-css,batik-ext,batik-parser,batik-svg-dom,batik-awt-util,xmlgraphics-commons,batik-bridge,batik-script,batik-dom,batik-gvt,batik-shared-resources,batik-svggen,batik-util,batik-constants,batik-i18n,batik-xml,openpdf,json,metrics-core,metrics-jakarta-servlets,metrics-healthchecks,metrics-json,metrics-jvm,metrics-httpclient,metrics-jmx,commons-logging"
webui_overlay_image="${WEBUI_OVERLAY_IMAGE:-geoserver-cloud-webui-oidc:local}"
webui_oidc_base_image="${webui_overlay_image}-oidc-base"
docker tag "$webui_overlay_image" "$webui_oidc_base_image"
build_printing_module webui/printing veogeo-geoserver-cloud-webui-printing webui-printing \
  "$webui_overlay_image" webui-printing.Dockerfile \
  "$webui_oidc_base_image" "$PRINTING_WEBUI_ARTIFACTS" printing-libs

# The WebUI installs the interactive login filter. Other GeoServer apps only
# need the OIDC core provider so they can read that shared filter config.
build_module security/oidc-login veogeo-geoserver-cloud-oidc-login oidc-rest \
  "${REST_OVERLAY_IMAGE:-geoserver-cloud-rest-oidc:local}" oidc-app.Dockerfile \
  "${REST_BASE_IMAGE:-ghcr.io/veogeo/geoserver-cloud-rest:latest}" "$OIDC_SERVICE_ARTIFACTS" oidc-libs
build_module security/oidc-login veogeo-geoserver-cloud-oidc-login oidc-wfs \
  "${WFS_OVERLAY_IMAGE:-geoserver-cloud-wfs-oidc:local}" oidc-app.Dockerfile \
  "${WFS_BASE_IMAGE:-ghcr.io/veogeo/geoserver-cloud-wfs:latest}" "$OIDC_SERVICE_ARTIFACTS" oidc-libs
build_module security/oidc-login veogeo-geoserver-cloud-oidc-login oidc-wms \
  "${WMS_OVERLAY_IMAGE:-geoserver-cloud-wms-oidc:local}" oidc-app.Dockerfile \
  "${WMS_BASE_IMAGE:-ghcr.io/veogeo/geoserver-cloud-wms:latest}" "$OIDC_SERVICE_ARTIFACTS" oidc-libs
build_module security/oidc-login veogeo-geoserver-cloud-oidc-login oidc-wcs \
  "${WCS_OVERLAY_IMAGE:-geoserver-cloud-wcs-oidc:local}" oidc-app.Dockerfile \
  "${WCS_BASE_IMAGE:-ghcr.io/veogeo/geoserver-cloud-wcs:latest}" "$OIDC_SERVICE_ARTIFACTS" oidc-libs
build_module security/oidc-login veogeo-geoserver-cloud-oidc-login oidc-wps \
  "${WPS_OVERLAY_IMAGE:-geoserver-cloud-wps-oidc:local}" oidc-app.Dockerfile \
  "${WPS_BASE_IMAGE:-ghcr.io/veogeo/geoserver-cloud-wps:latest}" "$OIDC_SERVICE_ARTIFACTS" oidc-libs

GWC_BASE="${GWC_BASE_IMAGE:-ghcr.io/veogeo/geoserver-cloud-gwc:latest}"
GWC_MULTIDIM_IMAGE="${GWC_MULTIDIM_IMAGE:-geoserver-cloud-gwc-multidimensional:local}"
build_module gwc/multidimensional veogeo-geoserver-cloud-gwc-multidimensional gwc \
  "$GWC_MULTIDIM_IMAGE" gwc.Dockerfile \
  "$GWC_BASE" \
  "gs-wmts-multi-dimensional"
build_module security/oidc-login veogeo-geoserver-cloud-oidc-login oidc-gwc \
  "${GWC_OVERLAY_IMAGE:-geoserver-cloud-gwc-oidc:local}" oidc-app.Dockerfile \
  "$GWC_MULTIDIM_IMAGE" "$OIDC_SERVICE_ARTIFACTS" oidc-libs

# Only the gateway and interactive WebUI need durable HTTP sessions.
SESSION_ARTIFACTS="spring-session-jdbc,spring-session-core,spring-jdbc,spring-tx,HikariCP,postgresql"
webui_session_base="${WEBUI_OVERLAY_IMAGE:-geoserver-cloud-webui-oidc:local}"
build_module security/session-jdbc veogeo-geoserver-cloud-session-jdbc session-webui \
  "$webui_session_base" session.Dockerfile "$webui_session_base" "$SESSION_ARTIFACTS" session-libs
build_module security/session-jdbc veogeo-geoserver-cloud-session-jdbc session-gateway \
  "${GATEWAY_OVERLAY_IMAGE:-geoserver-cloud-gateway-session:local}" session.Dockerfile \
  "${GATEWAY_BASE_IMAGE:-ghcr.io/veogeo/geoserver-cloud-gateway:latest}" "$SESSION_ARTIFACTS" session-libs
