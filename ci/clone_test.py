# Drives the real clone flow on an emulator: old build, new build, clone, open, reboot.
import re, subprocess, time, sys, html

PKG = "com.shiva.vyomplus"
OUT = []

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

def diagnose(tag):
    u = clone_user() or "10"
    log(f"--- {tag}: why not ready ---")
    for who in ("0", u):
        q = sh(["shell", "cmd", "package", "query-activities", "--brief", "--user", who, "-a", PKG + ".CLONE_AGENT", "-c", "android.intent.category.DEFAULT"])
        log(f"agent for user {who}: " + " ".join(q.split())[:250])
    d = sh(["shell", "dumpsys", "package", PKG], 90)
    for m in re.finditer(r"User \d+:.*(?:\n {6}.*)*", d):
        block = m.group(0)
        log(block.splitlines()[0].strip()[:200])
        c = re.search(r"(disabledComponents|enabledComponents):(\s+\S+)+", block)
        if c: log("  " + " ".join(block[c.start():].split())[:300])
    x = sh(["shell", "dumpsys", "package"], 120)
    i = x.find("CLONE_AGENT", x.find("Cross-Profile") if "Cross-Profile" in x else 0)
    log("cross-profile filter present: " + str("CrossProfileIntentFilter" in x and i >= 0))
    for m in list(re.finditer(r".*CLONE_AGENT.*", x))[:6]: log("pm: " + m.group(0).strip()[:200])
    dp = sh(["shell", "dumpsys", "device_policy"], 90)
    for l in dp.splitlines():
        if re.search(r"Profile Owner|admin=ComponentInfo\{com\.shiva|mUserSetupComplete|mUserProvisioningState|mUserRestrictions|profile-owner", l, re.I): log("dp: " + l.strip()[:200])
    lc = sh(["logcat", "-d", "-v", "brief"], 90).splitlines()
    hits = [l for l in lc if re.search(r"shiva\.vyomplus|AndroidRuntime|CrossProfile", l) and re.search(r"Exception|E/|denied|not allowed|PROVISIONING|Clone|crash", l, re.I)]
    for l in hits[-15:]: log(re.sub(r"\(\s*\d+\)", "", l)[:220])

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
    return f"package:{pkg}\n" in sh(["shell", "pm", "list", "packages", "--user", uid])

def clone_app(label, pkg):
    if not open_cloning(): return False
    if not tap(r"^Search apps$"): log("no search box: " + screen()); return False
    sh(["shell", "input", "text", label]); time.sleep(2); sh(["shell", "input", "keyevent", "4"]); time.sleep(2)
    if not tap(r"^Clone$", scroll=False): log(f"no Clone button for {label}: " + screen()); return False
    uid = clone_user()
    for i in range(20):
        time.sleep(3)
        if cloned(uid, pkg): log(f"RESULT {label}: installed in profile {uid}"); tap(r"^OK$", tries=1, scroll=False); return True
        s = screen()
        if re.search(r"did not work|refused|does not allow|cannot be cloned|not reachable", s, re.I): break
        tap(r"^(Continue|Install|OK)$", tries=1, scroll=False)
    log(f"RESULT {label}: NOT cloned :: " + screen()); return False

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
    install("old.apk"); ok = provision("OLD BUILD"); mp_log("OLD BUILD")
    sh(["shell", "input", "keyevent", "3"]); cleanup()
    install("new.apk"); ok = provision("NEW BUILD"); mp_log("NEW BUILD")
    if not ok: return
    time.sleep(10)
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
for i in range(0, min(len(text), 27000), 3000):
    part = text[i:i+3000].replace("%", "%25").replace("\r", "").replace("\n", "%0A")
    print(f"::notice title={sys.argv[1]} part {i//3000}::{part}", flush=True)
