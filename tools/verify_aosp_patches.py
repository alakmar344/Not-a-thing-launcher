#!/usr/bin/env python3
"""Verifies that all derivative edits in third_party/aosp/ are tracked in PATCHES.md
and optionally audits a merged AndroidManifest.xml for unexpected exported components
or dangerous permission regressions.

Usage:
  python3 tools/verify_aosp_patches.py
  python3 tools/verify_aosp_patches.py --manifest app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml
"""
import argparse
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

ANDROID_NS = "{http://schemas.android.com/apk/res/android}"
BASELINE_REF = "v1.5"

# Exact allowlist of components allowed to be android:exported="true" in the merged release manifest.
ALLOWED_EXPORTED_COMPONENTS = {
    "com.nothinglauncher.home.NothingLauncher",
    "com.nothinglauncher.settings.NothingSettingsActivity",
    "com.nothinglauncher.LauncherEntryActivity",
    "com.nothinglauncher.NothingDreamService",
    "com.android.launcher3.SessionCommitReceiver",
    "com.android.launcher3.AppWidgetsRestoredReceiver",
    "com.android.launcher3.notification.NotificationListener",
    "com.android.launcher3.dragndrop.AddItemActivity",
    "com.android.launcher3.LauncherProvider",
    "com.android.launcher3.graphics.LauncherCustomizationProvider",
    "rikka.shizuku.ShizukuProvider",
    "androidx.work.impl.background.systemjob.SystemJobService",
    "androidx.work.impl.diagnostics.DiagnosticsReceiver",
    "androidx.work.impl.background.systemalarm.RescheduleReceiver",
    "androidx.work.impl.background.systemalarm.ConstraintProxyUpdateReceiver",
    "androidx.work.impl.background.systemalarm.ConstraintProxy$BatteryChargingProxy",
    "androidx.work.impl.background.systemalarm.ConstraintProxy$BatteryNotLowProxy",
    "androidx.work.impl.background.systemalarm.ConstraintProxy$StorageNotLowProxy",
    "androidx.work.impl.background.systemalarm.ConstraintProxy$NetworkStateProxy",
    "androidx.profileinstaller.ProfileInstallReceiver",
}

DISALLOWED_MERGED_PERMISSIONS = {
    "android.permission.CALL_PHONE",
    "android.permission.READ_DEVICE_CONFIG",
    "android.permission.ROTATE_SURFACE_FLINGER",
    "android.permission.WAKEUP_SURFACE_FLINGER",
}


def check_patches(repo_root):
    ledger_path = os.path.join(repo_root, "third_party/aosp/PATCHES.md")
    if not os.path.exists(ledger_path):
        return ["third_party/aosp/PATCHES.md is missing"]

    ledger_text = open(ledger_path, encoding="utf-8").read()
    documented = set(re.findall(r"`(third_party/aosp/[^`]+)`", ledger_text))

    # Compare against baseline tag if present, otherwise skip diff check gracefully.
    try:
        subprocess.run(
            ["git", "rev-parse", "--verify", "--quiet", f"{BASELINE_REF}^{{commit}}"],
            cwd=repo_root,
            check=True,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
        )
    except subprocess.CalledProcessError:
        print(f"NOTE: baseline ref '{BASELINE_REF}' not found; skipping git diff check.")
        return []

    out = subprocess.check_output(
        ["git", "diff", "--name-only", BASELINE_REF, "--", "third_party/aosp/"],
        cwd=repo_root,
        text=True,
    )
    untracked = subprocess.check_output(
        ["git", "ls-files", "--others", "--exclude-standard", "--", "third_party/aosp/"],
        cwd=repo_root,
        text=True,
    )
    changed = {
        line.strip()
        for line in (out + "\n" + untracked).splitlines()
        if line.strip()
        and line.strip() not in ("third_party/aosp/README.md", "third_party/aosp/PATCHES.md")
    }

    errors = []
    for path in sorted(changed):
        if path not in documented:
            errors.append(f"undocumented AOSP edit: {path} (add row to third_party/aosp/PATCHES.md)")
    for path in sorted(documented):
        if not os.path.exists(os.path.join(repo_root, path)):
            errors.append(f"PATCHES.md references missing file: {path}")
    print(f"AOSP patch audit: {len(changed)} modified file(s) vs {BASELINE_REF}, {len(documented)} documented.")
    return errors


def check_manifest(manifest_path):
    if not os.path.exists(manifest_path):
        return [f"merged manifest not found: {manifest_path}"]
    tree = ET.parse(manifest_path)
    root = tree.getroot()
    errors = []

    for perm in root.findall("uses-permission"):
        name = perm.get(f"{ANDROID_NS}name", "")
        if name in DISALLOWED_MERGED_PERMISSIONS:
            errors.append(f"disallowed merged permission still present: {name}")

    app = root.find("application")
    if app is not None:
        for tag in ("activity", "activity-alias", "service", "receiver", "provider"):
            for el in app.findall(tag):
                name = el.get(f"{ANDROID_NS}name", "")
                exported = el.get(f"{ANDROID_NS}exported", "")
                if exported == "true" and name not in ALLOWED_EXPORTED_COMPONENTS:
                    errors.append(f"unexpected exported {tag}: {name}")
                if name == "com.android.launcher3.LauncherProvider":
                    rp = el.get(f"{ANDROID_NS}readPermission", "")
                    wp = el.get(f"{ANDROID_NS}writePermission", "")
                    if "ACCESS_LAUNCHER_DATA" in (rp, wp):
                        errors.append(
                            f"LauncherProvider still uses ACCESS_LAUNCHER_DATA (read={rp}, write={wp}); "
                            "expected signature-level READ_SETTINGS/WRITE_SETTINGS"
                        )
    print(f"Merged manifest audit: checked {manifest_path}")
    return errors


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--manifest", help="Optional merged AndroidManifest.xml to audit")
    args = ap.parse_args()

    repo_root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    errors = check_patches(repo_root)
    if args.manifest:
        errors.extend(check_manifest(args.manifest))

    for e in errors:
        print("ERROR:", e)
    sys.exit(1 if errors else 0)


if __name__ == "__main__":
    main()
