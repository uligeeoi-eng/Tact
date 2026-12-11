#!/usr/bin/env python3
"""Inspects a built APK: package, version, SDK levels, permissions, zip alignment, DEX, signature.

Usage: tools/verify_apk.py APK --signing {unsigned,signed} [--report FILE]
                           [--version-code N] [--version-name X.Y.Z] [--cert-sha256 HEX]
--version-name: the APK must carry exactly this versionName (the version chosen for the build).
--version-code: the APK must carry exactly this versionCode (CI passes the run number, so every build is
                newer than the previous one and installs over it).
--cert-sha256:  the APK must be signed by this certificate (SHA-256, hex). A different key cannot update
                the installed app, so a mismatch fails the build instead of shipping an APK that cannot update.
Needs ANDROID_HOME and BUILD_TOOLS_VERSION. Exit code 1 if any check fails.
"""

import argparse
import hashlib
import os
import re
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

PACKAGE = "com.takt.metronome"
MIN_SDK, TARGET_SDK = "26", "36"
MUST_HAVE_CLASSES = [f"L{PACKAGE.replace('.', '/')}/MainActivity;", f"L{PACKAGE.replace('.', '/')}/MetronomeService;"]


def run(*cmd):
    p = subprocess.run([str(c) for c in cmd], capture_output=True, text=True, errors="replace")
    return p.returncode, p.stdout + p.stderr


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("apk", type=Path)
    ap.add_argument("--signing", choices=["unsigned", "signed"], required=True)
    ap.add_argument("--report", type=Path)
    ap.add_argument("--version-code", type=int)
    ap.add_argument("--version-name")
    ap.add_argument("--cert-sha256")
    args = ap.parse_args()

    tools = Path(os.environ["ANDROID_HOME"]) / "build-tools" / os.environ["BUILD_TOOLS_VERSION"]
    results, notes = [], []

    def check(label, ok, detail=""):
        results.append((label, bool(ok), detail))

    apk = args.apk
    check("APK exists and is not empty", apk.is_file() and apk.stat().st_size > 0)
    if not results[-1][1]:
        return finish(args, results, notes)
    data = apk.read_bytes()
    notes.append(f"File: `{apk.name}`, {len(data)} bytes ({len(data) / 1048576:.2f} MiB)")
    notes.append(f"SHA-256: `{hashlib.sha256(data).hexdigest()}`")

    with zipfile.ZipFile(apk) as z, tempfile.TemporaryDirectory() as tmp:
        check("ZIP integrity", z.testzip() is None)

        code, badging = run(tools / "aapt2", "dump", "badging", apk)
        check("Package is readable (aapt2)", code == 0 and f"name='{PACKAGE}'" in badging)
        vcode = re.search(r"versionCode='(\d+)'", badging)
        vname = re.search(r"versionName='([^']*)'", badging)
        notes.append(f"versionCode: {vcode[1] if vcode else '?'}, versionName: {vname[1] if vname else '?'}")
        if args.version_name is not None:
            check(f"versionName is {args.version_name}", vname and vname[1] == args.version_name,
                  f"found {vname and vname[1]}")
        if args.version_code is not None:
            check(f"versionCode is {args.version_code} (newer than every earlier build)",
                  vcode and int(vcode[1]) == args.version_code, f"found {vcode and vcode[1]}")
        min_sdk = re.search(r"^(?:sdkVersion|minSdkVersion):'(\d+)'", badging, re.M)
        target = re.search(r"^targetSdkVersion:'(\d+)'", badging, re.M)
        check(f"minSdk {MIN_SDK}, targetSdk {TARGET_SDK}",
              min_sdk and target and (min_sdk[1], target[1]) == (MIN_SDK, TARGET_SDK),
              f"min={min_sdk and min_sdk[1]} target={target and target[1]}")
        check("No INTERNET permission (the app works fully offline)", "android.permission.INTERNET" not in badging)
        check("Not debuggable", "application-debuggable" not in badging)

        names = z.namelist()
        check("Languages are limited to English and Ukrainian",
              not [n for n in names if re.match(r"res/values-(?!en|uk)[a-z]{2}", n)], "")

        native = [i for i in z.infolist() if i.filename.startswith("lib/") and not i.is_dir()]
        check("Native libraries (from AndroidX) are stored uncompressed",
              all(i.compress_type == zipfile.ZIP_STORED for i in native), f"{len(native)} files")

        classes = ""
        dexdump_ok = True
        for n in names:
            if re.fullmatch(r"classes\d*\.dex", n):
                code, out = run(tools / "dexdump", z.extract(n, tmp))
                dexdump_ok &= code == 0
                classes += out
        check("DEX is readable", dexdump_ok and classes)
        missing = [c for c in MUST_HAVE_CLASSES if f"'{c}'" not in classes]
        check("Manifest entry points survive R8", not missing, ", ".join(missing))

    code, out = run(tools / "zipalign", "-c", "-P", "16", "-v", "4", apk)
    check("zipalign -c -P 16 4", code == 0, "" if code == 0 else out[-600:])

    code, out = run(tools / "apksigner", "verify", "--verbose", "--print-certs", apk)
    if args.signing == "signed":
        check("apksigner verify", code == 0, "" if code == 0 else out[-600:])
        check("Not signed with the Android debug certificate", "CN=Android Debug" not in out)
        if args.cert_sha256:
            found = re.findall(r"certificate SHA-256 digest:\s*([0-9a-fA-F]+)", out)
            check("Signed by the production key (updates install over the previous build)",
                  found and all(f.lower() == args.cert_sha256.strip().lower() for f in found),
                  f"found {', '.join(found) or 'none'}")
        notes.extend(l.strip() for l in out.splitlines()
                     if re.search(r"certificate DN|certificate SHA-256|^Verified using", l) and "false" not in l)
    else:
        check("APK is unsigned, as expected without a release key", code != 0)
        notes.append("**The APK is NOT signed** and cannot be installed until it is signed.")
    return finish(args, results, notes)


def finish(args, results, notes):
    lines = [f"### APK verification: {args.apk.name}", ""] + [f"- {n}" for n in notes] + [""]
    lines += ["| Check | Result | Detail |", "|---|---|---|"]
    lines += [f"| {l} | {'PASS' if ok else 'FAIL'} | {d.replace(chr(10), ' ').replace('|', '/')} |"
              for l, ok, d in results]
    text = "\n".join(lines) + "\n"
    print(text)
    if args.report:
        args.report.write_text(text)
    failed = [l for l, ok, _ in results if not ok]
    # Also publish as an annotation so the result is visible on the run page without opening logs.
    level = "error" if failed else "notice"
    body = "\n".join(notes + [f"{'PASS' if ok else 'FAIL'} {l}" + (f" [{d}]" if d else "") for l, ok, d in results])
    body = body.replace("%", "%25").replace("\r", "").replace("\n", "%0A")
    print(f"::{level} title=APK verification ({args.apk.name})::{body}")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
