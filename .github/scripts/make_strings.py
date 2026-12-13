import json, html, pathlib

settings = json.load(open("app/settings.json"))
name = html.escape(settings.get("appName") or "My App")
admob = settings.get("admob") or {}
# Google's test App ID is used when none is given, so the app still builds.
ad_id = html.escape(admob.get("appId") or "ca-app-pub-3940256099942544~3347511713")

xml = (
    '<?xml version="1.0" encoding="utf-8"?>\n'
    "<resources>\n"
    '  <string name="app_name">' + name + "</string>\n"
    '  <string name="admob_app_id">' + ad_id + "</string>\n"
    "</resources>\n"
)
pathlib.Path("android/app/src/main/res/values/strings.xml").write_text(xml, encoding="utf-8")
print("strings.xml written for", name)
