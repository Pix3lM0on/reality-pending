# Menu blur: active-texture cache fix

## Evidence and control

The final two dev-instance screenshots inspected were:

- `fabric1211/run/screenshots/2026-12-01_13.35.56.png`: normal textured grass, leaves and torch.
- `fabric1211/run/screenshots/2026-12-01_13.36.05.png`: pause menu, flat green grass/leaf planes and a
  white torch rectangle, while the shapes remain intact.

The dev options record `menuBackgroundBlurriness:1`. The dev log identifies Minecraft 1.21.1,
Sodium `0.6.13+mc1.21.1`, active Reality Pending, and Mesa Intel UHD Graphics (JSL). The user then
ran the Sodium-only comparison and confirmed it looks normal. This establishes that Reality
Pending introduces the issue; the control is a user-observed result, not an automated client run.

## Identified root cause

Reality Pending used raw `GL13.glActiveTexture` while Sodium and Minecraft use the cached
`GlStateManager._activeTexture` / `_bindTexture` path. Active texture selection is shared between
texture targets. Binding our `GL_TEXTURE_BUFFER` objects does not modify 2D textures directly,
but changing their active unit without updating the cache corrupts the bookkeeping for later 2D binds.

A concrete sequence verified against the installed class bytecode and reproduced with its actual
`GlStateManager` and `Framebuffer` implementations is:

1. Our wrapper records active unit 0.
2. Sodium binds the block atlas on unit 0 and the light map on unit 1 through `GlStateManager`.
   Both driver and cache now identify unit 1.
3. The old wrapper restores driver unit 0 with raw OpenGL. The cache still identifies unit 1.
4. Menu blur's `PostEffectProcessor` changes framebuffer texture filters. Its real
   `Framebuffer.setTexFilter` method binds/unbinds a framebuffer color texture through the cached
   path, so the driver and cache update different units.
5. A following atlas bind can be skipped because the cached unit-0 entry still claims the atlas
   is bound, although the actual unit-0 binding is wrong or empty.

That loses atlas color/alpha sampling rather than changing vertices or UVs. Cutout geometry makes
alpha loss conspicuous as complete rectangles; tint can remain while detailed texture sampling
is lost. The exact wrong texture depends on surrounding state/order. The focused regression checks
binding loss; it does not claim to reproduce every screenshot color via the complete menu UI.

The pinned `GameRenderer.renderBlur` skips the postprocessor below blur strength 1. At 1 or higher,
`PostEffectProcessor.render` switches framebuffer filters through `Framebuffer.setTexFilter`,
explaining why enabling the menu blur exposes the latent cache mismatch.

## Change

All active texture-unit transitions in `SodiumRuntime` and its region upload helper now go through
`GlStateManager._activeTexture`. Saved active units use `_getActiveTexture`, keeping the driver's
unit and the cache synchronized. Catalog initialization also restores the unit it entered with in
`finally`, including exceptional paths.

Texture-buffer binds remain raw `GL_TEXTURE_BUFFER` operations: `_bindTexture` specifically tracks
2D textures and would be the wrong API for those buffers. Prior texture-buffer bindings on units
8/9/10 and indexed/generic UBO state are still restored at the terrain pass boundary.

There is no menu-blur disable, blur-specific per-frame workaround, additional state-query sweep,
new configuration, or search change. Several `glGetInteger(GL_ACTIVE_TEXTURE)` driver queries were
replaced by cached getters. Shader source, atlas coordinates, alpha/discard rules, framebuffers,
blend/depth logic, vertex format, lighting, the two pools and independent search progress are unchanged.

## Regression validation

A small test-only EGL/JNI bridge allows the cached Java implementation to run in a real headless
OpenGL context. It creates no native window and is not included in production code.

Before the fix, the regression reported:

```text
Sodium-only: cache/driver agree=true; atlas rebound=true
Reality Pending: cache/driver agree=false; atlas rebound=false
REPRODUCED: old pass restoration desynchronizes the cache and loses atlas binding after blur filtering
```

After the fix, both control and mod report agreement and a correctly rebound atlas. The expanded
matrix passed **360 terrain-scope cases**: blur-path strengths 0/1/7 × active uploads/resolved ×
20 open/close state cycles × solid/cutout/translucent program/state boundaries. It executes the
actual framebuffer filter transitions and actual catalog/region upload helpers. It checks:

- Cached/driver active-unit agreement and atlas binding.
- Preservation of foreign texture-buffer and sampler-object bindings.
- Indexed UBO binding, offset/size and separate generic UBO binding.
- Current linked terrain program, read/draw framebuffer, depth test/write and blend state.
- No OpenGL errors.

The matrix models the blur activation/filter path. It does not execute the full blur kernel,
pause-menu UI, world rendering or game lifecycle. Radius 1 and 7 take the same filter-state path;
these are not independent visual comparisons of those blur kernels.

All cached Java compilation, 21 core groups, section-search persistence checks, dependency contracts
and 1,000 exact encoder comparisons still pass. Actual patched shader pixel checks still pass for
opaque output, source-alpha preservation, cutout discard, independent interpolation and non-repeating
search/discovery. A bytecode contract now rejects any raw active-unit switches in our terrain helpers.
The headless driver was Mesa llvmpipe, not Intel UHD.

Evidence:

The [validation summary](VALIDATION.md) records these results. Raw local logs are excluded from Git;
reproduce them with the commands below.

Reproduce the headless checks after the named dependency cache is available:

```sh
python3 scripts/compile-cached.py > blur-compile.log 2>&1
python3 scripts/test-blur-state.py > blur-after.log 2>&1
```

The EGL regression requires JDK headers, a C compiler and system EGL development libraries. It is
separate from normal Gradle build/check. The cached bytecode contract runs in the regular checks.

## In-game confirmation

After rebuilding, the user confirmed that the menu-blur issue is fixed in the dev instance.
This closes the reported visual regression. The user did not separately enumerate every blur
strength and active/resolved combination; the detailed matrix above remains headless evidence.

## Reproduction and extended checks

The user confirmed the fixed build visually. Future extended checks can use a normal-terminal
run because the sandbox denies Gradle's local daemon socket and native-window control is unavailable.
Launch with Reality Pending enabled:

```sh
# Run from the repository root
GRADLE_USER_HOME="$PWD/.gradle-user-home" ./gradlew --no-daemon :fabric1211:build :fabric1211:runClient > blur-fixed-client.log 2>&1
```

For each blur strength 0, 1 and a higher value such as 7, repeatedly open/close the pause menu both
while new chunks are searching and after they resolve. Check grass, leaves, torches, glass and
water. Texture detail and original alpha should remain intact; geometry/lighting should match the
control, and search progress must not restart. The user confirmed the visual fix; the agent has not performed UI pixel capture or updated
in-game frame-time measurements.
