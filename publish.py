"""Publish already built, versioned assets from the current main commit."""
from pathlib import Path
import hashlib, json, os, re, subprocess, sys, zipfile

NAME = "JieTune-App"
NOTES = "洁律 Android 管理端。Android 12+ 使用 JieTune.apk，Android 8–11 使用 JieTune-legacy.apk。"
root = Path(__file__).resolve().parent
os.chdir(root)
repo = "RuSheng920/" + NAME
tag = "v" + Path("VERSION").read_text(encoding="utf-8").strip()
if not re.fullmatch(r"v[0-9]+\.[0-9]+(?:\.[0-9]+)?", tag):
    sys.exit("Expected a stable VERSION such as 1.1")
dist = Path("dist")
dist.mkdir(exist_ok=True)

def output(*cmd):
    return subprocess.check_output(cmd, encoding="utf-8").strip()

def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

files = [dist/"JieTune.apk",dist/"JieTune-legacy.apk"]
if "--publish" in sys.argv:
    # Build before each publication to avoid reusing stale APKs.
    subprocess.run(["pwsh","-NoProfile","-File","build.ps1"] + (["-Offline"] if "--offline" in sys.argv else []),check=True)

manifest = dist / "manifest.json"
manifest.write_text(json.dumps({"version":tag, "files":{p.name:digest(p) for p in files}}, indent=2)+"\n", encoding="utf-8")
if "--publish" not in sys.argv:
    print(manifest)
    sys.exit(0)
commit = output("git","rev-parse","HEAD")
if output("git","status","--porcelain") or output("gh","api","repos/"+repo+"/commits/main","--jq",".sha") != commit:
    sys.exit("Commit changes and push main before publishing")
subprocess.run(["gh","release","create",tag,"-R",repo,"--target",commit,"--title",NAME+" "+tag,
                "--notes", NOTES, *map(str,files),str(manifest)],check=True)
# The module owns release numbering and deduplication.
if "--bootstrap" not in sys.argv:
    trigger = subprocess.run(["gh","workflow","run","release.yml","-R","RuSheng920/JieTune","--ref","main"])
    if trigger.returncode:
        module = root.parent / "JieTune"
        if not (module / "release.py").is_file():
            sys.exit("Component published. Run release.py in a clean JieTune main checkout.")
        subprocess.run([sys.executable,"release.py"],cwd=module,check=True)
