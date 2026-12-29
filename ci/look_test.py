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
    for y in (1500, 1300, 1650):
        if find(r"^Settings$"): break
        sh(["shell", "input", "swipe", "980", str(y), "980", str(y), "1200"]); time.sleep(2.5)
    tap(r"^Settings$", scroll=False)
    log("navigation entry: " + str(tap(r"^Navigation and gestures", tries=6)))
    for label in (r"^Tide around the notch", r"^Floating assistive orb"):
        f = find(label)
        if f: sh(["shell", "input", "tap", "960", str(f[2])]); time.sleep(3); log("switched " + label)
        else: log("not found " + label + " :: " + screen())
    sh(["shell", "dumpsys", "battery", "set", "ac", "1"]); sh(["shell", "dumpsys", "battery", "set", "level", "65"])
    sh(["shell", "input", "keyevent", "3"]); time.sleep(8); snap("rim while charging")
    sh(["shell", "cmd", "notification", "post", "-t", "'Riya'", "t1", "'Are we meeting at seven?'"]); time.sleep(1.2); snap("news pouring")
    time.sleep(5)
    notch = re.search(r"boundingRectTop|DisplayCutout\{insets=Rect\(0, (\d+)", sh(["shell", "dumpsys", "window", "displays"], 90))
    y = int(notch.group(1)) + 15 if notch and notch.group(1) else 140
    log(f"touching below the notch at y={y}")
    sh(["shell", "input", "tap", "540", str(y)]); time.sleep(2.5); snap("panel open")
    sh(["shell", "input", "swipe", "540", "700", "540", "150", "200"]); time.sleep(2)
    sh(["shell", "input", "tap", "1010", "1150"]); time.sleep(2.5); snap("orb menu")
    sh(["shell", "input", "tap", "60", "2000"]); time.sleep(1.5)
    sh(["shell", "am", "start", "-W", "-n", f"{PKG}/.ConnectActivity"]); time.sleep(5)
    tap(r"^TV$", tries=2, scroll=False); snap("tv connect")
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
