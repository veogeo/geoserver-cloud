#!/usr/bin/env python3
"""Check the upstream ACL panel and dependency version used by VeoGeo."""

from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET


def require(condition: bool, message: str) -> None:
    if not condition:
        raise SystemExit(message)


def maven_property(pom: Path, name: str) -> str | None:
    root = ET.parse(pom).getroot()
    return root.findtext(f"{{*}}properties/{{*}}{name}")


geoserver = Path(sys.argv[1])
cloud_pom = Path(sys.argv[2])
panel = geoserver / "src/community/acl/web/src/main/java/org/geoserver/acl/plugin/web/components"
java = (panel / "RulesTablePanel.java").read_text()
html = (panel / "RulesTablePanel$UpDownButtonsPanel.html").read_text()
theme = (geoserver / "src/theme/src/main/resources/css/geoserver.css").read_text()

require('setVisibility(tag, RulesTablePanel.this.getDataProvider().canUp(rule))' in java,
        "ACL up button no longer uses class-based visibility")
require('setVisibility(tag, RulesTablePanel.this.getDataProvider().canDown(rule))' in java,
        "ACL down button no longer uses class-based visibility")
require('tag.put("class", "visibility-hidden")' in java and
        'tag.put("class", "visibility-visible")' in java,
        "ACL panel does not select the theme visibility classes")
require(re.search(r"\.visibility-hidden\s*\{\s*visibility:\s*hidden\s*;", theme),
        "GeoServer theme lacks the hidden visibility class")
require(re.search(r"\.visibility-visible\s*\{\s*visibility:\s*visible\s*;", theme),
        "GeoServer theme lacks the visible visibility class")
require('style="' not in html and 'tag.put("style"' not in java,
        "ACL action buttons rely on inline styles blocked by CSP")

cloud_acl = maven_property(cloud_pom, "acl.version")
geoserver_acl = maven_property(geoserver / "src/community/acl/pom.xml", "geoserver-acl.version")
require(cloud_acl is not None and cloud_acl == geoserver_acl,
        f"GeoServer Cloud ACL {cloud_acl!r} differs from GeoServer ACL {geoserver_acl!r}")
print(f"Upstream ACL panel is CSP-compatible; both builds use ACL {cloud_acl}")
