#!/usr/bin/env python3
"""CORE-16: force-stop mid-ring on a real BrowserStack phone (Appium; the Espresso test can't, it runs in the app).

Starts the app's own "Test alarm in 1 minute", locks the phone, waits for the mission ("to shut me up"),
force-stops Sunrex (`terminateApp` = am force-stop), opens it again and passes if the ring comes back or the
force-closed banner shows. Env: BROWSERSTACK_USERNAME / BROWSERSTACK_ACCESS_KEY, DEVICE ("Vivo V30-14.0"),
APP_URL (bs:// of the debug app uploaded to /app-automate/upload). Trial guard as in espresso.py.
"""
import os, re, sys, time

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import realphone_rows  # noqa: E402
from appium import webdriver
from appium.options.android import UiAutomator2Options

PKG = "spry.sunrex"
# HUB / WAIT_SCALE: CORE-25 rehearses this script against the local fake hub, with short waits.
HUB = os.environ.get("HUB", "https://hub.browserstack.com/wd/hub")
SCALE = float(os.environ.get("WAIT_SCALE", "1"))
CHECK = "force-stop mid-ring (Appium)"
LIMIT = re.compile(r"minute|trial|quota|plan limit|parallel limit|exceeded", re.I)


def summary(line):
    print(line)
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as f:
            f.write(line + "\n")


def has(d, text):
    return text in d.page_source


def nap(secs):
    time.sleep(secs * SCALE)


def wait(d, text, secs):
    end = time.time() + secs * SCALE
    while time.time() < end:
        if has(d, text):
            return True
        nap(3)
    return False


def main():
    name, ver = os.environ["DEVICE"].rsplit("-", 1)
    o = UiAutomator2Options()
    o.set_capability("platformName", "android")
    o.set_capability("appium:app", os.environ["APP_URL"])
    o.set_capability("appium:autoGrantPermissions", True)
    o.set_capability("bstack:options", {
        "userName": os.environ["BROWSERSTACK_USERNAME"], "accessKey": os.environ["BROWSERSTACK_ACCESS_KEY"],
        "deviceName": name, "osVersion": ver, "appiumVersion": "2.19.0", "projectName": "Sunrex",
        "buildName": "force-stop mid-ring", "sessionName": "force-stop mid-ring",
    })
    try:
        d = webdriver.Remote(HUB, options=o)
    except Exception as e:  # noqa: BLE001
        if LIMIT.search(str(e)):
            summary(f"**BROWSERSTACK LIMIT HIT**: {str(e)[:300]}\nLeft untested: force-stop mid-ring.")
            open("browserstack-limit-hit", "w").write(str(e)[:300])
            realphone_rows.add("BrowserStack", name, ver, CHECK, "BROWSERSTACK LIMIT HIT", detail=str(e))
            sys.exit(3)
        raise
    ok, recorded = False, False
    try:
        for p in ("USE_FULL_SCREEN_INTENT", "SYSTEM_ALERT_WINDOW", "SCHEDULE_EXACT_ALARM"):
            try:
                d.execute_script("mobile: shell", {"command": "appops", "args": ["set", PKG, p, "allow"]})
            except Exception:  # noqa: BLE001 - BrowserStack may not allow shell; the user flow still works
                pass
        if wait(d, "Skip setup", 10):
            d.find_element("xpath", '//*[@text="Skip setup"]').click()
        d.find_element("xpath", '//*[@text="Test alarm in 1 minute"]').click()
        nap(2)
        d.lock()
        rang = wait(d, "to shut me up", 150)
        summary(f"- rang, mission shown: {rang}")
        d.terminate_app(PKG)  # UiAutomator2: am force-stop
        summary(f"- force-stopped mid-ring; app state now {d.query_app_state(PKG)}")
        nap(5)
        d.activate_app(PKG)
        back = wait(d, "to shut me up", 60)
        banner = has(d, "force-closed Sunrex")
        summary(f"- after reopening: ring back {back}, force-closed banner {banner}")
        ok = rang and (back or banner)
        realphone_rows.add("BrowserStack", name, ver, CHECK, "pass" if ok else "fail",
                           f"https://app-automate.browserstack.com/dashboard/v2/sessions/{d.session_id}",
                           detail=f"rang {rang}, ring back {back}, banner {banner}")
        recorded = True
    finally:
        if not recorded:  # a script error mid-way still leaves a row in the report
            realphone_rows.add("BrowserStack", name, ver, CHECK, "error", detail=repr(sys.exc_info()[1]))
        d.execute_script('browserstack_executor: {"action": "setSessionStatus", "arguments": {"status": "%s"}}'
                         % ("passed" if ok else "failed"))
        summary(f"- session: https://app-automate.browserstack.com/dashboard/v2/sessions/{d.session_id}")
        d.quit()
    summary(f"Force-stop mid-ring: **{'PASS' if ok else 'FAIL'}**")
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
