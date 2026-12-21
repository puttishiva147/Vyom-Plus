from pathlib import Path
root = Path("src/Vyom-Plus/app/src/main/java")
for p in root.rglob("*.kt"):
    rel = p.relative_to(root)
    print("\\n===== SOURCE:", rel, "=====")
    if any(k in p.name.lower() for k in ("home", "panel", "service", "screen", "activity", "notif", "setting", "core", "lp")):
        lines = p.read_text(errors="replace").splitlines()
        print("\\n".join(f"{i+1}: {line}" for i,line in enumerate(lines[:260])))
