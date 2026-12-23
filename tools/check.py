"""Tests the app on a pretend phone with real taps: tabs, sessions, the notification, a restart, backup and restore."""
import json, os, random, re, subprocess, sys, time, urllib.request
import websocket

A, APK, KEY = "app.hourtimer", "app/build/outputs/apk/debug/app-debug.apk", "hour-timer-2"
os.makedirs("pictures", exist_ok=True)
ws = None


def adb(*a, ok=True):
    r = subprocess.run(["adb", *a], capture_output=True, text=True, timeout=180)
    if ok and r.returncode:
        sys.exit(f"FAILED adb {' '.join(a)}\n{r.stdout}\n{r.stderr}")
    return r.stdout + r.stderr


sh = lambda c, **k: adb("shell", c, **k)


def say(good, what):
    print(("OK: " if good else "FAILED: ") + what, flush=True)
    if not good:
        pic("failed")
        print(adb("logcat", "-d", "-t", "200", "*:W", ok=False))
        sys.exit(1)


def pic(name):
    time.sleep(1)
    with open(f"pictures/{name}.png", "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout)


def attach():
    """Connects to the page so its state can be read."""
    global ws
    for _ in range(40):
        try:
            pid = sh(f"pidof {A}", ok=False).strip()
            adb("forward", "tcp:9333", f"localabstract:webview_devtools_remote_{pid}")
            t = [p for p in json.load(urllib.request.urlopen("http://localhost:9333/json", timeout=5)) if "index.html" in p["url"]]
            ws = websocket.create_connection(t[0]["webSocketDebuggerUrl"], timeout=20, suppress_origin=True)
            if js("document.querySelectorAll('#nav button').length") == 3:
                return
        except (OSError, IndexError, KeyError, ValueError, websocket.WebSocketException):
            pass
        time.sleep(1)
    say(False, "the page opens")


def js(code):
    ws.send(json.dumps({"id": 1, "method": "Runtime.evaluate", "params": {"expression": code, "returnByValue": True}}))
    while True:
        m = json.loads(ws.recv())
        if m.get("id") == 1:
            return m["result"]["result"].get("value")


def tap(sel):
    js(f"document.querySelector({json.dumps(sel)}).scrollIntoView({{block:'nearest'}})")
    p = js(f"(()=>{{const r=document.querySelector({json.dumps(sel)}).getBoundingClientRect();return [(r.x+r.width/2)*devicePixelRatio,(r.y+r.height/2)*devicePixelRatio]}})()")
    sh(f"input tap {int(p[0])} {int(p[1])}")
    time.sleep(0.5)


title = lambda: js("document.querySelector('h1').textContent")
data = lambda: json.loads(js(f"HT.get('{KEY}')"))
notice = lambda: f"pkg={A}" in sh("dumpsys notification --noredact")


def launch():
    sh(f"am start -W -n {A}/.MainActivity")
    attach()


adb("install", APK)
sh(f"pm grant {A} android.permission.POST_NOTIFICATIONS")
launch()
d = data()
say(not (d["se"] or d["nm"] or d["sh"]), "a new app starts empty")
say(js("document.body.scrollWidth<=innerWidth"), "nothing spills off the side")
pic("1-timer")

for i in range(6):  # opening it from scratch
    sh(f"am force-stop {A}")
    launch()
    tap("[data-tab=history]")
    say(title() == "History", f"opens and responds, time {i + 1}")

want = {"timer": "Hour Timer", "unlogged": "Unlogged Hours", "history": "History"}
random.seed(1)
for i in range(40):
    t = random.choice(list(want))
    tap(f"[data-tab={t}]")
    if title() != want[t]:
        say(False, f"tab {t} on tap {i + 1}")
    if i % 8 == 7:  # leave the app and come back
        sh("input keyevent HOME"); time.sleep(1.5)
        sh(f"am start -W -n {A}/.MainActivity"); time.sleep(1)
say(True, "40 tab taps, leaving and coming back 5 times, never stuck")

tap("[data-tab=timer]")
tap(".nm input"); sh("input text KLM"); time.sleep(1.5); pic("2-keyboard")
tap("[data-tab=history]"); say(title() == "History", "a tab works while the keyboard is open")
sh("input keyevent BACK", ok=False); time.sleep(1); sh(f"am start -W -n {A}/.MainActivity"); time.sleep(1)
tap("[data-tab=timer]")
tap("[data-tg]"); say(data()["tm"][0]["run"] > 0, "a timer starts")
time.sleep(2); pic("3-running")
say(notice(), "the notification shows")
sh("input keyevent HOME"); sh("cmd statusbar expand-notifications"); pic("4-notification"); sh("cmd statusbar collapse")
launch()
tap("[data-stop]"); d = data()
say(title() == "Session" and not d["se"] and d["dr"], "Stop opens the session without saving it"); pic("5-session")
say(not notice(), "the notification goes away after Stop")
tap("#sav"); say(len(data()["se"]) == 1, "Save puts it in Unlogged Hours")
tap("[data-tab=unlogged]"); pic("6-unlogged"); tap("[data-ck]"); time.sleep(2)
tap("[data-tab=history]"); say(data()["se"][0]["d"] == 1, "the check mark moves it to History"); pic("7-history")
tap("[data-go=settings]"); say(js("!document.body.textContent.includes('For Testing')"), "no testing tools in the app"); tap("#back")

tap("[data-tab=timer]"); tap("[data-tg]"); began = data()["tm"][0]["st"]
time.sleep(2)
ws.close(); adb("reboot"); adb("wait-for-device")
while sh("getprop sys.boot_completed", ok=False).strip() != "1":
    time.sleep(2)
sh("input keyevent 82", ok=False)
for _ in range(60):
    if notice():
        break
    time.sleep(2)
say(notice(), "the notification comes back after a restart, before the app is opened")
launch(); say(data()["tm"][0]["st"] == began, "the timer kept its start time")
ws.close()

LOCAL = "com.android.localtransport/.LocalTransport"
sh("settings put secure backup_local_transport_parameters is_encrypted=true")
sh("bmgr enable true"); print(sh(f"bmgr transport {LOCAL}")); sh(f"bmgr init {LOCAL}", ok=False)
sh("input keyevent HOME"); time.sleep(2)
out = sh(f"bmgr backupnow {A}"); print(out)
say(re.search(rf"{A} with result: Success", out), "backup works")
adb("uninstall", A); adb("install", APK); time.sleep(4)
launch(); d = data()
say(len(d["se"]) == 1 and d["nm"][0]["n"] == "KLM" and d["tm"][0]["st"] == began, "everything came back after installing again")
time.sleep(2); pic("8-restored")
say("permissioncontroller" in sh("dumpsys activity activities | grep -i ResumedActivity"), "it asks about notifications once the page is open")
sh("input keyevent BACK"); time.sleep(1)
tap("[data-tab=history]"); say(title() == "History", "the page still works after that question")
say(js("document.querySelector('#top').getBoundingClientRect().top") > 10, "the top bar is clear of the status bar")
pic("9-after")
