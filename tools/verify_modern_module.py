#!/usr/bin/env python3
"""Check the packaged OruviaX API 102 entry, explicit UI scopes and runtime boundaries."""

import argparse
import re
import struct
import sys
from pathlib import Path
from zipfile import BadZipFile, ZipFile


DEFAULT_APK = Path(__file__).resolve().parents[1] / (
    "oruviax/build/outputs/apk/debugSlim/oruviax-debugSlim.apk"
)
META = "META-INF/xposed/"


def defined_classes(data):
    # Follow class_def -> type_id -> string_id. The compile-only API is expected
    # to occur in type references, so searching for strings would falsely flag it.
    # https://source.android.com/docs/core/runtime/dex-format
    if len(data) < 112:
        raise ValueError("truncated DEX")
    offset = 0
    while offset < len(data):
        magic = data[offset:offset + 8]
        if not re.fullmatch(rb"dex\n0(35|37|38|39|40|41)\x00", magic):
            raise ValueError("invalid or unsupported DEX header")
        length, header, endian = struct.unpack_from("<3I", data, offset + 32)
        container = magic == b"dex\n041\x00"
        if header != (120 if container else 112) or endian != 0x12345678:
            raise ValueError("invalid DEX header size or byte order")
        if length < header or offset + length > len(data):
            raise ValueError("invalid DEX file size")
        if container:
            if struct.unpack_from("<2I", data, offset + 112) != (len(data), offset):
                raise ValueError("invalid DEX container")
        elif length != len(data):
            raise ValueError("unexpected data after DEX")

        strings, string_ids, types, type_ids = struct.unpack_from("<4I", data, offset + 56)
        count, definitions = struct.unpack_from("<2I", data, offset + 96)
        for i in range(count):
            type_idx, = struct.unpack_from("<I", data, definitions + 32 * i)
            if type_idx >= types:
                raise ValueError("invalid DEX class type index")
            name_idx, = struct.unpack_from("<I", data, type_ids + 4 * type_idx)
            if name_idx >= strings:
                raise ValueError("invalid DEX descriptor index")
            pos, = struct.unpack_from("<I", data, string_ids + 4 * name_idx)
            # Skip the unsigned LEB128 length. Both relevant prefixes are ASCII.
            for _ in range(5):
                pos += 1
                if data[pos - 1] < 128:
                    break
            else:
                raise ValueError("invalid DEX string length")
            yield data[pos:data.index(b"\0", pos)]
        offset += length


