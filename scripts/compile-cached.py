#!/usr/bin/env python3
"""Compile with downloaded named dependencies when Gradle's local daemon socket is denied.

This checks Java types and runs behavioral checks. It does not remap/package a distributable mod.
Run the normal Loom build as well before in-game testing.
"""
from pathlib import Path
import os
import subprocess
import zipfile

root = Path(__file__).resolve().parents[1]
output = root / "build/direct"
output.mkdir(parents=True, exist_ok=True)
cache = root / ".gradle-user-home/caches/modules-2/files-2.1"
jars = sorted(cache.rglob("*.jar"))
jars = [p for p in jars if not p.name.endswith("-sources.jar") and p.parts[-5] not in {"maven.modrinth", "net.fabricmc.fabric-api"}]
named = sorted((root / "fabric1211/build/loom-cache/remapped_working").glob("*.jar"))
named = [p for p in named if not p.name.endswith("-sources.jar")]
minecraft = list((root / ".gradle/loom-cache/minecraftMaven").rglob("minecraft-merged-*.jar"))
if not minecraft or not any("AANobbMI" in p.name for p in named):
    raise SystemExit("Run the pinned Gradle build once to populate the named dependency cache")
for loader in cache.glob("net.fabricmc/fabric-loader/0.17.2/*/*.jar"):
    with zipfile.ZipFile(loader) as archive:
        for item in archive.namelist():
            if item.endswith(".jar") and "mixinextras" in item.lower():
                nested = output / Path(item).name
                nested.write_bytes(archive.read(item))
                jars.append(nested)
classpath = os.pathsep.join(map(str, minecraft + named + jars))
(output / "classpath.txt").write_text(classpath)
sources = []
for directory in ["core/src/main/java", "core/src/test/java", "fabric1211/src/main/java", "fabric1211/src/test/java"]:
    sources.extend(sorted((root / directory).rglob("*.java")))
classes = output / "classes"
classes.mkdir(exist_ok=True)
command = ["javac", "--release", "21", "-proc:none", "-Xlint:all,-processing", "-cp", classpath,
           "-d", str(classes)] + list(map(str, sources))
compiled = subprocess.run(command)
if compiled.returncode:
    raise SystemExit(compiled.returncode)
runtime = os.pathsep.join([str(classes), str(root / "fabric1211/src/main/resources"), classpath])
for main in ["dev.realitypending.core.CoreChecks", "dev.realitypending.fabric1211.sodium0613.AdapterChecks"]:
    subprocess.run(["java", "-ea", "-cp", runtime, main], check=True)
subprocess.run(["java", "-ea", "-cp", runtime,
                "dev.realitypending.fabric1211.sodium0613.SodiumContractChecks", str(output / "verified-shaders")], check=True)
print("Cached Java compilation and behavioral checks passed; Loom remapping/Mixin application remain separate gates.")
