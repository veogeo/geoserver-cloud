#!/usr/bin/env python3
"""Check the ACL panel CSS reference in the isolated GeoServer build tree."""
from pathlib import Path
import sys

root = Path(sys.argv[1]) / "src/community/acl/web/src/main/java/org/geoserver/acl/plugin/web/components"
java = (root / "RulesTablePanel.java").read_text()
css = (root / "RulesTablePanel$UpDownButtonsPanel.css").read_text()
html = (root / "RulesTablePanel$UpDownButtonsPanel.html").read_text()
assert 'WebUtils.toResourceName(UpDownButtonsPanel.class, "css")' in java
assert 'rules-table-action-hidden' in java and 'visibility:hidden' not in java
assert '.rules-table-action-hidden' in css and 'visibility: hidden' in css
assert '.rules-table-action-buttons' in css and 'white-space: nowrap' in css
assert 'style="' not in html and 'rules-table-action-buttons' in html
print("ACL panel references its packaged CSS and uses class-based visibility")
