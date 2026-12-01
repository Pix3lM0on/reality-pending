#!/usr/bin/env python3
"""Run after compile-cached.py; requires a C compiler and EGL headers/libraries."""
import os
from pathlib import Path
import shutil
import subprocess
import sys

root = Path(__file__).resolve().parents[1]
output = root / "build/direct"
java_home = Path(shutil.which("javac")).resolve().parent.parent
bridge = output / "libreality_pending_test_egl.so"
subprocess.run(["cc", "-std=c11", "-Wall", "-Wextra", "-Werror", "-O2", "-fPIC", "-shared",
                "-I" + str(java_home / "include"), "-I" + str(java_home / "include/linux"),
                str(root / "scripts/test-gl-context.c"), "-o", str(bridge), "-lEGL"], check=True)
classpath = os.pathsep.join([str(output / "classes"), str(root / "fabric1211/src/main/resources"),
                            (output / "classpath.txt").read_text()])
command = ["java", "-ea", "-cp", classpath,
           "dev.realitypending.fabric1211.sodium0613.BlurStateChecks", str(bridge),
           sys.argv[1] if len(sys.argv) > 1 else "fixed", str(output / "verified-shaders")]
raise SystemExit(subprocess.run(command).returncode)