def verify(apk):
    with ZipFile(apk) as archive:
        files = archive.namelist()
        if len(files) != len(set(files)):
            raise ValueError("duplicate ZIP entries")
        for path in ("assets/xposed_init", "assets/native_init", META + "native_init", META + "native_init.list"):
            if path in files:
                raise ValueError(f"unexpected entry {path}")

        entry = archive.read(META + "java_init.list").decode("utf-8").strip()
        if not re.fullmatch(r"com\.mi\.oruviax(?:\.[A-Za-z_$][\w$]*)+", entry, re.ASCII):
            raise ValueError("expected a single com.mi.oruviax.* class in java_init.list")
        scopes = sorted(archive.read(META + "scope.list").strip().splitlines())
        expected = {
            b"com.android.launcher", b"system", b"com.android.systemui", b"com.android.settings", b"com.oplus.aod",
            b"com.android.phone", b"com.coloros.phonemanager", b"com.coloros.securepay", b"com.coloros.oshare",
            b"com.heytap.themestore", b"com.oplus.themestore", b"com.coloros.smartsidebar",
            b"com.android.photopicker", b"com.google.android.photopicker",
            b"com.oplus.screenshot", b"com.coloros.screenshot",
            b"com.oplus.screenrecorder", b"com.coloros.screenrecorder",
            b"com.oplus.multiapp", b"com.oplus.battery", b"com.oplus.ota", b"com.oplus.sau",
            b"com.oplus.trafficmonitor", b"com.coloros.weather2",
            b"com.oplus.securitypermission",
            b"com.oplus.safecenter",
            b"com.android.permissioncontroller",
            b"com.google.android.permissioncontroller",
            b"com.oplus.games",
            b"com.oplus.wallpapers",
            b"com.heytap.colorfulengine",
            b"com.oplus.engineermode",
            b"com.heytap.pictorial",
            b"com.nearme.instant.platform",
            b"com.coloros.assistantscreen",
            b"com.coloros.translate",
            b"com.coloros.filemanager",
            b"com.oplus.euicc",
            b"com.google.android.euicc",
            b"com.coloros.gallery3d",
            b"com.heytap.market",
            b"com.oplus.appdetail",
            b"com.oplus.stdsp",
            b"com.google.android.googlequicksearchbox",
            # Added by the features in com.mi.oruviax.seraphim.
            b"com.oplus.safecenter",
            b"com.oplus.notificationmanager",
            b"com.coloros.colordirectservice",
            b"com.oplus.metis",
            b"com.oplus.athena",
            b"com.oplus.appdetail",
            b"com.oplus.stdsp",
            b"com.heytap.browser",
            b"com.finshell.wallet",
            b"com.oplus.keyboard",
            b"com.android.packageinstaller",
            b"com.google.android.packageinstaller",
            b"com.heytap.market",
            b"com.google.android.googlequicksearchbox",
        }
        if scopes != sorted(expected):
            raise ValueError(f"unexpected or duplicate scopes {set(scopes) ^ expected}")
        props = {}
        for line in archive.read(META + "module.prop").decode("utf-8").splitlines():
            if not line.strip() or line.lstrip().startswith(("#", "!")):
                continue
            key, sep, value = line.partition("=")
            key = key.strip()
            if not sep or not key or key in props:
                raise ValueError(f"invalid or duplicate module.prop key {key!r}")
            props[key] = value.strip()
        for key, value in (("minApiVersion", "102"), ("targetApiVersion", "102"), ("staticScope", "false")):
            if props.get(key) != value:
                raise ValueError(f"module.prop must declare {key}={value}")

        target = b"L" + entry.replace(".", "/").encode("ascii") + b";"
        found = []
        required = {b"com.android.launcher3.folder.PreviewItemManager", b"createFirstItemAnimation",
                    b"com.android.launcher3.folder.FolderPreviewItemAnim", b"oruvia_launcher",
                    b"launcher_custom_grid_config", b"launcher_hide_widget_labels", b"launcher_taskbar_search_box",
                    b"launcher_dock_corner_mode", b"getRegularCompoundDrawablePadding",
                    b"launcher_rightmost_categories", b"assistant_screen_type_left_enable", b"getCategoryRecyclerView",
                    # Transition settings stay readable while the disabled renderer can be stripped by R8.
                    b"launcher_ios_motion", b"launcher_ios_bounce_strength",
                    b"oruvia_features", b"phonemanager_skip_dialog_countdown", b"secure_pay_hide_risk_cloud",
                    b"theme_store_hide_ads", b"oshare_unlimited_visibility", b"photopicker_native",
                    b"screenshot_exclude_floating_apps", b"keyguard_screen_off_recording",
                    b"smart_sidebar_allow_apps", b"aod_enhance_enabled",
                    b"setupContentDimensions", b"getSupportedShortcuts",
                    # Features of this fork only, in com.mi.oruviax.seraphim.
                    b"launcher_all_number_badge", b"launcher_free_folder", b"launcher_folder_add_apps",
                    b"launcher_folder_delete"}
        if "classes.dex" not in files:
            raise ValueError("missing classes.dex")
        for name in files:
            if not re.fullmatch(r"classes[0-9]*\.dex", name):
                continue
            data = archive.read(name)
            required = {s for s in required if s not in data}
            if b"persist.sys.oost." in data or b"setprop " in data:
                raise ValueError(f"legacy property writer in {name}")
            for desc in defined_classes(data):
                if desc.startswith(b"Lio/github/libxposed/api/"):
                    raise ValueError(f"framework API class packaged in {name}: {desc!r}")
                if desc == target:
                    found.append(name)
        if required:
            raise ValueError(f"missing module binding after shrinking: {sorted(required)}")
        if len(found) != 1:
            raise ValueError(f"expected one definition of {entry}, found {len(found)}")
        return entry, found[0]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path, nargs="?", default=DEFAULT_APK)
    args = parser.parse_args()
    try:
        entry, dex = verify(args.apk)
    except (OSError, BadZipFile, KeyError, ValueError, IndexError, struct.error) as exc:
        print(f"FAIL {args.apk} - {exc}", file=sys.stderr)
        return 1
    print(f"PASS API 102, explicit app and system scopes, {entry} in {dex}, no legacy/native entry or bundled API")
    return 0


if __name__ == "__main__":
    sys.exit(main())
