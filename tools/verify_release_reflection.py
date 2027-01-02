#!/usr/bin/env python3
"""Checks that a minified (R8) release build still contains everything Launcher3 loads by name.

R8 only sees code references. Launcher3 instantiates several classes from *resource strings*,
which R8 cannot see, so a keep rule that is slightly too loose produces a release APK that
compiles, passes every (unminified) debug test, and then silently loses features or crashes:

  1. ResourceBasedOverride.Overrides.getObject(Base.class, ctx, R.string.xxx_class)
       - non-empty xxx_class  -> Class.forName(name).getDeclaredConstructor(Context.class)
       - empty / failed       -> Base.class.newInstance()  (uncaught RuntimeException on failure)
  2. CustomWidgetManager / PluginManagerWrapper: every entry of R.array.custom_widget_providers
       -> Class.forName(name).getDeclaredConstructor(Context.class), cast to CustomWidgetPlugin

This script reads the real release dex (from the APK) plus the merged release resources and
fails if any of those targets is missing, lost the needed constructor, or lost its supertype.

Usage:
  tools/verify_release_reflection.py --apk app/build/outputs/apk/release/app-release.apk \
      --values app/build/intermediates/incremental/release/mergeReleaseResources/merged.dir/values/values.xml \
      --sources third_party/aosp/launcher3/src launcher3/src app/src/main/java
  (or --dex classes.dex [classes2.dex ...] instead of --apk)
"""
import argparse
import os
import re
import struct
import sys
import xml.etree.ElementTree as ET
import zipfile

RBO = 'com.android.launcher3.util.ResourceBasedOverride'
CWP = 'com.android.systemui.plugins.CustomWidgetPlugin'
CTX_CTOR = '(Landroid/content/Context;)V'
NOARG_CTOR = '()V'

# Methods added after minSdk 31 (Android 12) that D8/L8 must rewrite (or must be absent) in DEX.
# Note: List/Set/Map.of/copyOf/ofEntries, Optional.isEmpty, and Objects.requireNonNullElse* are
# natively available on API 30+ (minSdk is 31).
DISALLOWED_UNDESUGARED_METHODS = {
    ('Ljava/util/stream/Stream;', 'toList'),
    ('Ljava/nio/file/Files;', 'readString'),
    ('Ljava/nio/file/Files;', 'writeString'),
}


def _uleb(d, o):
    r = s = 0
    while True:
        b = d[o]
        o += 1
        r |= (b & 0x7F) << s
        if b < 0x80:
            return r, o
        s += 7


def parse_dex(d):
    """Returns {class_name: {'super': name, 'ifaces': [names], 'ctors': {proto}, 'public_ctors': {proto}, 'abstract': bool}}."""
    if len(d) < 0x70 or d[:4] != b'dex\n':
        raise ValueError('Invalid DEX header magic or truncated DEX data')
    u4 = lambda o: struct.unpack_from('<I', d, o)[0]
    u2 = lambda o: struct.unpack_from('<H', d, o)[0]
    n_str, o_str = u4(0x38), u4(0x3C)
    n_typ, o_typ = u4(0x40), u4(0x44)
    o_pro = u4(0x4C)
    n_fld, o_fld = u4(0x50), u4(0x54)
    n_met, o_met = u4(0x58), u4(0x5C)
    n_cls, o_cls = u4(0x60), u4(0x64)

    def string(i):
        off = u4(o_str + 4 * i)
        _, off = _uleb(d, off)
        end = d.index(b'\0', off)
        return d[off:end].decode('utf-8', 'replace')

    def typ(i):
        return string(u4(o_typ + 4 * i))

    def type_list(off):
        if off == 0:
            return []
        return [typ(u2(off + 4 + 2 * k)) for k in range(u4(off))]

    def desc_to_name(t):
        return t[1:-1].replace('/', '.') if t.startswith('L') else t

    def proto_sig(pi):
        base = o_pro + 12 * pi
        params = ''.join(type_list(u4(base + 8)))
        return '(' + params + ')' + typ(u4(base + 4))

    out = {}
    for c in range(n_cls):
        base = o_cls + 32 * c
        name = desc_to_name(typ(u4(base)))
        flags = u4(base + 4)
        sup_idx = u4(base + 8)
        sup = desc_to_name(typ(sup_idx)) if sup_idx != 0xFFFFFFFF else None
        ifaces = [desc_to_name(t) for t in type_list(u4(base + 12))]
        ctors = set()
        public_ctors = set()
        fields = set()
        data = u4(base + 24)
        if data:
            o = data
            sf, o = _uleb(d, o)
            inf, o = _uleb(d, o)
            dm, o = _uleb(d, o)
            _vm, o = _uleb(d, o)
            fidx = 0
            for _ in range(sf):
                diff, o = _uleb(d, o)
                _acc, o = _uleb(d, o)
                fidx += diff
                if fidx < n_fld:
                    fields.add(string(u4(o_fld + 8 * fidx + 4)))
            fidx = 0
            for _ in range(inf):
                diff, o = _uleb(d, o)
                _acc, o = _uleb(d, o)
                fidx += diff
                if fidx < n_fld:
                    fields.add(string(u4(o_fld + 8 * fidx + 4)))
            midx = 0
            for _ in range(dm):
                diff, o = _uleb(d, o)
                acc, o = _uleb(d, o)
                _code, o = _uleb(d, o)
                midx += diff
                if midx < n_met:
                    mbase = o_met + 8 * midx
                    if string(u4(mbase + 4)) == '<init>':
                        sig = proto_sig(u2(mbase + 2))
                        ctors.add(sig)
                        if acc & 0x0001:  # ACC_PUBLIC
                            public_ctors.add(sig)
        out[name] = {
            'super': sup,
            'ifaces': ifaces,
            'ctors': ctors,
            'public_ctors': public_ctors,
            'fields': fields,
            'abstract': bool(flags & 0x400) or bool(flags & 0x200),
        }
    undesugared = []
    for midx in range(n_met):
        mbase = o_met + 8 * midx
        cls_desc = typ(u2(mbase))
        m_name = string(u4(mbase + 4))
        if (cls_desc, m_name) in DISALLOWED_UNDESUGARED_METHODS:
            undesugared.append(f'{cls_desc}->{m_name}{proto_sig(u2(mbase + 2))}')
    return out, undesugared


