# Validation summary

Target: Minecraft Java 1.21.1, Fabric Loader 0.17.2, Fabric API 0.116.15+1.21.1,
Sodium 0.6.13+mc1.21.1 and Java 21. Results recorded on 1 December 2026.

## In-game observations

The project owner confirmed the rendering prototype works in the development client. They then
reported a menu-blur regression, confirmed Sodium alone renders normally, and confirmed the fixed
Reality Pending build resolves that regression. The development log identifies Intel UHD Graphics
(Jasper Lake) with Mesa 26.3.1. These are user-observed outcomes; no complete frame-time acceptance
benchmark or exhaustive UI test matrix is claimed.

## Automated checks

- 21 core behavioral groups cover exact encounter history, independent non-wrapping permutations,
  original discovery, distance rates, movement, FPS independence, clock wrap, pool isolation, alpha
  classification, air exclusion, immutable snapshots and thread ownership.
- Section-search checks cover mixed pools, clipped first intervals, remeshing, omitted/reappearing
  owners, sticky resolution and equivalent progress at different frame rates.
- Dependency contracts inspect the pinned Sodium classes. 1,000 randomized encoder comparisons
  preserve every original byte, metadata word, return pointer and surrounding guard byte.
- Patched shader programs compile/link and pass actual GL pixel checks for opaque replacement,
  original alpha and cutout discard, interpolation, independent offsets and permanent resolution.
- The pre-fix blur regression reproduces cache/driver disagreement and lost atlas binding using
  the real Minecraft cached-state and framebuffer-filter implementations. The fixed version passes.
- A 360-case headless state matrix covers blur-path values 0/1/7, active uploads/resolved state,
  20 repeated transitions, and three terrain program/state boundaries. Texture/sampler bindings,
  UBO ranges, program, framebuffers, depth and blend state are preserved.

Headless GL tests used Mesa llvmpipe. They exercise shader output and state transitions, not the
full pause-menu UI on Intel UHD. Raw machine-local logs, screenshots and game saves are excluded
from version control.

## CPU probe

On the N5100, the actual progress update loop for 65,536 pending blocks measured median 1.771 ms
and p95 1.850 ms per update. At 20 Hz that is about 35.4 ms CPU per second. It excludes GPU uploads,
rendering, meshing and path sampling; the dense fixture has more favorable locality than many
sparse sections. A packed-record upload estimate at that density is 1 MiB/update, or 20 MiB/s.

## Reproduce

Normal dependency resolution and checks:

```sh
./gradlew --no-daemon :core:coreChecks :fabric1211:build
```

JDK-only core checks, with compiler warnings treated as errors:

```sh
./scripts/test-core.sh
```

After the named dependency cache is populated, direct checks and optional headless GL regression:

```sh
python3 scripts/compile-cached.py > cached-compile.log 2>&1
python3 scripts/test-blur-state.py > blur-after.log 2>&1
cc -std=c11 -Wall -Wextra -Werror -O2 scripts/test-gl.c -o build/direct/test-gl -lEGL -lGL
build/direct/test-gl build/direct/verified-shaders > gl-check.log 2>&1
```

The native headless checks require a C compiler, JDK headers and EGL development libraries. Direct
cached compilation disables annotation processing and does not replace Loom refmap/remap validation.

See [search design](SEARCH_DESIGN.md) and [blur investigation](BLUR_FIX.md) for the guarantees,
architecture changes, reproduction details and remaining performance checks.
