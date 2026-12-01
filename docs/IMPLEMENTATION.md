## Menu blur fix

The user confirmed the per-block build runs in-game and reported a pause-menu blur regression.
The active texture-unit cache mismatch is fixed; a pre-fix reproducer and post-fix state matrix
pass with real Minecraft GL/filtering implementations. Independent searches and shader alpha
behavior remain unchanged. The user confirmed the menu-blur issue is fixed in-game. See
[menu blur investigation and evidence](BLUR_FIX.md).

# Implementation status

The user confirmed the previous Sodium rendering build works in-game. The current revision
replaces its fixed-duration column flicker with independent block searches. It compiles against
the cached pinned dependencies and passes behavioral, encoder, dependency and headless GL checks.
The revised mesh-layout handoff and per-block behavior still need an updated in-game test.

## Current architecture

| Layer | Responsibility |
| --- | --- |
| `core/AnimationSettings` | Positive distance-dependent attempts/second and fixed integration frequency; no reveal duration |
| `core/FixedSearchClock` | Wall-time steps, player-path sampling and safe render interpolation fraction |
| `core/CandidateSequence` | Non-wrapping permutation, modular inverse discovery rank and independent fractional offsets |
| `core/AnimationSession`, `EncounterHistory`, `ColumnEncounter` | Once-per-connection eligibility and exact seen history; no expiration clock |
| `sodium0613/SearchLayout` | Sparse immutable drawable-owner identities, original appearances and successful ranks |
| `sodium0613/SectionSearch` | Primitive accumulated progress and sticky completion across remeshing |
| `sodium0613/SodiumRuntime` | Section/region records, dirty GPU uploads, frame fraction, bindings and cleanup |
| `sodium0613/mixin` | Optional version gate, final block/fluid emission, accepted full-mesh layout handoff and terrain draw hooks |

The core still has no Minecraft, Fabric, Sodium or OpenGL imports. Section dimensions, metadata
bit allocations, vertex stride, GL storage and source anchors remain in the version-specific
adapter. The target remains Minecraft 1.21.1 / Fabric / Java 21 / Sodium 0.6.13. Iris, unsupported
versions and Chunks Fade In keep ordinary rendering. There are no menus or extra effects.

The installed pinned Sodium JAR has SHA-256
`e04599514d88e41765f710eeba59e3814909833396bc11b977f48fc2e7e50353`.
Dependency checks still confirm its 20-byte encoder, the two manager format reads, the independent
arena stride, final block/fluid pushes and both actual-command submission branches. Original bytes
are preserved by the same 24-byte encoder; animation adds no terrain mesh rebuilds or draws.

## Behavior change and deliberate deviation

There are exactly two shared palettes. Each logical per-block pool includes the contextual original
appearance, ensuring it can be found without a timeout even when absent from the small palette.
All candidates are visited at most once; discovery permanently stops that stream. Nearby rates
are higher, but random successful ranks allow distant blocks to finish first. Movement changes
future increments without resetting progress. Mixed face categories search separately and retain
their original material and alpha behavior.

The old shader elapsed-time/deadline uniforms and frozen player anchors are removed. GPU rendering
is retained, while progress integrates on CPU primitive arrays at 20 Hz and uploads sparse packed
records. This replaces the original brief's start/end-only timing uploads. Independent offsets and
interpolation of completed snapshots prevent global 20 Hz flicker pulses without prediction or
rewinding. See [search design](SEARCH_DESIGN.md) for the alternatives, guarantees and memory costs.

## Verification

- All Java sources compile against the cached named Minecraft/Fabric/Sodium JARs.
- 21 core behavioral groups pass, including movement, FPS-independent fixed steps, non-repetition,
  eventual original discovery, independent offsets, exact history and pool/air rules.
- Actual section progress tests pass for mixed pools, clipped first intervals, remeshing, omitted
  owners, sticky completion and FPS independence.
- Dependency contracts and 1,000 randomized exact comparisons with Sodium's encoder pass.
- Actual patched shader pixel checks pass on OpenGL through Mesa llvmpipe, including original
  alpha/cutout behavior, interpolation, independent owners and no repetition after discovery.
- Actual CPU progress tracking on the N5100 measured median 1.771 ms/update for 65,536 pending
  blocks. GPU uploads, full render cost and sparse-world cache behavior are not included.

See the [validation summary](VALIDATION.md). Machine-local raw logs are excluded from Git.

Direct cached compilation disables annotation processing and does not replace Loom refmap/remap
validation. This sandbox still denies Gradle's local daemon socket. Use a normal terminal:

```sh
# Run from the repository root
export GRADLE_USER_HOME="$PWD/.gradle-user-home"
./gradlew --no-daemon :core:coreChecks :fabric1211:build > rendering-build.log 2>&1 &&
./gradlew --no-daemon :fabric1211:runClient > rendering-client.log 2>&1
```

Test a fresh session and new terrain. Move toward and away from the same searching blocks; their
rate should change while progress continues. Look for varied candidate order and lucky early
finishes at distance. Returning to completed terrain and F3+A must not restart searches. Verify
mixed/rotated/offset models, flowing water/lava, transparency overlap and resource reloads. Full
N5100/Intel UHD frame-time acceptance remains open; the CPU probe is not a rendering benchmark.

The original [research brief](../REALITY_PENDING.md) retains its historical technical findings;
its former fixed-duration behavior is superseded by the current search design.
