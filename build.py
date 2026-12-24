"""Build the Cloud Sea jar without Gradle.

The Java sources are compiled with javac against the libraries of an installed
NeoForge 21.1 for Minecraft 1.21.1.

Usage: python build.py <launcher folder> <output jar> [path to javac]
"""
import json
import os
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

NEOFORGE = "21.1.268"
ROOT = Path(__file__).resolve().parent
JAVA = ROOT / "src" / "main" / "java"
RESOURCES = ROOT / "src" / "main" / "resources"


def library_jars(install):
    """All jars NeoForge and Minecraft put on the classpath."""
    libs = install / "libraries"
    neo = libs / "net/neoforged/neoforge" / NEOFORGE
    jars = [neo / f"neoforge-{NEOFORGE}-client.jar",
            *sorted((libs / "net/minecraft/client").glob("1.21.1-*/client-*-srg.jar")),
            neo / f"neoforge-{NEOFORGE}-universal.jar"]
    for name in (f"neoforge-{NEOFORGE}", "1.21.1"):
        data = json.loads((install / "versions" / name / f"{name}.json").read_text(encoding="utf8"))
        for lib in data.get("libraries", []):
            path = lib.get("downloads", {}).get("artifact", {}).get("path")
            if path:
                jars.append(libs / path)
    return [jar for jar in dict.fromkeys(jars) if jar.exists()]


def main():
    if len(sys.argv) not in (3, 4):
        sys.exit(__doc__)
    install, out = Path(sys.argv[1]), Path(sys.argv[2])
    javac = sys.argv[3] if len(sys.argv) == 4 else "javac"
    with tempfile.TemporaryDirectory() as tmp:
        classpath = os.pathsep.join(str(jar) for jar in library_jars(install))
        result = subprocess.run(
            [javac, "--release", "21", "-proc:none", "-nowarn", "-encoding", "UTF-8",
             "-cp", classpath, "-d", tmp, *map(str, sorted(JAVA.rglob("*.java")))],
            capture_output=True, text=True)
        if result.returncode != 0:
            sys.exit("javac failed:\n" + result.stdout + result.stderr)
        with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as jar:
            for folder in (RESOURCES, Path(tmp)):
                for file in sorted(folder.rglob("*")):
                    if file.is_file():
                        jar.write(file, file.relative_to(folder).as_posix())
    print("written", out)


if __name__ == "__main__":
    main()