def is_subtype(classes, name, target, seen=None):
    seen = seen or set()
    if name is None or name in seen:
        return False
    if name == target:
        return True
    seen.add(name)
    c = classes.get(name)
    if c is None:
        return False
    return any(is_subtype(classes, n, target, seen) for n in [c['super']] + c['ifaces'])


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('--apk')
    ap.add_argument('--dex', nargs='*', default=[])
    ap.add_argument('--values', required=True, help='merged release values.xml')
    ap.add_argument('--sources', nargs='+', required=True,
                    help='source roots scanned for Overrides.getObject(Base.class, ...) call sites')
    a = ap.parse_args()

    blobs = []
    if a.apk:
        with zipfile.ZipFile(a.apk) as z:
            blobs += [z.read(n) for n in z.namelist() if re.fullmatch(r'classes\d*\.dex', n)]
    for p in a.dex:
        with open(p, 'rb') as f:
            blobs.append(f.read())
    if not blobs:
        sys.exit('no dex input')
    classes, undesugared = {}, []
    for b in blobs:
        c, u = parse_dex(b)
        classes.update(c)
        undesugared.extend(u)

    res = ET.parse(a.values).getroot()
    errors, checked = [], 0
    for sig in sorted(set(undesugared)):
        errors.append(f'undesugared API call in release dex (breaks < minSdk 31 / Android 12): {sig}')

    def need(name, ctor, supertype, why, require_public=False):
        nonlocal checked
        checked += 1
        c = classes.get(name)
        if c is None:
            errors.append(f'{name}: class missing from release dex ({why})')
            return
        if ctor not in c['ctors']:
            errors.append(f'{name}: constructor {ctor} stripped ({why}); has {sorted(c["ctors"]) or "none"}')
        elif require_public and ctor not in c['public_ctors']:
            errors.append(f'{name}: constructor {ctor} is not ACC_PUBLIC ({why})')
        if supertype and not is_subtype(classes, name, supertype):
            errors.append(f'{name}: no longer a {supertype} ({why})')

    rbo_present = RBO in classes

    # 1a. Non-empty ResourceBasedOverride class-name strings (or flag stale pre-Android-16 entries).
    for s in res.iter('string'):
        n, v = s.get('name', ''), (s.text or '').strip()
        if n.endswith('_class') and v:
            if rbo_present:
                need(v, CTX_CTOR, RBO, f'R.string.{n}')
            else:
                checked += 1
                errors.append(
                    f'R.string.{n} ({v}): stale pre-Android-16 override resource; '
                    f'{RBO} is absent from this AOSP Launcher3 build'
                )

    # 2. Custom widget providers (persisted by index — must be non-empty and duplicate-free).
    widget_arrays = [arr for arr in res.iter('string-array') if arr.get('name') == 'custom_widget_providers']
    if not widget_arrays:
        checked += 1
        errors.append('R.array.custom_widget_providers missing from merged release resources')
    else:
        seen_widgets = set()
        widget_count = 0
        for arr in widget_arrays:
            for item in arr.iter('item'):
                widget_name = (item.text or '').strip()
                if not widget_name:
                    checked += 1
                    errors.append('R.array.custom_widget_providers contains an empty item')
                    continue
                widget_count += 1
                if widget_name in seen_widgets:
                    checked += 1
                    errors.append(f'{widget_name}: duplicate entry in R.array.custom_widget_providers')
                    continue
                seen_widgets.add(widget_name)
                need(widget_name, CTX_CTOR, CWP, 'R.array.custom_widget_providers', require_public=True)
        if widget_count == 0:
            checked += 1
            errors.append('R.array.custom_widget_providers is empty')

    # 2b. Dagger-bound plugin manager and widget holder that keep custom widgets alive in Android 16+.
    for cls_name, why in [
        ('com.android.launcher3.uioverrides.plugins.NothingPluginManagerWrapper', 'custom widget host'),
        ('com.android.launcher3.widget.NothingWidgetHolder', 'custom widget view preservation'),
    ]:
        checked += 1
        if cls_name not in classes:
            errors.append(f'{cls_name}: class missing from release dex ({why})')

    # 1b. Fallback base classes (pre-Android-16 RBO only): Overrides.getObject(Base.class, ...).
    if rbo_present:
        simple = {}
        for name in classes:
            simple.setdefault(name.rsplit('.', 1)[-1].split('$')[-1], []).append(name)
        bases = set()
        for root in a.sources:
            for dp, _, fs in os.walk(root):
                for f in fs:
                    if f.endswith(('.java', '.kt')):
                        txt = open(os.path.join(dp, f), errors='ignore').read()
                        bases.update(re.findall(r'Overrides\.getObject\(\s*([A-Za-z_][\w.]*)\.class', txt))
                        bases.update(re.findall(r'Overrides\.getObject\(\s*([A-Za-z_][\w.]*)::class\.java', txt))
        for b in sorted(bases):
            cands = [n for n in simple.get(b.split('.')[-1], []) if is_subtype(classes, n, RBO)]
            if not cands:
                continue
            for n in cands:
                if not classes[n]['abstract']:
                    need(n, NOARG_CTOR, RBO, f'Overrides.getObject({b}.class) fallback')

    # 3. Direct reflective fields required only if overlay sources still reflect on them.
    source_blob = []
    for root in a.sources:
        for dp, _, fs in os.walk(root):
            for f in fs:
                if f.endswith(('.java', '.kt')) and 'third_party/aosp' not in dp:
                    source_blob.append(open(os.path.join(dp, f), errors='ignore').read())
    overlay_text = '\n'.join(source_blob)

    required_fields = [
        (
            'com.android.launcher3.allapps.search.AppsSearchContainerLayout',
            'mSearchBarController',
            'LauncherBridge.searchControllerField',
        ),
        (
            'com.android.launcher3.allapps.search.AllAppsSearchBarController',
            'mSearchAlgorithm',
            'LauncherBridge.installSearchAlgorithm',
        ),
        (
            'com.android.launcher3.Launcher',
            'mWidgetVisibilityTracker',
            'HomeWidgetRecoveryController.disableVisibilityTrackerIfUnsupported',
        ),
    ]
    for cls_name, field_name, why in required_fields:
        if f'"{field_name}"' not in overlay_text:
            continue
        checked += 1
        if cls_name not in classes:
            errors.append(f'{cls_name}: class missing from release dex ({why})')
        elif field_name not in classes[cls_name].get('fields', set()):
            errors.append(f'{cls_name}: field {field_name} stripped/obfuscated ({why})')

    # 4. Shizuku UserService AIDL, WorkManager worker, and string-launched Activities.
    for cls_name, ctor, why in [
        ('com.nothinglauncher.feature.debloat.DebloatUserService', NOARG_CTOR, 'Shizuku UserService IPC'),
        ('com.nothinglauncher.feature.debloat.IDebloatService$Stub', None, 'Shizuku AIDL Binder Stub'),
        ('com.nothinglauncher.feature.debloat.DebloatActivity', NOARG_CTOR, 'CommandEngine setClassName'),
        ('com.nothinglauncher.feature.debloat.DeclutterActivity', NOARG_CTOR, 'CommandEngine setClassName'),
        ('com.nothinglauncher.WeatherRepository$WeatherRefreshWorker', '(Landroid/content/Context;Landroidx/work/WorkerParameters;)V', 'WorkManager reflection'),
    ]:
        if ctor is not None:
            need(cls_name, ctor, None, why)
        else:
            checked += 1
            if cls_name not in classes:
                errors.append(f'{cls_name}: class missing from release dex ({why})')

    for e in errors:
        print('ERROR:', e)
    print(f'{checked} reflective targets checked, {len(errors)} problem(s).')
    sys.exit(1 if errors else 0)


if __name__ == '__main__':
    main()
