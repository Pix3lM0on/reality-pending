#!/usr/bin/env python3
"""Compile/link original modules in a GLSL 330 harness; not a Sodium integration test."""
from pathlib import Path
import shutil
import subprocess
import tempfile

root = Path(__file__).resolve().parents[1]
shader_dir = root / "fabric1211/src/main/resources/assets/reality_pending/shaders/sodium0613"
validator = shutil.which("glslangValidator")
if validator is None:
    raise SystemExit("glslangValidator is required for shader checks")

vertex_module = (shader_dir / "reveal_vertex.glsl").read_text()
fragment_module = (shader_dir / "reveal_fragment.glsl").read_text()
vertex_harness = """
layout(location = 0) in vec3 position;
layout(location = 1) in vec2 atlasUV;
layout(location = 4) in uint metadata;
layout(location = 5) in uint sectionId;
out vec2 ordinaryUV;
out vec2 alternativeUV;
flat out uint transparentPending;
void main() {
    ordinaryUV = rpRemap(metadata, sectionId, atlasUV, alternativeUV, transparentPending);
    gl_Position = vec4(position, 1.0);
}
"""
fragment_harness = """
in vec2 ordinaryUV;
in vec2 alternativeUV;
flat in uint transparentPending;
uniform sampler2D atlas;
uniform float mipBias;
uniform vec4 litVertexColor;
out vec4 fragColor;
void main() {
    vec4 color = rpSample(atlas, ordinaryUV, alternativeUV, mipBias, transparentPending);
    color *= litVertexColor;
    #ifdef CUTOUT
    if (color.a < 0.5) discard;
    #endif
    fragColor = color;
}
"""

with tempfile.TemporaryDirectory(prefix="reality-pending-shaders-") as temporary:
    directory = Path(temporary)
    for name, defines in [("solid", ""), ("cutout", "#define CUTOUT\n"), ("blended", "#define BLENDED\n")]:
        vertex = directory / f"{name}.vert"
        fragment = directory / f"{name}.frag"
        header = "#version 330 core\n" + defines
        vertex.write_text(header + vertex_module + vertex_harness)
        fragment.write_text(header + fragment_module + fragment_harness)
        result = subprocess.run([validator, "-l", str(vertex), str(fragment)], text=True, capture_output=True)
        if result.returncode:
            raise SystemExit(result.stdout + result.stderr)
        print(f"PASS: GLSL 330 {name} compile/link harness")
print("Shader syntax and stage interfaces passed. Real Sodium programs, sampling and driver behavior remain untested.")
