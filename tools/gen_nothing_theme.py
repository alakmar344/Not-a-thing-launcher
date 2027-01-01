#!/usr/bin/env python3
"""Generates the Not a Thing colour layer that sits on top of stock AOSP Launcher3.

Replaces BOTH:
1. Android 12-13 Material You tonal palettes (``@android:color/system_{accent1..neutral2}_{0..1000}``)
2. Android 14-17 semantic system color roles (``values-v34/`` & ``values-night-v34/``:
   ``system_surface_*``, ``system_primary_*``, ``system_error_*``, ``system_outline_*``, etc.)
3. Pre-API-31 baseline hex colors and fixed Launcher3 surfaces (popups, folders, dots, taskbar).

Everything is written to app/src/main/res-launcher3-theme (committed, zero Python needed at build time).
"""
import colorsys
import os
import re
import shutil

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
L3_RES = os.path.join(ROOT, "third_party/aosp/launcher3/res")
OUT = os.path.join(ROOT, "app/src/main/res-launcher3-theme")

TONES = [0, 10, 50, 100, 200, 300, 400, 500, 600, 700, 800, 900, 1000]

# Lucent Paper & Obsidian (v1.5): canonical DesignTokens greys + Signal Red accent3.
GREY = ["#FFFFFF", "#FBFBF8", "#F4F3EF", "#ECEAE4", "#D4D2CB", "#B5B3AC", "#999893",
        "#7D7F85", "#5D6371", "#383D48", "#1A1D23", "#111214", "#000000"]
COOL_GREY = ["#FFFFFF", "#F9FAFB", "#F2F3F5", "#E7E9EE", "#CDD1DA", "#B0B6C2", "#939AA9",
             "#778091", "#525866", "#454C5C", "#2D313B", "#1A1D23", "#07080A"]
SIGNAL_RED = ["#FFFFFF", "#FFF5F5", "#FFE6E8", "#FFC9CD", "#FF9CA2", "#FF737B", "#FF525C",
              "#C41926", "#A4131E", "#840E17", "#610A11", "#3D060B", "#1A0305"]

PALETTE = {
    "accent1": GREY,
    "accent2": COOL_GREY,
    "accent3": SIGNAL_RED,
    "neutral1": GREY,
    "neutral2": COOL_GREY,
}

