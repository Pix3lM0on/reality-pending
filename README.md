# Reality Pending

Client terrain texture searches for **Minecraft Java 1.21.1 · Fabric · Java 21 · Sodium 0.6.13**.
The per-block search build runs in the dev instance. The current revision fixes a menu-blur
interaction in active texture-state restoration. The fix passes a real cached-GL regression and
state matrix, and the user confirmed the visual fix in-game. See [blur investigation](docs/BLUR_FIX.md).

Each drawable block searches independently through its matching opaque or transparent pool using
a seeded permutation without replacement. Finding its original appearance ends that search.
There is no reveal deadline. Distance controls attempts per second and responds to player movement
without resetting progress. Different ranks and fractional offsets let distant blocks win by luck
and prevent neighboring blocks from sharing a flicker phase. Discovered blocks stay resolved.

Original geometry, lighting, alpha and terrain category remain intact. Air is excluded. Texture
selection/sampling stays in the GPU terrain shader; primitive progress counters update on the CPU
at a fixed 20 Hz and interpolate smoothly in the shader. Animation requests no terrain rebuilds.
There are exactly two pools and no menus, keybinds or optional effects.

A contextual original-appearance entry belongs to each block's logical pool, ensuring that
originals absent from the shared texture palette remain reachable. This is a randomly ordered
candidate, not a timed fallback. See [search design and measurements](docs/SEARCH_DESIGN.md).

Build and launch in a normal terminal:

```sh
# Run from the repository root
export GRADLE_USER_HOME="$PWD/.gradle-user-home"
./gradlew --no-daemon :core:coreChecks :fabric1211:build > rendering-build.log 2>&1 &&
./gradlew --no-daemon :fabric1211:runClient > rendering-client.log 2>&1
```

In a fresh session, fly into new terrain, approach and move away from searching blocks, then
return to completed terrain. Searching blocks should have different orders and completion times;
movement should change speed without replaying earlier attempts. F3+A must preserve progress and
completed blocks. F3+T consumes pending encounters for safe resource replacement. A new connection
can search again. Unsupported backends, Iris and Chunks Fade In retain ordinary rendering.

The sandbox still denies Gradle's local daemon socket. All Java sources compile against cached
pinned dependencies. Local tests cover FPS independence, movement, non-repetition, remeshing,
original discovery and actual patched shader pixels. The GL tests ran on llvmpipe; no Intel UHD
frame-time acceptance result is claimed.

[Implementation status](docs/IMPLEMENTATION.md) · [Validation summary](docs/VALIDATION.md)
