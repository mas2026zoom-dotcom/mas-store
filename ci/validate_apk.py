#!/usr/bin/env python3
"""Automated checks for a developer upload (test-only skeleton).
Usage: validate_apk.py APK CATEGORY(app|game) MAX_MB EXPECTED_PACKAGE [PREV_VERSION_CODE]
Prints one JSON object. Exit 0 = passed, 1 = rejected (reason in JSON)."""
import hashlib, json, re, subprocess, sys, zipfile, glob, os

apk, category, max_mb, want_pkg = sys.argv[1], sys.argv[2], int(sys.argv[3]), sys.argv[4]
prev_vc = int(sys.argv[5]) if len(sys.argv) > 5 else 0
out = {"ok": False, "reason": ""}

def fail(msg):
    out["reason"] = msg
    print(json.dumps(out)); sys.exit(1)

size = os.path.getsize(apk)
out["size"] = size
if size > max_mb * 1048576:
    fail("file too large for plan (%d MB max)" % max_mb)
if not zipfile.is_zipfile(apk):
    fail("not a valid APK/zip")
names = zipfile.ZipFile(apk).namelist()
if "AndroidManifest.xml" not in names or not any(n.startswith("classes") and n.endswith(".dex") for n in names):
    fail("missing manifest or dex code")
h = hashlib.sha256()
with open(apk, "rb") as f:
    for chunk in iter(lambda: f.read(1 << 20), b""):
        h.update(chunk)
out["sha256"] = h.hexdigest()

aapt2 = sorted(glob.glob(os.environ.get("ANDROID_HOME", "/usr/local/lib/android/sdk") + "/build-tools/*/aapt2"))
if not aapt2:
    fail("aapt2 not found on runner")
b = subprocess.run([aapt2[-1], "dump", "badging", apk], capture_output=True, text=True)
if b.returncode != 0:
    fail("APK could not be parsed")
m = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']*)'", b.stdout)
if not m:
    fail("no package info")
pkg, vc, vn = m.group(1), int(m.group(2)), m.group(3)
out.update(package=pkg, versionCode=vc, versionName=vn)
if pkg != want_pkg:
    fail("package name does not match the registered app")
if pkg.startswith(("com.mas.store", "com.android", "android")):
    fail("reserved package name")
if vc <= prev_vc:
    fail("versionCode must be higher than the published version")
perms = re.findall(r"uses-permission: name='([^']+)'", b.stdout)
out["permissions"] = perms
out["flags"] = [p for p in perms if p.endswith(("REQUEST_INSTALL_PACKAGES", "BIND_DEVICE_ADMIN", "QUERY_ALL_PACKAGES", "SYSTEM_ALERT_WINDOW", "BIND_ACCESSIBILITY_SERVICE"))]
out["ok"] = True
print(json.dumps(out))
