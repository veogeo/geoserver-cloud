#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
veogeo_dir="$repo_root/veogeo"
revision="${REVISION:-3.1.0-SNAPSHOT}"
output_dir="${1:-$veogeo_dir/target/sldservice-libs}"
module_dir="$veogeo_dir/restconfig/sldservice"
artifact="veogeo-geoserver-cloud-restconfig-sldservice"

mkdir -p "$output_dir"
rm -f "$output_dir"/gs-sldservice-*.jar "$output_dir"/"$artifact"-*.jar

"$repo_root/mvnw" -f "$module_dir/pom.xml" \
  -Drevision="$revision" -Dmaven.test.skip=true clean package
"$repo_root/mvnw" -f "$module_dir/pom.xml" \
  -Drevision="$revision" dependency:copy-dependencies \
  -DincludeScope=runtime -DincludeArtifactIds=gs-sldservice \
  -DoutputDirectory="$output_dir"

sldservice_jars=("$output_dir"/gs-sldservice-*.jar)
if [[ "${#sldservice_jars[@]}" -ne 1 || ! -f "${sldservice_jars[0]}" ]]; then
  echo "Expected exactly one gs-sldservice JAR in $output_dir" >&2
  exit 1
fi

cp "$module_dir/target/$artifact-$revision.jar" "$output_dir/"
printf 'GeoServer Cloud SLDService libraries written to %s\n' "$output_dir"
