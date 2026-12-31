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
    home(); opened(); log("geom: " + str(G)); snap("navigate")
    x = str(G["front"][0]); y = G["front"][1]
    adb("input", "swipe", x, str(y + 130), x, str(y - 130), "600"); time.sleep(2); log("slow turn up -> " + str(fronts()[-1:])); snap("turned")
    adb("input", "swipe", x, str(y - 200), x, str(y + 250), "90"); time.sleep(3); log("flick down -> " + str(fronts()[-1:]))
    for i, name in ((1, "tools"), (2, "apps"), (3, "notes")):
        tapxy(G["tabs"][i]); time.sleep(2); geom(); log(name + " tab -> " + str(fronts()[-1:])); snap(name)
    adb("input", "swipe", str(G["front"][0] - 200), str(y), str(G["front"][0] + 150), str(y), "300"); time.sleep(2); log("sideways -> " + str(fronts()[-1:]))
    adb("input", "keyevent", "4"); time.sleep(1.5); log("after back, top=" + top())
    def act(sec, idx, label):
        home(); opened()
        if not G: return log(label + ": wheel did not open")
        tapxy(G["tabs"][sec]); time.sleep(1.2); geom()
        for i in range(idx): tapxy(G["next"]); time.sleep(.9)
        sh(["logcat", "-c"]); tapxy(G["front"]); time.sleep(3.5)
        ran = re.findall(r"run section=\d index=\d+ key=(\w+)", logs())
        extra = ""
        if label in ("alerts", "controls", "power"):
            extra = " focus=" + " ".join(re.findall(r"mCurrentFocus=Window\{\S+ \S+ ([^}]*)", adb("dumpsys", "window")))[-60:]
        log(f"{label}: ran={ran} top={top()}{extra}")
        adb("cmd", "statusbar", "collapse"); adb("input", "keyevent", "4"); time.sleep(.8)
    # Back: from Settings it should return home.
    home(); adb("am", "start", "-a", "android.settings.SETTINGS"); time.sleep(3); opened(); tapxy(G["tabs"][0]); time.sleep(1.5); geom(); sh(["logcat", "-c"]); tapxy(G["front"]); time.sleep(3); log("back from settings: top=" + top())
    for idx, label in enumerate(["home", "recents", "controls", "alerts"]): act(0, idx + 1, label)
    for idx, label in enumerate(["capture", "lock-skip", "torch", "power", "camera", "tv", "space"]):
        if idx != 1: act(1, idx, label)
    for idx in range(3): act(2, idx, "app" + str(idx))
    act(3, 1, "newnote"); 
    home(); opened(); tapxy(G["tabs"][3]); time.sleep(1.2); geom(); tapxy(G["next"]); time.sleep(1); tapxy(G["front"]); time.sleep(3)
    adb("input", "text", "Milk%sand%sbread"); time.sleep(1); log("save note: " + str(tap(r"^Save note"))); time.sleep(2)
    log("note listed: " + str(bool(find(r"Milk and bread"))))
    home(); opened(); tapxy(G["tabs"][3]); time.sleep(1.2); geom()
    for i in range(2): tapxy(G["next"]); time.sleep(.9)
    tapxy(G["front"]); time.sleep(3); log("record: " + str(tap(r"Record"))); time.sleep(4); log("stop: " + str(tap(r"Stop and save"))); time.sleep(2)
    log("voice listed: " + str(bool(find(r"Voice note$")))); snap("voice")
    act(1, 1, "lock")
    log("locked: " + str("mWakefulness=Asleep" in adb("dumpsys", "power") or "mWakefulness=Dozing" in adb("dumpsys", "power")))
    lc = sh(["logcat", "-d", "-v", "brief"], 90).splitlines()
    bad = [l for l in lc if re.search(r"AndroidRuntime.*(FATAL|shiva|Exception)|FATAL EXCEPTION", l)]
    log("crash lines: " + str(len(bad)))
    for l in bad[:12]: log(l[:220])

try: run()
except Exception as e: log(f"harness error: {e!r}")
text = "\n".join(OUT)[:3900].replace("%", "%25").replace("\n", "%0A")
print(f"::notice title=log::{text}", flush=True)
sheet = Image.new("RGB", (270 * len(SHOTS) + 6 * len(SHOTS), 600), (255, 0, 255))
for i, s in enumerate(SHOTS): sheet.paste(s, (i * 276, 0))
for q in (60, 50, 40, 30, 22, 16, 12):
    b = io.BytesIO(); sheet.save(b, "JPEG", quality=q); data = base64.b64encode(b.getvalue()).decode()
    if len(data) <= 22000: break
for i in range((len(data) + 3999) // 4000):
    print(f"::notice title=shot {i:02d}::{data[i*4000:(i+1)*4000]}", flush=True)
