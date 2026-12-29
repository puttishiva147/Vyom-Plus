# Switches the new screens on, photographs them, and reports crashes.
import subprocess, time, re, base64, io
exec(open("ci/clone_test.py").read().split("def mp_log")[0])
from PIL import Image

SHOTS = []
def snap(name):
    subprocess.run("adb exec-out screencap -p > /tmp/s.png", shell=True, timeout=60)
    SHOTS.append(Image.open("/tmp/s.png").convert("RGB").resize((216, 480)))
    log(f"shot {len(SHOTS)}: {name}")

def home():
    sh(["shell", "am", "start", "-W", "-n", f"{PKG}/.launcher.HomeActivity"]); time.sleep(5)

def run():
    sh(["wait-for-device"]); time.sleep(20)
    sh(["install", "-r", "-g", "new.apk"], 180)
    sh(["shell", "cmd", "overlay", "enable-exclusive", "--category", "com.android.internal.display.cutout.emulation.tall"])
    sh(["shell", "cmd", "package", "set-home-activity", f"{PKG}/.launcher.HomeActivity"])
    sh(["shell", "cmd", "notification", "allow_listener", f"{PKG}/{PKG}.launcher.NotifListener"])
    sh(["shell", "settings", "put", "secure", "enabled_accessibility_services", f"{PKG}/{PKG}.launcher.VyomPlusA11y"])
    sh(["shell", "settings", "put", "secure", "accessibility_enabled", "1"])
    time.sleep(5); sh(["logcat", "-c"]); home(); time.sleep(5)
    def settings():
        home()
        for y in (1500, 1300, 1650):
            if find(r"^Settings$"): break
            sh(["shell", "input", "swipe", "980", str(y), "980", str(y), "1200"]); time.sleep(2.5)
        tap(r"^Settings$", scroll=False); time.sleep(3)
    settings(); snap("settings")
    log("about: " + str(tap(r"^About Vyom", tries=12))); time.sleep(3.5); snap("about")
    sh(["shell", "input", "keyevent", "4"]); time.sleep(2)
    log("effects: " + str(tap(r"^Animations and effects", tries=12))); time.sleep(2)
    f = find(r"^Animations$")
    if f: sh(["shell", "input", "tap", "940", str(f[2])]); time.sleep(1.5); sh(["shell", "input", "tap", "940", str(f[2])]); time.sleep(1.5)
    snap("effects")
    home(); sh(["shell", "input", "tap", "540", "2200"]); time.sleep(3); snap("library")
    home(); log("clock tile: " + str(tap(r"^Clock$", tries=1, scroll=False))); time.sleep(4); snap("app launched")
    home(); snap("home after return")
    lc = sh(["logcat", "-d", "-v", "brief"], 90).splitlines()
    bad = [l for l in lc if re.search(r"AndroidRuntime.*(FATAL|shiva|Exception)|FATAL EXCEPTION", l)]
    log("crash lines: " + str(len(bad)))
    for l in bad[:12]: log(l[:220])

try: run()
except Exception as e: log(f"harness error: {e!r}")
text = "\n".join(OUT)[:2800].replace("%", "%25").replace("\n", "%0A")
print(f"::notice title=log::{text}", flush=True)
sheet = Image.new("RGB", (216 * len(SHOTS) + 6 * len(SHOTS), 480), (255, 0, 255))
for i, s in enumerate(SHOTS): sheet.paste(s, (i * 222, 0))
for q in (60, 50, 40, 30, 22):
    b = io.BytesIO(); sheet.save(b, "JPEG", quality=q); data = base64.b64encode(b.getvalue()).decode()
    if len(data) <= 36000: break
for i in range((len(data) + 3999) // 4000):
    print(f"::notice title=shot {i:02d}::{data[i*4000:(i+1)*4000]}", flush=True)
