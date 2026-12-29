# Drives the real clone flow on an emulator: old build, new build, clone, open, reboot.
import re, subprocess, time, sys, html

PKG = "com.shiva.vyomplus"
OUT = []
SHOTS = []

def sh(cmd, t=60):
    try:
        return subprocess.run(["adb"] + cmd, capture_output=True, text=True, timeout=t, errors="replace").stdout
    except subprocess.TimeoutExpired:
        return "(timeout)"

def log(s):
    print(s, flush=True); OUT.append(s)

def nodes():
    sh(["shell", "rm", "-f", "/sdcard/u.xml"])
    sh(["shell", "uiautomator", "dump", "/sdcard/u.xml"])
    x = sh(["shell", "cat", "/sdcard/u.xml"])
    out = []
    for m in re.finditer(r"<node [^>]*>", x):
        n = m.group(0)
        def a(k):
            v = re.search(r' %s="([^"]*)"' % k, n); return html.unescape(v.group(1)) if v else ""
        b = list(map(int, re.findall(r"\d+", a("bounds"))))
        if len(b) == 4:
            out.append((a("text") or a("content-desc"), (b[0]+b[2])//2, (b[1]+b[3])//2, a("enabled") == "true"))
    return out

def texts():
    return [n[0] for n in nodes() if n[0]]

def screen():
    return " | ".join(texts())[:400]

def find(rx):
    for t, x, y, e in nodes():
        if e and re.search(rx, t, re.I):
            return (t, x, y)

def tap(rx, tries=4, scroll=True):
    for i in range(tries):
        f = find(rx)
        if f:
            sh(["shell", "input", "tap", str(f[1]), str(f[2])]); time.sleep(2.5); return f[0]
        if scroll: sh(["shell", "input", "swipe", "540", "1700", "540", "900", "300"])
        time.sleep(1.5)

def top():
    m = re.findall(r"(?:topResumedActivity|mResumedActivity)[=:].*", sh(["shell", "dumpsys", "activity", "activities"]))
    return m[0].strip()[:160] if m else "?"

def users():
    return sh(["shell", "pm", "list", "users"])

def clone_user():
    for m in re.finditer(r"UserInfo\{(\d+):", users()):
        if m.group(1) != "0": return m.group(1)

def mp_log(tag):
    if "OLD" in tag and "OLD BUILD: RESULT failed" not in OUT: log("(old build log skipped)"); return
    lines = sh(["logcat", "-d", "-v", "brief"], 90).splitlines()
    keep = [l for l in lines if re.search(r"ManagedProvisioning|clouddpc", l) and
            re.search(r"allowOffline|Provisioning via|E/ManagedProvisioning|not allowed|Cannot delegate|Installing the device policy management role holder", l, re.I)]
    seen = []
    for l in keep:
        l = re.sub(r"\(\s*\d+\)", "", l)[:220]
        if l not in seen: seen.append(l)
    log(f"--- {tag}: provisioning log ---")
    for l in seen[:22]: log(l)

def both(cmd, t=90):
    r = subprocess.run(["adb"] + cmd, capture_output=True, text=True, timeout=t, errors="replace")
    return " ".join((r.stdout + " " + r.stderr).split())

def diagnose(tag):
    log(f"--- {tag}: why not ready ---")
    u = clone_user() or "10"
    A = PKG + ".CLONE_AGENT"; D = "android.intent.category.DEFAULT"
    log("root: " + both(["root"])); time.sleep(8); sh(["wait-for-device"])
    log("u" + u + " query: " + both(["shell", "cmd", "package", "query-activities", "--user", u, "-a", A, "-c", D])[:400])
    log("u0 query: " + both(["shell", "cmd", "package", "query-activities", "--user", "0", "-a", A, "-c", D])[:300])
    x = both(["shell", "abx2xml /data/system/users/0/package-restrictions.xml /data/local/tmp/r.xml; cat /data/local/tmp/r.xml"])
    k = x.find("crossProfile-intent-filters")
    log("stored in user 0: " + (x[k:k+200] if k >= 0 else "no cross-profile section"))
    for m in re.finditer(r"<item [^>]*targetUserId[^>]*>.{0,260}", x):
        if "shiva" in m.group(0): log("our filter: " + m.group(0)[:420]); break
    else: log("our filter is NOT stored; filters: " + str(len(re.findall("targetUserId", x))))
    log("user state: " + both(["shell", "dumpsys user | grep -E -A6 'UserInfo\\{" + u + ":' | head -20"])[:500])
    log("forward dial from profile: " + both(["shell", "cmd", "package", "query-activities", "--brief", "--user", u, "-a", "android.intent.action.DIAL"])[:200])
    log("am start from user 0: " + both(["shell", "am", "start", "-W", "--user", "0", "-a", A, "-c", D])[:250])
    time.sleep(3); log("top: " + top()); sh(["shell", "input", "keyevent", "4"])

def peek(label):
    log("  dump says: " + both(["shell", "uiautomator", "dump", "/sdcard/u.xml"])[:200])
    w = sh(["shell", "dumpsys", "window", "windows"], 90)
    log("  windows: " + " / ".join(re.findall(r"Window #\d+ Window\{[^}]*(?:shiva|permission|packageinstaller|resolver)[^}]*\}", w))[:600])
    subprocess.run("adb exec-out screencap -p > /tmp/s.png", shell=True, timeout=60)
    try:
        from PIL import Image
        import base64, io
        im = Image.open("/tmp/s.png").convert("RGB"); im.thumbnail((240, 540)); b = io.BytesIO(); im.save(b, "JPEG", quality=35)
        SHOTS.append(base64.b64encode(b.getvalue()).decode())
    except Exception as e:
        log(f"  no screenshot: {e!r}")

def s_visible():
    return bool(texts())

def press_continue():
    # uiautomator cannot read a window of the other profile, so the dialog's frame is used to press its right button.
    w = sh(["shell", "dumpsys", "window", "windows"], 90)
    boxes = []; installer = "packageinstaller" in top()
    for block in re.split(r"\n  (?=Window #)", w):
        if "u10 " in block.split("\n")[0] or "u11 " in block.split("\n")[0]:
            m = re.search(r"\bframe=\[(\d+),(\d+)\]\[(\d+),(\d+)\]", block)
            if m: boxes.append(tuple(map(int, m.groups())))
    if not boxes: log("  no dialog frame"); return
    l, t, r, b = (max if installer else min)(boxes, key=lambda z: (z[2]-z[0]) * (z[3]-z[1]))
    log(f"  pressing the dialog's right button, frame {(l, t, r, b)}")
    sh(["shell", "input", "tap", str(r - 170), str(b - 130)]); time.sleep(3)

def open_cloning():
    sh(["shell", "am", "force-stop", PKG])
    sh(["shell", "am", "start", "-W", "-n", f"{PKG}/.launcher.HomeActivity"]); time.sleep(10)
    for y in (1500, 1300, 1150, 1650, 800):
        if find(r"^Settings$"): break
        sh(["shell", "input", "swipe", "980", str(y), "980", str(y), "1200"]); time.sleep(2.5)
    if not tap(r"^Settings$", scroll=False): log("could not open Vyom+ settings: " + screen()); return False
    if not tap(r"^App cloning", tries=6): log("no App cloning entry: " + screen()); return False
    return True

def provision(tag):
    sh(["logcat", "-c"])
    if not open_cloning(): return False
    if not tap(r"^Set up now$"): log(f"{tag}: no Set up button: " + screen()); return False
    start = time.time(); last = ""; began = False
    def is_ready():
        if not open_cloning(): return False
        s = screen()
        ok = "Clone space is ready" in s
        log(f"{tag}: after setup, App cloning page says: {s[:200]}")
        if not ok: diagnose(tag)
        log(f"{tag}: RESULT {'ready' if ok else 'NOT ready'}; users: " + " ".join(re.findall(r"UserInfo\{[^}]*\}[^\n]*", users())))
        return ok
    while time.time() - start < 300:
        time.sleep(4)
        s = screen()
        if s != last: log(f"{tag} [{int(time.time()-start)}s] {top().split(' u')[-1][:70]} :: {s[:240]}"); last = s
        if re.search(r"Clone space is ready", s): log(f"{tag}: RESULT ready, users: " + " ".join(re.findall(r"\{.*?\}", users()))); return True
        if re.search(r"managedprovisioning|clouddpc|auth\.managed", top()): began = True
        elif began and PKG in top():
            time.sleep(20); return is_ready()
        if re.search(r"went wrong|IT admin\b.*(help|questions)|questions.*IT admin|help.*IT admin|Can.t (set up|add)|stopped the setup", s, re.I) and not re.search(r"Accept", s):
            log(f"{tag}: RESULT failed"); return False
        if re.search(r"Android finished the setup", s): tap(r"^Check again$")
        elif not tap(r"^(Accept & continue|Accept and continue|Accept|Agree|I agree|Next|Continue|Got it|Done|OK|Turn on|Start|Skip)$", tries=1, scroll=False):
            if re.search(r"admin|monitor|work profile", s, re.I) and not re.search(r"Set up now", s):
                sh(["shell", "input", "swipe", "540", "1800", "540", "600", "300"])
    log(f"{tag}: RESULT timed out: " + screen()); return False

def cloned(uid, pkg):
    r = subprocess.run(["adb", "shell", "pm", "list", "packages", "--user", uid, pkg], capture_output=True, text=True, timeout=60)
    if r.stderr.strip() or "Exception" in r.stdout:
        # this shell may not look into the other profile; a running or installed data directory is asked for instead
        x = sh(["shell", "dumpsys", "package", pkg], 90)
        return bool(re.search(rf"User {uid}:[^\n]*installed=true", x))
    return f"package:{pkg}" in r.stdout.split()

def clone_app(label, pkg):
    if not open_cloning(): return False
    if not tap(r"^Search apps$"): log("no search box: " + screen()); return False
    sh(["shell", "input", "text", label]); time.sleep(2); sh(["shell", "input", "keyevent", "4"]); time.sleep(2)
    if not tap(r"^Clone$", scroll=False): log(f"no Clone button for {label}: " + screen()); return False
    uid = clone_user(); last = ""; installer_seen = False; allowed = False; confirmed = 0
    for i in range(30):
        time.sleep(3)
        now = top().split(" u")[-1][:110] + " :: " + screen()[:200]
        if now != last: log(f"  clone step {i}: {now}"); last = now
        if i == 2: peek(label)
        if "packageinstaller" in top() and not installer_seen:
            installer_seen = True; time.sleep(3); peek(label + " installer")
        t = top()
        if "com.android.settings" in t and not allowed:
            allowed = True; time.sleep(3); peek(label + " permission screen")
            # stands for the person turning on "Allow from this source", then going back
            log("  allow switch: " + both(["shell", "appops", "set", "--user", uid, PKG, "REQUEST_INSTALL_PACKAGES", "allow"])[:150])
            time.sleep(2); sh(["shell", "input", "keyevent", "4"]); time.sleep(4); log("  clone step back from Settings: " + top().split(" u")[-1][:100])
            continue
        if "packageinstaller" in t and confirmed < 3:
            confirmed += 1
        if i >= 2 and not s_visible(): press_continue()
        if cloned(uid, pkg): log(f"RESULT {label}: installed in profile {uid}"); tap(r"^OK$", tries=1, scroll=False); return True
        s = screen()
        if re.search(r"did not work|refused|does not allow|cannot be cloned|not reachable", s, re.I): break
        tap(r"^(Continue|Install|OK)$", tries=1, scroll=False)
    log(f"RESULT {label}: NOT cloned :: " + screen())
    lc = sh(["logcat", "-d", "-v", "brief"], 90).splitlines()
    hits = [l for l in lc if re.search(r"CloneAgent|CLONE_AGENT|IntentForwarder|AndroidRuntime|PackageInstaller.*(shiva|fail)|shiva.*(Exception|denied|Denial|blocked)|Background activity|BAL_BLOCK", l, re.I)]
    for l in hits[-14:]: log(re.sub(r"\(\s*\d+\)", "", l)[:260])
    return False

def launch_clone_of(label, pkg):
    u = clone_user(); log(f"RESULT {label}: present in profile {u}: {cloned(u, pkg)}")

def launch_clone(label, pkg):
    uid = clone_user()
    sh(["shell", "am", "force-stop", "--user", "all", pkg])
    if not open_cloning(): return
    sh(["shell", "input", "keyevent", "4"]); time.sleep(2)
    if not tap(r"^Cloned applications", tries=5): log("no clones page: " + screen()); return
    if not tap(r"^Open$", tries=2, scroll=False): log("no Open button: " + screen()); return
    time.sleep(8)
    t = top(); procs = [l for l in sh(["shell", "ps", "-A", "-o", "USER,NAME"]).splitlines() if pkg in l]
    log(f"RESULT open clone of {label}: top={t} processes={procs}")

def open_original(pkg):
    sh(["shell", "monkey", "-p", pkg, "-c", "android.intent.category.LAUNCHER", "1"]); time.sleep(8)
    procs = [l.split()[0] for l in sh(["shell", "ps", "-A", "-o", "USER,NAME"]).splitlines() if l.strip().endswith(pkg)]
    log(f"RESULT original + clone processes (separate users means independent): {procs}")

def install(apk):
    log("install " + apk + ": " + sh(["install", "-r", "-g", apk], 180).strip()[-60:])
    sh(["shell", "cmd", "package", "set-home-activity", f"{PKG}/.launcher.HomeActivity"])

def cleanup():
    u = clone_user()
    if u: sh(["shell", "pm", "remove-user", u]); time.sleep(8)
    sh(["uninstall", PKG]); time.sleep(3)

def main(target):
    sh(["wait-for-device"]); time.sleep(20)
    log(f"== {target}: Android {sh(['shell','getprop','ro.build.version.release']).strip()} ==")
    log("Device Policy app: " + (sh(["shell", "pm", "list", "packages", "clouddpc"]).strip() or "absent"))
    sh(["shell", "settings", "put", "system", "screen_off_timeout", "1800000"])
    install("/tmp/fdroid.apk")
    install("new.apk"); ok = provision("NEW BUILD"); mp_log("NEW BUILD")
    if not ok: return
    time.sleep(10)
    if clone_app("Clock", "com.google.android.deskclock"): launch_clone_of("system app Clock", "com.google.android.deskclock")
    if clone_app("F-Droid", "org.fdroid.fdroid"):
        launch_clone("F-Droid", "org.fdroid.fdroid"); open_original("org.fdroid.fdroid")
        sh(["reboot"], 30); time.sleep(20); sh(["wait-for-device"], 300)
        for i in range(60):
            if sh(["shell", "getprop", "sys.boot_completed"]).strip() == "1": break
            time.sleep(5)
        time.sleep(30); sh(["shell", "wm", "dismiss-keyguard"])
        log(f"after reboot: clone user {clone_user()}, clone still installed: {cloned(clone_user() or '999', 'org.fdroid.fdroid')}")
        launch_clone("F-Droid (after reboot)", "org.fdroid.fdroid")

try:
    main(sys.argv[1])
except Exception as e:
    log(f"harness error: {e!r}")
text = "\n".join(OUT)
for i in range(0, min(len(text), 18000), 3000):
    part = text[i:i+3000].replace("%", "%25").replace("\r", "").replace("\n", "%0A")
    print(f"::notice title={sys.argv[1]} part {i//3000}::{part}", flush=True)
if SHOTS:
    b = SHOTS[-1]
    for i in range(min(3, (len(b) + 3999) // 4000)):
        print(f"::notice title={sys.argv[1]} shot {i}::{b[i*4000:(i+1)*4000]}", flush=True)