# Explicit Android 14+ (API 34-37) semantic role -> fixed Not a Thing palette token map.
V34_ROLES = {
    # Light mode
    "system_background_light": "@color/nt_neutral1_50",
    "system_on_background_light": "@color/nt_neutral1_900",
    "system_surface_light": "@color/nt_neutral1_50",
    "system_surface_bright_light": "@color/nt_neutral1_0",
    "system_surface_dim_light": "@color/nt_neutral1_200",
    "system_surface_container_lowest_light": "@color/nt_neutral1_0",
    "system_surface_container_low_light": "@color/nt_neutral1_10",
    "system_surface_container_light": "@color/nt_neutral1_100",
    "system_surface_container_high_light": "@color/nt_neutral1_100",
    "system_surface_container_highest_light": "@color/nt_neutral1_200",
    "system_surface_variant_light": "@color/nt_neutral1_100",
    "system_surface_tint_light": "@color/nt_neutral1_900",
    "system_on_surface_light": "@color/nt_neutral1_900",
    "system_on_surface_variant_light": "@color/nt_neutral2_600",
    "system_inverse_surface_light": "@color/nt_neutral1_900",
    "system_inverse_on_surface_light": "@color/nt_neutral1_50",
    "system_inverse_primary_light": "@color/nt_neutral1_100",
    "system_primary_light": "@color/nt_neutral1_900",
    "system_primary_dim_light": "@color/nt_neutral1_800",
    "system_on_primary_light": "@color/nt_neutral1_0",
    "system_primary_container_light": "@color/nt_neutral1_100",
    "system_on_primary_container_light": "@color/nt_neutral1_900",
    "system_secondary_light": "@color/nt_neutral2_600",
    "system_secondary_dim_light": "@color/nt_neutral2_700",
    "system_on_secondary_light": "@color/nt_neutral1_0",
    "system_secondary_container_light": "@color/nt_neutral1_100",
    "system_on_secondary_container_light": "@color/nt_neutral1_900",
    "system_tertiary_light": "@color/nt_accent3_500",
    "system_tertiary_dim_light": "@color/nt_accent3_600",
    "system_on_tertiary_light": "@color/nt_neutral1_0",
    "system_tertiary_container_light": "@color/nt_accent3_50",
    "system_on_tertiary_container_light": "@color/nt_accent3_700",
    "system_error_light": "@color/nt_accent3_500",
    "system_error_dim_light": "@color/nt_accent3_600",
    "system_on_error_light": "@color/nt_neutral1_0",
    "system_error_container_light": "@color/nt_accent3_50",
    "system_on_error_container_light": "@color/nt_accent3_700",
    "system_outline_light": "@color/nt_neutral2_600",
    "system_outline_variant_light": "@color/nt_neutral1_200",
    "system_control_activated_light": "@color/nt_accent3_500",
    "system_control_highlight_light": "@color/nt_neutral1_200",
    "system_control_normal_light": "@color/nt_neutral2_600",
    "system_scrim_light": "@color/nt_neutral1_1000",
    "system_shadow_light": "@color/nt_neutral1_1000",
    "system_text_hint_inverse_light": "@color/nt_neutral1_300",
    "system_text_primary_inverse_light": "@color/nt_neutral1_50",
    "system_text_primary_inverse_disable_only_light": "@color/nt_neutral1_200",
    "system_text_secondary_and_tertiary_inverse_light": "@color/nt_neutral1_200",
    "system_text_secondary_and_tertiary_inverse_disabled_light": "@color/nt_neutral1_300",
    "system_palette_key_color_primary_light": "@color/nt_neutral1_600",
    "system_palette_key_color_secondary_light": "@color/nt_neutral2_600",
    "system_palette_key_color_tertiary_light": "@color/nt_accent3_500",
    "system_palette_key_color_neutral_light": "@color/nt_neutral1_500",
    "system_palette_key_color_neutral_variant_light": "@color/nt_neutral2_500",
    "system_palette_key_color_error_light": "@color/nt_accent3_500",

    # Dark mode
    "system_background_dark": "@color/nt_neutral1_900",
    "system_on_background_dark": "@color/nt_neutral1_50",
    "system_surface_dark": "@color/nt_neutral1_900",
    "system_surface_bright_dark": "@color/nt_neutral1_800",
    "system_surface_dim_dark": "@color/nt_neutral1_1000",
    "system_surface_container_lowest_dark": "@color/nt_neutral1_1000",
    "system_surface_container_low_dark": "@color/nt_neutral1_900",
    "system_surface_container_dark": "@color/nt_neutral1_800",
    "system_surface_container_high_dark": "@color/nt_neutral1_800",
    "system_surface_container_highest_dark": "@color/nt_neutral2_800",
    "system_surface_variant_dark": "@color/nt_neutral1_800",
    "system_surface_tint_dark": "@color/nt_neutral1_50",
    "system_on_surface_dark": "@color/nt_neutral1_50",
    "system_on_surface_variant_dark": "@color/nt_neutral2_300",
    "system_inverse_surface_dark": "@color/nt_neutral1_50",
    "system_inverse_on_surface_dark": "@color/nt_neutral1_900",
    "system_inverse_primary_dark": "@color/nt_neutral1_900",
    "system_primary_dark": "@color/nt_neutral1_50",
    "system_primary_dim_dark": "@color/nt_neutral1_200",
    "system_on_primary_dark": "@color/nt_neutral1_900",
    "system_primary_container_dark": "@color/nt_neutral1_800",
    "system_on_primary_container_dark": "@color/nt_neutral1_50",
    "system_secondary_dark": "@color/nt_neutral2_300",
    "system_secondary_dim_dark": "@color/nt_neutral2_400",
    "system_on_secondary_dark": "@color/nt_neutral1_900",
    "system_secondary_container_dark": "@color/nt_neutral1_800",
    "system_on_secondary_container_dark": "@color/nt_neutral1_50",
    "system_tertiary_dark": "@color/nt_accent3_400",
    "system_tertiary_dim_dark": "@color/nt_accent3_500",
    "system_on_tertiary_dark": "@color/nt_accent3_1000",
    "system_tertiary_container_dark": "@color/nt_accent3_800",
    "system_on_tertiary_container_dark": "@color/nt_accent3_50",
    "system_error_dark": "@color/nt_accent3_400",
    "system_error_dim_dark": "@color/nt_accent3_500",
    "system_on_error_dark": "@color/nt_accent3_1000",
    # WCAG AA >= 4.5:1 on nt_accent3_800 (#610A11) / nt_accent3_600 (#A4131E): use nt_accent3_50 (#FFE6E8)!
    "system_error_container_dark": "@color/nt_accent3_800",
    "system_on_error_container_dark": "@color/nt_accent3_50",
    "system_outline_dark": "@color/nt_neutral2_400",
    "system_outline_variant_dark": "@color/nt_neutral2_800",
    "system_control_activated_dark": "@color/nt_accent3_400",
    "system_control_highlight_dark": "@color/nt_neutral1_700",
    "system_control_normal_dark": "@color/nt_neutral2_300",
    "system_scrim_dark": "@color/nt_neutral1_1000",
    "system_shadow_dark": "@color/nt_neutral1_1000",
    "system_text_hint_inverse_dark": "@color/nt_neutral2_600",
    "system_text_primary_inverse_dark": "@color/nt_neutral1_900",
    "system_text_primary_inverse_disable_only_dark": "@color/nt_neutral2_600",
    "system_text_secondary_and_tertiary_inverse_dark": "@color/nt_neutral2_600",
    "system_text_secondary_and_tertiary_inverse_disabled_dark": "@color/nt_neutral2_500",
    "system_palette_key_color_primary_dark": "@color/nt_neutral1_400",
    "system_palette_key_color_secondary_dark": "@color/nt_neutral2_400",
    "system_palette_key_color_tertiary_dark": "@color/nt_accent3_400",
    "system_palette_key_color_neutral_dark": "@color/nt_neutral1_500",
    "system_palette_key_color_neutral_variant_dark": "@color/nt_neutral2_500",
    "system_palette_key_color_error_dark": "@color/nt_accent3_400",

    # Fixed roles
    "system_primary_fixed": "@color/nt_neutral1_100",
    "system_primary_fixed_dim": "@color/nt_neutral1_200",
    "system_on_primary_fixed": "@color/nt_neutral1_900",
    "system_on_primary_fixed_variant": "@color/nt_neutral1_700",
    "system_secondary_fixed": "@color/nt_neutral2_100",
    "system_secondary_fixed_dim": "@color/nt_neutral2_200",
    "system_on_secondary_fixed": "@color/nt_neutral1_900",
    "system_on_secondary_fixed_variant": "@color/nt_neutral2_700",
    "system_tertiary_fixed": "@color/nt_accent3_100",
    "system_tertiary_fixed_dim": "@color/nt_accent3_200",
    "system_on_tertiary_fixed": "@color/nt_accent3_1000",
    "system_on_tertiary_fixed_variant": "@color/nt_accent3_700",
}

