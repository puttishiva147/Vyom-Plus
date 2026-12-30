# Switches the new screens on, photographs them, and reports crashes.
import subprocess, time, re, base64, io
exec(open("ci/clone_test.py").read().split("def mp_log")[0])
from PIL import Image

SHOTS = []
def snap(name):
    subprocess.run("adb exec-out screencap -p > /tmp/s.png", shell=True, timeout=60)
    SHOTS.append(Image.open("/tmp/s.png").convert("RGB").resize((270, 600)))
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
    log("nav: " + str(tap(r"^Navigation and gestures", tries=10)))
    f = find(r"^Swipe from an edge")
    if f: sh(["shell", "input", "tap", "960", str(f[2])]); time.sleep(4)
    log("sidebar on: " + str(bool(find(r"^Buttons in the sidebar|^Right$"))))
    f = find(r"^Tide around the notch")
    if f: sh(["shell", "input", "tap", "960", str(f[2])]); time.sleep(3)
    home(); time.sleep(3)
    sh(["emu", "sms", "send", "5551234", "Are we still meeting at seven tonight? Please bring the documents with you."]); time.sleep(3.5); snap("message card")
    time.sleep(10)
    sh(["shell", "input", "swipe", "1076", "1200", "700", "1200", "300"]); time.sleep(2.5); snap("sidebar")
    sh(["shell", "input", "tap", "300", "1200"]); time.sleep(2)
    sh(["shell", "input", "swipe", "200", "15", "200", "800", "400"]); time.sleep(3); snap("left pull")
    home()
    sh(["shell", "input", "swipe", "850", "15", "850", "800", "400"]); time.sleep(3); snap("right pull")
    sh(["shell", "input", "tap", "985", "250"]); time.sleep(3); snap("editor")
    sh(["shell", "input", "swipe", "540", "1900", "540", "700", "500"]); time.sleep(2); snap("editor scrolled")
    lc = sh(["logcat", "-d", "-v", "brief"], 90).splitlines()
    bad = [l for l in lc if re.search(r"AndroidRuntime.*(FATAL|shiva|Exception)|FATAL EXCEPTION", l)]
    log("crash lines: " + str(len(bad)))
    for l in bad[:12]: log(l[:220])

try: run()
except Exception as e: log(f"harness error: {e!r}")
text = "\n".join(OUT)[:2800].replace("%", "%25").replace("\n", "%0A")
print(f"::notice title=log::{text}", flush=True)
sheet = Image.new("RGB", (270 * len(SHOTS) + 6 * len(SHOTS), 600), (255, 0, 255))
for i, s in enumerate(SHOTS): sheet.paste(s, (i * 276, 0))
for q in (60, 50, 40, 30, 22, 16, 12):
    b = io.BytesIO(); sheet.save(b, "JPEG", quality=q); data = base64.b64encode(b.getvalue()).decode()
    if len(data) <= 36000: break
for i in range((len(data) + 3999) // 4000):
    print(f"::notice title=shot {i:02d}::{data[i*4000:(i+1)*4000]}", flush=True)
