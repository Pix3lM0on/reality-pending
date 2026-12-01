# Independent block searches

This replaces the previous fixed-duration column animation. A column is now only an encounter
eligibility boundary. No column timestamp controls candidate selection or resolution.

## Candidate reachability and no replacement

The shared catalog still has exactly two texture pools, classified by the effective rendered
face category. A block's logical pool adds a contextual **original appearance** entry to the
matching shared palette. It renders all that block's original faces in that category. No third
pool, copied texture or per-block candidate array is created. This entry guarantees reachability
for original sprites absent from the small palette, animated originals, and multi-sprite models.

For a single-sprite appearance already present in the shared palette, discovering that sprite
also succeeds. The search stops at the first successful candidate, so it cannot attempt the
correct appearance again through the contextual entry. Compound original appearances succeed at
the contextual entry; a shared sprite that happens to match one face is not the whole original.
Mixed-category blocks have independently seeded searches for their two face groups; the block
is fully resolved when both have discovered their originals.

For `N` logical entries, use a hashed offset and a coprime stride:

```text
candidate(attempt) = (offset + attempt * stride) mod N
0 <= attempt < N, gcd(stride, N) = 1
```

The offset/stride come from absolute block coordinates and the pool. This is a small noncryptographic
random permutation family, not a uniform draw from all N! permutations. It guarantees complete,
non-repeating coverage with constant state and inexpensive vertex work. The CPU computes the
first successful rank using the modular inverse of the stride when the appearance is meshed.
That rank is an optimization equivalent to checking each candidate: it is not a wall-time deadline.
`CandidateSequence.index` returns exhaustion after N attempts instead of wrapping.

The GPU displays the candidate at `floor(accumulatedAttempts + seededFraction)`. Fractional offsets
are independently hashed per block/pool. A stream resolves when the integrated progress reaches
its successful rank. Since the far rate is strictly positive and the correct candidate belongs to
the finite permutation, discovery is eventual without any forced timeout. Skipped render frames
may hide intermediate attempts, but logical attempts are still consumed exactly once.

## Progress alternatives investigated before implementation

| Approach | Assessment |
| --- | --- |
| Elapsed time × current distance rate | Rejected: moving changes the whole product and can rewind/replay attempts or jump progress incorrectly |
| Explicit candidate/attempted lists | Rejected: unnecessary O(pool size) state per block |
| Dense GPU ping-pong/transform feedback | Possible on GL 3.3, but dense storage updates hidden/air cells; sparse feedback needs allocation, remapping and preservation across mesh replacement |
| Accumulated primitive CPU progress + sparse GPU records | Selected: touches only drawable pending owners, no GPU readback, no extra terrain draws, no mesh rebuilding, straightforward monotonicity and remesh preservation |

A kernel probe on this N5100 integrated 65,536 pending blocks in median 0.947 ms/update, excluding
all container/driver costs. After implementation, the actual `SectionSearch` update loop measured
**median 1.771 ms and p95 1.850 ms/update** at the same density. At 20 Hz the measured median
integration work is about 35.4 ms CPU per second. These are CPU microbenchmarks, not total game
frame times, and the dense fixture has more favorable locality than many sparse sections.

## Time integration and movement

The fixed update rate is 20 Hz. Each step samples the current player path at its midpoint, using
piecewise-linear interpolation of timestamped player positions. Completed intervals are processed
regardless of how many frames rendered; elapsed wall time is not dropped or capped. Positive
increments are added to existing progress. A block's first partial interval is clipped to its
first drawable time. Rebuilds do not reset this birth time or accumulated progress.

Default rate:

```text
attemptsPerSecond(distance) = 2 + 18 / (1 + distance / 32 blocks)
```

The rate is 20 at distance zero, 11 at 32 blocks and approaches 2 at great distance. These are fixed
prototype defaults, not user-facing settings. Distance uses each block centre and the sampled
player position, with the existing camera fallback when no player exists. Movement changes the
next increments; it never replaces progress with a new elapsed-time formula.

The shader interpolates between the previous and current **completed** progress snapshots using
one frame fraction. It renders one integration interval behind, adding at most 50 ms latency;
it never predicts a future increment that would later need correction. Independent fractional
offsets therefore produce distinct transition times between the shared bookkeeping steps. The
shader shows the original immediately upon reaching its successful rank. CPU resource retirement
waits until the preceding snapshot has also passed that rank, so cleanup cannot force an early reveal.

## Storage, updates and lifecycle

- Meshing captures eligible owners and common source appearances into an immutable sparse layout.
  The existing 24-byte vertex format remains. Its lower 12 metadata bits now index that layout,
  rather than directly containing the local owner position. Source ID and pool bits are preserved.
- Active section state uses primitive previous/current progress arrays indexed by local owner,
  plus compact seen/resolved bits. There are no per-block Java objects or attempted-candidate lists.
  The two progress arrays total 32 KiB per active section and are released when all encountered
  owners have resolved. A small primitive birth map exists only until first progress integration.
- One RGBA32F GPU record per drawable owner stores previous progress, current progress, local owner
  and packed successful ranks. This is 16 bytes/owner. Rendering retains one progress-record fetch
  instead of splitting it into multiple textures. At 65,536 records the upload estimate is 1 MiB
  per update / 20 MiB per second; driver/upload costs were not measured by the CPU probe.
- Region buffers upload only dirty records, at the fixed update rate or on layout/lifecycle changes.
  Slot-to-record offsets change only when layout changes or sections finish. Shader interpolation
  advances between uploads with a single uniform. Completed regions release GPU search buffers.
- Ordinary remeshing replaces layout indices but preserves progress by local owner and keeps
  resolved bits sticky. A disappearing/reappearing owner retains its accumulated attempts.
  Sort-only outputs do not replace layouts. Full mesh generations are checked before acceptance.
- Eligible loaded columns are not retired by a clock. Late drawable sections can start their own
  block searches. Unload/resource replacement/renderer replacement consumes encounters as before;
  returning seen columns does not replay them. New connections reset session history.

The previous upload-on-start/end-only architecture cannot represent arbitrary player-dependent
per-block accumulated rates. Fixed-rate progress-buffer updates are the deliberate architectural
change. Terrain meshes, indices, geometry, material category, lighting and original alpha remain
unchanged. No compute shaders, SSBOs, transform feedback or continuous terrain rebuilds are used.

## Checks and remaining verification

Passing checks include exhaustive permutation coverage/inverse ranks for domains through 65,
contextual and already-listed originals, far-before-near luck, independent offsets, positive
rates, identical integration at 1/7/30/60/144 FPS for stationary and linear movement, frame drops,
clock wrap, clipped first intervals, mixed-pool resolution, changed mesh ordering, omitted owners,
sticky resolved state, air exclusion, immutable catalogs and exact Sodium encoder bytes.

Actual patched shaders rendered successfully with source alpha/cutout preservation, non-repeating
candidate searches, original discovery, inter-tick interpolation and independently timed blocks.
The headless GL renderer was Mesa llvmpipe. The new mesh-layout handoff/Section Mixin must still
be exercised in Minecraft; no new Intel UHD frame-time result is claimed.

Reproduce CPU probe after cached compilation:

```sh
python3 scripts/compile-cached.py > search-compile.log 2>&1
```

`SearchProgressProbe` is a separate manual benchmark and is deliberately excluded from build/check.
The [validation summary](VALIDATION.md) records the measurements and scope. Raw local logs are
kept outside version control. The normal Gradle build runs the behavioral and dependency contract checks.