FORCE = {
    "popup_shade_first": "@color/surface_sheet",
    "popup_shade_second": "@color/surface_sheet",
    "popup_shade_third": "@color/surface_sheet",
    "popup_color_background": "@color/surface_sheet",
    "notification_dot_color_light": "@color/accent_brand",
    "notification_dot_color_dark": "@color/accent_brand",
    "popup_notification_dot_light": "@color/accent_brand",
    "popup_notification_dot_dark": "@color/accent_brand",
    "folder_background_light": "@color/surface_sheet",
    "folder_background_dark": "@color/surface_sheet",
    "folder_preview_light": "@color/surface_raised",
    "folder_preview_dark": "@color/surface_raised",
    "workspace_accent_color_light": "@color/nothing_white",
    "workspace_accent_color_dark": "@color/ink",
    "drop_target_hover_button_color_light": "@color/nothing_red",
    "drop_target_hover_button_color_dark": "@color/nothing_red",
    "drop_target_hover_text_color_light": "@color/nothing_white",
    "drop_target_hover_text_color_dark": "@color/nothing_white",
    # Fix WCAG AA contrast for error containers and selected light drawer tab text
    "system_on_error_container_dark": "@color/nt_accent3_50",
    "system_error_container_dark": "@color/nt_accent3_800",
    # Fix invisible black taskbar running/minimized indicators on dark taskbar
    "taskbar_running_app_indicator_color": "@color/text_primary",
    "taskbar_minimized_app_indicator_color": "@color/text_secondary",
    "taskbar_background_dark": "@color/nt_neutral1_900",
    "wallpaper_popup_scrim": "@color/nt_neutral1_900",
    "work_turn_on_stroke": "@color/nt_accent1_600",
    "arrow_tip_view_bg": "@color/nt_neutral1_900",
    "arrow_tip_view_content": "@color/nt_neutral1_0",
    "button_bg": "@color/nt_neutral1_900",
    "button_text": "@color/nt_neutral1_0",
}

SYSTEM_TONE_REF = re.compile(r"@android:color/system_(accent1|accent2|accent3|neutral1|neutral2)_(\d+)")
SYSTEM_ANY_REF = re.compile(r"@android:color/(system_[a-z0-9_]+)")
COLOR_ENTRY = re.compile(r'<color\s+name="([^"]+)"\s*>\s*([^<]*?)\s*</color>', re.S)
HEXCOL = re.compile(r"^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")

HEADER = ("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
          "<!-- GENERATED by tools/gen_nothing_theme.py from AOSP Launcher3 resources. Do not edit. -->\n")


