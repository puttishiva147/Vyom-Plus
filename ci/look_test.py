# Switches the new screens on, photographs them, and reports crashes.
import subprocess, time, re, base64, io
exec(open("ci/clone_test.py").read().split("def mp_log")[0])
from PIL import Image

SHOTS = []
def snap(name):
    subprocess.run("adb exec-out screencap -p > /tmp/s.png", shell=True, timeout=60)
    SHOTS.append(Image.open("/tmp/s.png").convert("RGB").resize((324, 720)))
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
    def adb(*a): return sh(["shell"] + list(a), 60) or ""
    def logs(): return sh(["logcat", "-d", "-s", "VyomWheel"], 60) or ""
    def top():
        m = re.search(r"(?:topResumedActivity|mResumedActivity)[^\n]*? u\d+ (\S+)", adb("dumpsys", "activity", "activities"))
        return m.group(1).split("/")[0].split(".")[-1] + "/" + m.group(1).split(".")[-1] if m else "?"
    def tapxy(p): adb("input", "tap", str(p[0]), str(p[1]))
    G = {}
    def geom():
        m = re.findall(r"geom front=(\d+),(\d+) next=(\d+),(\d+) tabs=(\S+)", logs())
        if m:
            g = m[-1]
            G["front"] = (int(g[0]), int(g[1])); G["next"] = (int(g[2]), int(g[3]))
            G["tabs"] = [tuple(map(int, t.split(","))) for t in g[4].split(";")]
    def opened():
        sh(["logcat", "-c"]); adb("input", "swipe", "1076", "1200", "700", "1200", "300"); time.sleep(2); geom()
    def fronts(): return re.findall(r"front section=(\d) index=(\d+)", logs())
    sh(["emu", "sms", "send", "5551234", "Are we still meeting at seven tonight?"]); time.sleep(12)
    home(); opened(); log("geom: " + str(G)); snap("navigate")
    tapxy(G["tabs"][2]); time.sleep(2); geom(); snap("apps")
    tapxy(G["next"]); time.sleep(2); sh(["logcat", "-c"]); tapxy(G["front"]); time.sleep(3)
    log("run: " + str(re.findall(r"run section=\d index=\d+ key=(\w+)", logs())))
    def pull(x): home(); adb("input", "swipe", x, "15", x, "800", "400"); time.sleep(3)
    pull("200"); snap("notifications"); adb("input", "keyevent", "4"); time.sleep(1.5)
    pull("850"); snap("controls")
    tapxy((990, 225)); time.sleep(2); snap("menu")
    lc = sh(["logcat", "-d", "-v", "brief"], 90).splitlines()
    bad = [l for l in lc if re.search(r"AndroidRuntime.*(FATAL|shiva|Exception)|FATAL EXCEPTION", l)]
    log("crash lines: " + str(len(bad)))
    for l in bad[:12]: log(l[:220])

try: run()
except Exception as e: log(f"harness error: {e!r}")
text = "\n".join(OUT)[:3900].replace("%", "%25").replace("\n", "%0A")
print(f"::notice title=log::{text}", flush=True)
sheet = Image.new("RGB", (324 * len(SHOTS) + 6 * len(SHOTS), 720), (255, 0, 255))
for i, s in enumerate(SHOTS): sheet.paste(s, (i * 330, 0))
for q in (60, 50, 40, 30, 22, 16, 12):
    b = io.BytesIO(); sheet.save(b, "JPEG", quality=q); data = base64.b64encode(b.getvalue()).decode()
    if len(data) <= 26000: break
for i in range((len(data) + 3999) // 4000):
    print(f"::notice title=shot {i:02d}::{data[i*4000:(i+1)*4000]}", flush=True)
