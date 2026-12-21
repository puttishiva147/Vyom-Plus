from pathlib import Path
root = Path("src/Vyom-Plus/app/src/main/java")
for p in root.rglob("*.kt"):
    rel = p.relative_to(root)
    print("\\n===== SOURCE:", rel, "=====")
    if any(k in p.name.lower() for k in ("home", "panel", "service", "screen", "activity", "notif", "setting", "core", "lp")) or p.name == "Organizer.kt":
        lines = p.read_text(errors="replace").splitlines()
        print("\\n".join(f"{i+1}: {line}" for i,line in enumerate(lines)))
print("\\n===== APP LOCK REFERENCES =====")
for p in root.rglob("*.kt"):
    lines = p.read_text(errors="replace").splitlines()
    hits = [(i, line) for i, line in enumerate(lines) if any(term in line.lower() for term in ("app lock", "applock", "lockedapps", "lockpin", "biometricprompt"))]
    if hits:
        print("\\nFILE:", p.relative_to(root))
        for i, line in hits: print(f"{i+1}: {line}")