def map_system_ref(match):
    full = match.group(1)
    if full in V34_ROLES:
        return V34_ROLES[full]
    m_tone = re.match(r"^system_(accent1|accent2|accent3|neutral1|neutral2)_(\d+)$", full)
    if m_tone:
        return f"@color/nt_{m_tone.group(1)}_{m_tone.group(2)}"
    return match.group(0)


def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as fh:
        fh.write(text)


def to_nothing(hex_value, name):
    digits = hex_value[1:]
    alpha = digits[:2] if len(digits) == 8 else ""
    rgb = digits[-6:]
    r, g, b = (int(rgb[i:i + 2], 16) / 255 for i in (0, 2, 4))
    _, lightness, saturation = colorsys.rgb_to_hls(r, g, b)
    if saturation < 0.12:
        return hex_value
    ramp = SIGNAL_RED if ("tertiary" in name or "error" in name) else GREY

    def light(h):
        rr, gg, bb = (int(h[i:i + 2], 16) / 255 for i in (1, 3, 5))
        return colorsys.rgb_to_hls(rr, gg, bb)[1]

    best = min(ramp, key=lambda h: abs(light(h) - lightness))
    return "#" + alpha + best[1:]


def main():
    if os.path.isdir(OUT):
        shutil.rmtree(OUT)

    # 1. Fixed palette tokens.
    lines = [HEADER, "<resources>\n"]
    for family, ramp in PALETTE.items():
        for tone, value in zip(TONES, ramp):
            lines.append(f'    <color name="nt_{family}_{tone}">{value}</color>\n')
    lines.append("</resources>\n")
    write(os.path.join(OUT, "values", "nt_palette.xml"), "".join(lines))

    counts = {"colors": 0, "files": 0, "baseline": 0, "v34": 0}
    for qualifier in sorted(os.listdir(L3_RES)):
        src_dir = os.path.join(L3_RES, qualifier)
        if not os.path.isdir(src_dir):
            continue
        is_values = qualifier == "values" or qualifier.startswith("values-")
        for fname in sorted(os.listdir(src_dir)):
            src = os.path.join(src_dir, fname)
            if not fname.endswith(".xml"):
                continue
            text = open(src, encoding="utf-8").read()
            if is_values:
                if "<color" not in text:
                    continue
                overrides = []
                for name, value in COLOR_ENTRY.findall(text):
                    if name in FORCE:
                        overrides.append((name, FORCE[name]))
                    elif SYSTEM_ANY_REF.search(value):
                        replaced = SYSTEM_ANY_REF.sub(map_system_ref, value)
                        if replaced != value:
                            overrides.append((name, replaced))
                            if "v34" in qualifier:
                                counts["v34"] += 1
                    elif qualifier in ("values", "values-night") and HEXCOL.match(value):
                        mapped = to_nothing(value, name)
                        if mapped != value:
                            overrides.append((name, mapped))
                            counts["baseline"] += 1
                if overrides:
                    body = "".join(f'    <color name="{n}">{v}</color>\n' for n, v in overrides)
                    write(os.path.join(OUT, qualifier, "nt_" + fname),
                          HEADER + "<resources>\n" + body + "</resources>\n")
                    counts["colors"] += len(overrides)
            elif fname[:-4] in FORCE and qualifier.startswith("color"):
                write(os.path.join(OUT, qualifier, fname), HEADER +
                      '<selector xmlns:android="http://schemas.android.com/apk/res/android">\n'
                      f'    <item android:color="{FORCE[fname[:-4]]}" />\n</selector>\n')
                counts["files"] += 1
            elif SYSTEM_ANY_REF.search(text):
                body = SYSTEM_ANY_REF.sub(map_system_ref, text)
                body = re.sub(r"^<\?xml[^>]*\?>\s*", "", body)
                write(os.path.join(OUT, qualifier, fname), HEADER + body)
                counts["files"] += 1

    # Post-fix WCAG AA contrast on light selected drawer tab text (#FFFFFF on #5D6371 = 6.08:1).
    tab_text_v31 = os.path.join(OUT, "color-v31", "all_apps_tab_text.xml")
    if os.path.isfile(tab_text_v31):
        t = open(tab_text_v31, encoding="utf-8").read()
        t = t.replace("@color/nt_neutral1_200", "@color/nt_neutral1_0")
        write(tab_text_v31, t)

    print(f"palette: {sum(len(r) for r in PALETTE.values())} tones; overrides: "
          f"{counts['colors']} colours ({counts['v34']} v34+, {counts['baseline']} baseline), {counts['files']} files")


if __name__ == "__main__":
    main()
