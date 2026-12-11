"""Run guest-search Android QC with an isolated SaBai fixture on host port 19781."""

import argparse
import os
from pathlib import Path
import shutil
import subprocess
from urllib.request import urlopen
import json


PORT = "tcp:19781"
MARKER = "INSTRUMENTATION_STATUS: sabai_fixture_connection="
TEST_CLASS = "ph.sabai.marketplace.GuestOfferSearchUiTest"


def find_adb():
    if adb := shutil.which("adb"):
        return adb
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if not sdk and os.name == "nt":
        sdk = str(Path(os.environ["LOCALAPPDATA"]) / "Android" / "Sdk")
    if sdk:
        path = Path(sdk) / "platform-tools" / ("adb.exe" if os.name == "nt" else "adb")
        if path.is_file():
            return str(path)
    raise SystemExit("ADB not found. Set ANDROID_HOME or put adb on PATH.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial", help="Device serial or emulator name from adb devices")
    parser.add_argument("--skip-rotation", action="store_true", help="Keep a personal device's rotation settings")
    options = parser.parse_args()
    adb = [find_adb(), "-s", options.serial]
    root = Path(__file__).resolve().parents[1]

    with urlopen("http://127.0.0.1:19781/api/offers?q=bamboo", timeout=5) as response:
        fixture = json.load(response)
    if fixture["data"]["items"][0]["title"] != "Bamboo basket":
        raise SystemExit("Expected the isolated guest offer fixture on host port 19781.")

    def run_adb(*command):
        subprocess.run([*adb, *command], check=True)

    run_adb("reverse", PORT, PORT)
    run_adb("install", "-r", str(root / "app/build/outputs/apk/debug/app-debug.apk"))
    run_adb("install", "-r", str(root / "app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"))
    def run_tests(methods, *, restore_during_run=False):
        args = [
            "shell", "am", "instrument", "-w", "-r", "-e", "class",
            ",".join(f"{TEST_CLASS}#{method}" for method in methods),
            "ph.sabai.marketplace.test/androidx.test.runner.AndroidJUnitRunner",
        ]
        results = []
        with subprocess.Popen([*adb, *args], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True) as process:
            for raw in process.stdout:
                line = raw.rstrip()
                print(line, flush=True)
                results.append(line)
                if restore_during_run and line == MARKER + "online":
                    run_adb("reverse", PORT, PORT)
            process.wait()
        result = f"OK ({len(methods)} test{'s' if len(methods) > 1 else ''})"
        if process.returncode or result not in results:
            raise SystemExit("Guest offer QC did not pass.")

    # Use a separate process for the offline cold launch so no pooled socket survives the outage.
    run_adb("reverse", "--remove", PORT)
    try:
        run_tests(["offlineRetryKeepsTheQueryAndRecoversWhenTheConnectionReturns"], restore_during_run=True)
    finally:
        run_adb("reverse", PORT, PORT)

    online = [
        "guestSearchShowsMatchingOfferThenEmptyState",
        "validatesOverlongQueriesAndRecoversFromInvalidOrRejectedResponses",
    ]
    if not options.skip_rotation:
        online.append("restoresTheSubmittedQueryAfterRotation")
    run_tests(online)


if __name__ == "__main__":
    main()
