# Reality Pending

Technical research and implementation brief · 1 December 2026\
Target **Minecraft Java 1.21.1 · Fabric · Java 21 · Intel Celeron N5100 / Intel UHD**

## Current behavior update — independent block searches

The current user requirements supersede the fixed-duration animation design below. Each block
uses an independent seeded, non-repeating candidate permutation. It resolves on discovering its
original appearance, with no reveal deadline or forced timeout. Distance changes the accumulated
attempt rate dynamically as the player moves. Resolved blocks and search progress survive ordinary
remeshing. There remain exactly two pools, no air, and no animation-driven terrain rebuilds.

The revised implementation uses fixed-rate primitive CPU progress integration and GPU terrain
selection/sampling. A contextual original candidate guarantees reachability. Independent fractional
offsets and interpolation prevent synchronized flicker. See [current search design](docs/SEARCH_DESIGN.md)
and [implementation status](docs/IMPLEMENTATION.md). The following sections preserve the original
research and historical proposal; their frozen anchors, duration curve and start/end-only timing
updates are no longer the current animation specification.

## Decision (historical research proposal)

Use an opt-in terrain shader path for **Sodium 0.6.13**, with a small immutable per-vertex payload and load timing indexed by render section. Substitute the sprite within each original face during texture sampling. The existing mesher still owns shape, face culling, lighting, tint, material, and translucent sorting. The animation advances from a shared clock, with no simulation, block entities, or animation-driven mesh rebuilds.

**Verified** marks a release artifact, documentation, or source observation. **Proposed** marks a design decision. **To verify** marks a runtime or implementation question. The pinned releases and referenced source were inspected. No mod, shader prototype, runtime compatibility test, or N5100 benchmark was produced. Support for later Sodium releases and active Iris shader packs needs separate work.

## Feature specification

| Area | Proposed behavior |
| --- | --- |
| Scope | Client-side visuals for world terrain. Works on vanilla servers with no networking or server installation. Use the existing terrain geometry for eligible block model faces and, in the complete terrain path, standard fluid faces. Items, entity and block-entity renderer output, particles, breaking overlays, moving pistons and LOD terrain retain their usual rendering. Baked faces of blocks with block entities can still participate. |
| Exactly two pools | **Opaque** and **transparent** arrays of block-atlas sprites. Match the effective rendered face class. Solid faces using a verified fully opaque sprite use the opaque pool. Cutout, blended and fluid faces use the transparent pool. For mixed models classify each face by its actual material. Treat solid-path sprites with ambiguous alpha or custom shader semantics as ineligible until verified. A face that Sodium downgrades to solid because its sprite is fully opaque can use the opaque pool. Air, cave air and void air produce no eligible faces and contribute no candidate. |
| While pending | Each block gets a position-seeded candidate sequence, shared by its faces within each pool. Change at approximately 12 Hz using discrete phases. Use a short deterministic permutation or equivalent bounded selection to prevent immediate repeats when a pool contains multiple entries. If an entry matches the source sprite, that face can look correct for a phase. A cutout or blended face keeps its original alpha even while its RGB changes. |
| Distance | Use the player's position captured at the first qualifying terrain submission of a chunk column. Measure 3D distance to the block centre. A starting duration curve is `250 ms + 1200 ms × d / (d + 64 blocks)`. Closer blocks have shorter deadlines for the same start and player sample. Freezing the sample keeps deadlines stable when moving or changing camera. Use the camera only as a documented fallback when there is no player. |
| Lifetime | Animate the first encounter with a column in a connection or singleplayer session. Start on its first qualifying terrain draw after load, not on packet arrival. Sections of the same column join that clock as they become drawable. Late sections can start resolved. Previously seen columns retain their appearance after leaving render distance and returning, revisiting a dimension, renderer reloads, lighting changes and block updates. Disconnecting or closing a world ends the session. |
| Gameplay | Keep block states, lighting calculations, occlusion, actual shapes, interactions and collision unchanged. Animated pixels do not change selection boxes, redstone, ticking or server packets. |
| Exceptional data | Unknown renderer, custom or ambiguous quad UVs, missing sprite metadata, unsupported materials, and an empty corresponding pool render normally. The two pools never borrow from one another. Resource reload and backend changes resolve pending sequences safely before switching resources. |

The initial implementation should ship a single tested rendering backend and document its boundaries. Test vanilla and Iris as explicit compatibility cases, with normal rendering when the selected stack cannot run the effect. Fluid coverage and the Iris-installed/shaders-off configuration have their own acceptance gates below.

## Pinned toolchain and dependency decisions

| Item | Pin and role | License and evidence |
| --- | --- | --- |
| Minecraft Java | `1.21.1`, JDK/toolchain and bytecode release `21`. The Mojang manifest declares Java 21. The shipped client JAR was checked against its manifest SHA-1 and its terrain shader resources inspected. | Mojang client and textures come from the user's installation. Do not distribute them with Reality Pending. [Mojang version metadata][mc] · [Mojang EULA][eula] |
| Fabric Loader | `net.fabricmc:fabric-loader:0.17.2`, recommended reproducible pin. Metadata includes Sponge Mixin `0.16.3+mixin.0.8.7` and MixinExtras Fabric `0.5.0`. Use the Loader-supplied injection tooling. | Loader Apache-2.0. Sponge Mixin and MixinExtras MIT. [Loader source][loader] · [Loader dependency metadata][loader-meta] · [Mixin][mixin] · [MixinExtras][extras] |
| Fabric Loom | `1.10.5` is a published build-only pin. The published plugin metadata targets Gradle 8.12. Start with the upstream 8.12 wrapper and verify the build on Java 21. | MIT on the 1.10 branch. [Loom artifact][loom-maven] · [Gradle module metadata][loom-module] · [Loom 1.10 license][loom] |
| Mappings | `net.fabricmc:yarn:1.21.1+build.3:v2` is available. Yarn names are used for Minecraft classes below. Third-party source may use Mojang names. An official-mappings workspace is also workable if naming stays consistent. | Yarn mappings CC0. [Yarn artifact][yarn-maven] · [Yarn docs][yarn] · [Yarn repository][yarn-src] |
| Fabric API | `net.fabricmc.fabric-api:fabric-api:0.116.15+1.21.1`. Use client lifecycle/networking events and, where useful, FRAPI sprite access. Pinned to a confirmed project release. | Apache-2.0. [Modrinth][fabric-api] · [Pinned source][fabric-src] |
| Sodium | `maven.modrinth:AANobbMI:u1OEbNKx`. Modrinth display version `mc1.21.1-0.6.13-fabric`, mod JAR version `0.6.13+mc1.21.1`. Build against it via Loom remapping and use it in the first development runtime. Pin the adapter to this exact JAR version. Keep it a separately installed mod. | PolyForm Shield 1.0.0 at the pinned tag. [Modrinth][sodium] · [Pinned source and license][sodium-src] |
| Iris | `maven.modrinth:YL57xq9U:zsoi0dso`. Modrinth display version `1.8.8+1.21.1-fabric`, mod JAR version `1.8.8+mc1.21.1`. Optional compatibility test dependency. The JAR accepts Sodium `0.6.x`, and the targeted Sodium JAR excludes Iris below `1.8.7`. This verifies metadata compatibility for this pair. | LGPL-3.0-only. [Modrinth][iris] · [Release API][iris-api] · [Contemporaneous source and license][iris-src] |
| Mod Menu | `11.0.3` is a verified optional Fabric 1.21.1 release. Omit from the first prototype unless a UI is needed. A simple client toggle and fixed defaults are sufficient. | MIT. [Modrinth][modmenu] |
| Indium | Omit. Sodium 0.6 has its own Fabric Renderer API implementation. The standalone Indium release is for older Sodium. | Apache-2.0. [Modrinth][indium] |
| Satin API | `2.0.0` supports Fabric 1.21–1.21.1. Its managed shader effects and post-world hooks do not provide owning block positions or change how Sodium compiles terrain. Omit. | LGPL-3.0-only. [Modrinth][satin] · [GitHub][satin-src] |
| GLSL Transformer | Chunks Fade In pins `2.0.1` and the Iris 1.8.8 JAR bundles that version. It is an AST transformation tool. Omit from the initial Sodium-only adapter. Revisit as a version-matched Iris implementation detail if pack support reaches the prototype stage. | AGPL-3.0 in the 2.0.1 artifact metadata. [Versioned source license][glsl-transformer] · [Pinned Chunks Fade In build][cfi-src] |
| Chunks Fade In and Biomes O' Plenty | Research references. Keep both out of baseline dependencies. Test interactions separately if useful. | GPL-3.0-only for Chunks Fade In per Modrinth. Biomes O' Plenty's 1.21.1 source is All Rights Reserved. Its linked binary is a release reference. No tag-to-binary match was established for the inspected source commit. [Chunks Fade In release][cfi] · [Biomes O' Plenty release][bop] · [BOP source license][bop-src] |

These are compatibility pins. The Modrinth API also lists Sodium 0.8.x builds for 1.21.1, with a different Iris compatibility track. Treat a future 0.8 adapter as separate work. Establish a clean provenance boundary. Write original shaders and adapter code, use installed dependencies at runtime, and avoid redistributing third-party source, patched JARs, textures, or copied shader files. Use independently authored additions to the installed shader source. Check the upstream license terms before distributing any derivative artifacts.

## Research findings

### Chunks Fade In

**Verified.** Inspected tag `v3.0.26-1.21` at commit `172e8b9ebb8ac9309a145506972900adf5614a8a`. Its build lists both a newer Sodium line and `sodium_old_version = mc1.21.1-0.6.13-fabric`. For this brief the relevant source set is `common/src/sodium_v6`. `RenderSectionMixin` creates a `Fader` and tracks fade and movement completion. Its near-player check is section/column coarse. `DefaultChunkRendererMixin` visits sections when filling the command batch, then binds region data before `executeDrawBatch`. A region controller maintains native staging data and a GPU buffer. Its shader indexes a 256-entry `std140` uniform block using section information carried by Sodium vertices. The ordinary Fabric shader hook wraps `ShaderLoader.getShaderSource` and edits the vertex/fragment sources. The Iris path includes separate program, shader transform, and sampler hooks. [Source tag][cfi-src] · [Sodium 0.6 hooks][cfi-v6] · [Shader data and controller][cfi-core] · [Iris integration][cfi-iris]

**Implication.** Per-section state can reach Sodium's existing multi-draw terrain shader without remeshing. Reality Pending needs exact source-sprite and owning-block identity in addition to section state. Start/expire events can update the timing table instead of streaming a new fade value every frame. Chunks Fade In and Reality Pending would both touch Sodium shader text, draw hooks and GL binding points. Run them separately until both source transformations and GL bindings have been tested together.

### Biomes O' Plenty Anomaly

**Verified.** Inspected branch `1.21.1` at commit `32ec5f0a17c2101802fc0458f3c6ea85052f70fb`. `AnomalyBlock` provides stable, volatile, quirky and unstable variants. Stable uses normal model rendering. The other variants use invisible terrain render shape, have empty occlusion shapes and render via `AnomalyRenderer`. `AnomalyBlockEntity` gathers default states whose render shape is `MODEL`, seeds selection by position, derives the index from game time and variant, and caches one state per game tick. Volatile advances its formula at two-tick intervals, quirky at ten-tick intervals, and unstable alternates long intervals with bursts. `AnomalyRenderer` has a view distance of 32 and tessellates the chosen state's model and layer through the block model renderer. The state selection can involve a scan through a linked set and the special renderer still submits substitute geometry each frame. It has no opaque/transparent pool split or distance-based final reveal. [Block source][bop-block] · [Block entity source][bop-be] · [Renderer source][bop-renderer]

**Implication.** Use the Anomaly as a visual reference for position-seeded, quantized changes. Substituting full states/models and drawing through a block entity would change silhouettes and scale poorly across terrain. Reality Pending can keep all those faces in the native terrain batch.

### Fabric, vanilla and Sodium

**Verified.** Fabric exposes `ClientChunkEvents.CHUNK_LOAD/CHUNK_UNLOAD`, `ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE` and `ClientPlayConnectionEvents.JOIN/DISCONNECT`. Fabric's chunk load injection fires at the tail of `ClientChunkManager.loadChunkFromPacket`. It can observe a packet refresh for a previous position. Treat receipt as a lifecycle signal and deduplicate by dimension and coordinates. Existing rendering hooks expose world stages and register additional core programs. They do not hand a different program ownership of all existing terrain buffers. FRAPI operates on models, emitted quads, render materials and sprites at meshing time. `SpriteFinder` identifies a likely sprite from atlas UVs and requires an additional bounds check for arbitrary modded quads. [Chunk event implementation][fabric-chunk] · [World event][fabric-world] · [Connection events][fabric-connection] · [SpriteFinder][fabric-sprite] · [Core shader callback][fabric-shader]

**Verified.** The 1.21.1 vanilla terrain vertex shader uses GLSL 150, `ChunkOffset`, `UV0` for atlas coordinates and `UV2` for light. Its solid fragment shader samples `Sampler0`, multiplies by the prelit vertex color and color modulator, then applies fog. The examined cutout program has an alpha discard. Vanilla terrain has no dedicated sprite ID or owner block attributes. [Mojang client package and checksum][mc] · [Vanilla section builder and layer methods][vanilla-builder] · [Vanilla world renderer][vanilla-world]

**Verified.** Sodium's terrain meshes use a 20-byte compact vertex. It packs position, color with AO, atlas UV with a precision bias, light, material bits and an 8-bit local section index. The default GLSL 330 terrain vertex shader decodes those and combines lightmap and vertex color. Its fragment shader samples the atlas with material mip bias and retains cutout discard and fog. A render region contains `8 × 4 × 8` sections. `_draw_id` is the packed local section index, independent of the order of the multi-draw commands. `DefaultChunkRenderer` issues region multi-draws, with special indexing for sorted translucent terrain. Sodium can downgrade a face's render pass based on sprite alpha. Its mesh construction retains separate model, fluid and FRAPI vertex-consumer paths. [Compact encoder][sodium-compact] · [Terrain shader resources][sodium-glsl] · [Meshing pipeline][sodium-pipeline] · [Region layout][sodium-region] · [Renderer][sodium-renderer]

## Rendering design

### 1. Catalog and texture pools

**Proposed.** Build a generation-tagged, immutable catalog after the block atlas is stitched. A candidate manifest lists known block sprite IDs with their intended pool. Start with roughly 32–64 distinct static entries per pool, defaulting to whatever portion the atlas and validation supply. Stone, planks, ores and wool supply opaque patterns. Glass, stained glass, leaves, grates and cutout plants supply transparent patterns. Sample the user's live atlas so resource pack replacements follow automatically. Test the actual identifiers and alpha profiles for the selected pack. Reject missing/placeholder sprites, arbitrary non-block sprites, and textures with insufficient visible content. Support animated original sprites. Consider animated candidates only after testing their mip and alpha profiles.

Use `Sprite.getContents()` and sprite UV bounds. In Yarn, `SpriteContents.isPixelTransparent(frame, x, y)` recognizes fully transparent pixels. It does not by itself prove a sprite has all alpha values equal to 255. Inspect the existing pixel data with a narrow accessor to `SpriteContents.image` or use proven alpha metadata already resolved by the backend. Scan candidate pixels once after a reload and cache classification of source sprites outside the per-quad hot path. Handle opaque proof conservatively for resource packs and all frames of an animated original. Limit expensive scans on large packs and bypass unclassified sources while metadata is unavailable.

Maintain a dense source-sprite-ID to rectangle table for the atlas, plus the two candidate rectangle arrays. Use texture-buffer or nearest-sampled data texture storage for arbitrary source counts. One `RGBA32F` entry stores a rectangle. 4,096 entries require 64 KiB, before ancillary flags. Upload once per atlas generation. Candidate tables are small enough for a uniform block or a reserved range of the same metadata texture. They hold coordinates, not image copies. [Sprite API][vanilla-sprite] · [SpriteContents fields and methods][vanilla-spritecontents] · [OpenGL buffer textures][gl-buffer]

### 2. Capture immutable mesh metadata

**Proposed.** Start by adding a single unsigned integer attribute to the end of the compact format. Preserve all original bytes and attribute meanings. The 24-byte layout grows vertex storage by 4 bytes per vertex, or 20% for that buffer. Every vertex of a quad carries the same metadata word. Choose the vertex format at renderer construction and keep it consistent across builder, arena, staging and VAO for that renderer's lifetime.

| Bits | Meaning |
| --- | --- |
| 0–11 | Local owning block position, e.g. `x | (y << 4) | (z << 8)`, using `worldPos & 15` per axis. This is the block origin supplied by the mesher, including for faces exactly on the positive block boundary. |
| 12–27 | Source sprite ID in the current atlas generation. Reserve ID 0 for pass-through. Reject overflow without wraparound. |
| 28 | Transparent pool selector. The source render material, resolved pass and verified alpha classification determine this value. |
| 29–31 | Reserved. Set them to zero in the first version. |

Capture the owning position while `BlockRenderer` still knows it. Capture the source sprite and effective pass after UVs are finalized and after pass downgrade. Confirm all four UVs lie in the same sprite with a tolerance for baked UV inset and float rounding, and that the sprite is from the block atlas. For Sodium's ordinary block path, reuse its already-computed sprite at `bufferQuad`. Use a neutral scratch word for other paths until implemented. Every reused vertex/quad carrier must be initialized or cleared, including fallback and exception paths. Wrapped FRAPI emitters may add or transform faces. Tag them after the last transform, or preserve them as-is when reliable identification fails. Standard fluid rendering needs the same owner-position metadata and the actual per-quad still/flow/overlay sprite. The rotated flow UV and water tint are already represented in the original quad inputs.

Use a render-generation ID to reject stale geometry asynchronously. Capture or associate an immutable atlas snapshot at task submission, and retire results produced for older snapshots before rendering with new sprite tables. Treat the generation as job/result state with a renderer lifecycle, rather than trying to fit it into the metadata field. Distinguish stale submissions from index-only translucency sorts. A model change or normal chunk rebuild may create the same metadata again and inherits the existing timing record. Use Sodium's normal discard/reload path where it already establishes the necessary ordering. Validate that property with delayed meshing jobs and repeated resource reloads.

### 3. Route load and reveal state to the GPU

**Proposed.** Use two levels of bounded state.

1. Keep session encounter history keyed by dimension and packed chunk X/Z. Track seen positions exactly. A new accepted chunk can be eligible only once. Remember seen positions after unload, while releasing active state. Mark chunks already received before backend activation or during a disabled interval as seen with their normal look. If a pathological session exhausts the chosen exact-history budget, subsequent unseen columns render normally for the remainder of the session. Avoid eviction that can replay the animation.
2. Keep sparse active-column records and per-region timing records indexed by Sodium's section ID. The first submitted world terrain geometry starts the column clock and snapshots the player position. Stamp it once before issuing the qualifying draw, including when a column first appears in cutout or translucent terrain. Synchronize all active section slots for that column. Later drawable sections look up the same immutable record. Skip previews and Iris shadow passes.

Start with a fixed-width `vec4[256]` std140 block per active region, holding the sampled player position relative to each section origin in XYZ and the column start time in W. A negative start is inactive, with a separate region-wide enable flag for a predictable fast path. 256 slots × 16 bytes is 4 KiB per allocated region. A TBO or a section table keyed by world coordinates is a fallback if uniform binding proves awkward. Compute section-relative offsets on the CPU using precise coordinates before converting to float. Pass elapsed seconds from a monotonic client clock once per render frame, using an epoch relative to the session. Keep all passes on the same sampled clock. For very long sessions, rebase only with no active records or by migrating the table and clock together.

Use squared distance for comparisons if needed, or one length calculation per vertex initially. The shader looks up the record, compares elapsed time with the immutable block deadline, and returns ordinary material sampling when resolved. Retire a column after the maximum possible reveal time. New starts, new section bindings, completion and unload dirty the table, not clock advancement. Keep CPU history and active lists free of per-block records. Extra CPU work should be limited to first submissions and lifecycle changes plus constant-time draw setup. A bounded first-submission scan can run while unstarted geometry is pending. Filter empty, culled and never-drawn sections. Inspect actual command appends during the prototype so a section skipped by face/geometry culling cannot start a clock. Block resolve remains monotonic even if the player moves away, remeshes the section, changes view distance or toggles the mod.

On disable, clear pending state and mark those encounters consumed. On resource reload, renderer recreation, dimension switch, or shader mode switch, retire old region slots and cancel pending animation. A packet refresh, coordinate reuse, or renderer rebuild cannot resurrect a cleared entry. Tag the table to the owning region/world generation, clear recycled slots before they can be referenced, and preserve seen history through renderer and dimension changes. At disconnect, release history and GL resources. Perform GL allocation, uploads and deletion only on the rendering thread. Workers read immutable snapshots.

### 4. Remap texture sampling in place

**Proposed.** In GLSL, use the meta word's owner position and Sodium section ID to compute a stable phase/candidate. Seed the sequence with absolute block coordinates (or a stable per-section seed mixed with the local block index) and the pool. Use the same seed, column epoch and per-frame time for all faces of the same block in a pool. Generate candidate index in the vertex stage. The following relations describe the remap.

```text
spriteLocalUV = (originalAtlasUV - sourceMin) / sourceSize
candidateAtlasUV = candidateMin + spriteLocalUV * candidateSize
```

Use Sodium's existing UV decode and bias-corrected atlas UV as the source for this conversion. Keep its original coordinates for all ordinary samples. For safe in-sprite coordinates, the affine mapping preserves orientation, mirroring, cropped subrectangles and the pixel layout on rotated or partial models. For edge texels, handle precision/atlas gutters in the mapped sprite with an appropriate inset. Avoid blanket clamping before gradient computation or accidentally double-applying the source sprite's UV shrink. Compare default and HD pack mip edges and slanted faces. If a quad crosses a sprite boundary or intentionally relies on custom UV wrapping, leave it alone.

- **Opaque path.** Select the original or candidate atlas coordinates at the vertex stage and interpolate that UV. Use the existing single fragment sample and material mip bias. Fully opaque candidates are required for this path. Preserve the existing color/AO and lightmap multiplication.
- **Transparent path.** Keep the original fragment sample at the original UV and with the original sampler/mip bias. When pending, sample the alternative RGB and reuse the original alpha for discard, blend and framebuffer output. Multiply by the same per-vertex color and keep render pass, sorting and depth behavior intact. Candidate alpha is used to qualify membership in the transparent pool. Original alpha defines the rendered silhouette and opacity. Check whether transparent candidate texels need RGB edge dilation or selection rules for stable color in low-alpha pixels. Prefer an atlas candidate whose RGB is usable over its whole rect.
- Compute gradients before a per-primitive divergent fragment branch. With `textureGrad`, preserve original sample behavior exactly and derive candidate gradients from remapped UV; account for candidate mip bias without changing the source alpha sampler. Test the implementation on Mesa and with texture mipmaps both off and on. Hoist candidate selection and metadata reads out of the fragment loop. If the driver still issues both samples for all fragments, specialize active transparent draws or use a region-wide fast path and remeasure. [GLSL sampler derivatives][gl-sampler]

Keep `gl_Position`, source vertex light/color, fog distance, projection, face normals, render pass flags and indices untouched. Preserve the original atlas binding and sampler state. No additional terrain draws should be necessary. For inactive regions the shader should take the ordinary path without per-vertex sprite table reads, candidate selection or extra fragments. An inactive branch still carries the widened vertex format until the renderer is recreated. Measure that steady cost explicitly before committing to the representation.

## Implementation hook map

Names below are verified source anchors. The proposed injection choices require a compile/run spike. Use narrow selectors and verify match counts. Apply optional Mixin groups via `IMixinConfigPlugin.shouldApplyMixin` using version/profile checks and lazy references to optional backend classes. Use Loom to map Minecraft types appearing in descriptors. A Sodium-owned class name can be stable across obfuscation while a Minecraft type in one of its descriptors still needs correct remapping.

| Responsibility | Pinned anchor | Proposed integration |
| --- | --- | --- |
| Session and packet receipt | Fabric `ClientChunkEvents`, `ClientWorldEvents`, `ClientPlayConnectionEvents`. Yarn `ClientChunkManager.loadChunkFromPacket`. | Register normal callbacks. Listen for first receipt, unload, world replacement and disconnect. Guard null/duplicate events and order relative to section submission. |
| Catalog reload | Yarn `SpriteAtlasTexture.upload(SpriteLoader.StitchResult)`, `SpriteAtlasTexture.getSprite(Identifier)`, `Sprite.getContents()`, `SpriteContents` and Fabric `SpriteFinder.get/find`. | Observe successful upload of the block atlas and publish its catalog before accepting new terrain. Capture the catalog epoch at task scheduling. If a resource reload listener is used, verify ordering relative to atlas apply and renderer reload. |
| Sodium meshing context | `ChunkBuilderMeshingTask.execute`, `BlockRenderer.renderModel`, `BlockRenderer.processQuad`, `BlockRenderer.bufferQuad`. The latter calls `quad.sprite(...)` and `ChunkMeshBufferBuilder.push(...)`. | Put the metadata at the final quad write, after the sprite and effective pass are known. Prefer wrapping the per-quad push site or a narrowly scoped capture. Use an accessor for the renderer's current owner position where needed. |
| Sodium fluids and direct consumers | `DefaultFluidRenderer.render/writeQuad` path to `ChunkMeshBufferBuilder.push`; `ChunkVertexConsumer` is a separate push path. | Thread the actual fluid sprite and owner through the reusable liquid quad carrier or capture at the enclosing emission call. Initialize neutral metadata for unknown/custom emissions. Test waterlogged blocks, flowing surfaces, and custom handlers. |
| Sodium CPU/GPU vertex layout | `ChunkMeshFormats.COMPACT`, `CompactChunkVertex`, `ChunkVertexEncoder.write`, `ChunkVertexEncoder.Vertex`, `GlVertexFormat`, `VertexFormatAttribute`. | Use a custom `ChunkVertexType` preserving the compact base fields. Claim a free unsigned integer attribute index (stock slots 0–3 are used). A prototype may call the existing encoder and interleave a word with an overlap-safe backwards expansion into the 24-byte layout. Verify that any bulk copy is safe for overlap or use value loads/stores. Benchmark CPU encode overhead before keeping this approach. |
| Sodium format and stride agreement | `RenderSectionManager.<init>` passes the format to `DefaultChunkRenderer` and `ChunkBuilder`. `ChunkBuildBuffers` creates builders for that type. `RenderRegion.DeviceResources.<init>` separately reads the format for arena stride. `DefaultChunkRenderer.createRegionTessellation` uses vertex-format shader bindings. | Select the same effective type at all three constructor use sites. Use per-renderer construction-time selection and explicit checks on encoder, arena and VAO stride. Audit offset scaling, base-vertex arithmetic, buffer relocation and sorted index updates. Do not mix 20-byte and 24-byte geometry in one arena. |
| Sodium shaders | `ShaderChunkRenderer.compileProgram/createShader`, `ShaderLoader.getShaderSource/loadShader`, `ShaderParser`, `ChunkShaderOptions.constants`, `DefaultShaderInterface`. | Wrap source loading for the exact Sodium terrain assets and assert unique insertion anchors, retaining original includes/defines. Bind the extra attribute explicitly through the program or a tested GLSL layout. Add uniform handles to the regular program interfaces. Build both active and baseline behavior paths with staged validation. |
| Sodium draw, region and cleanup | `RenderSectionManager.processChunkBuildResults/uploadChunks`, `RenderRegionManager.uploadResults`, `DefaultChunkRenderer.fillCommandBuffer/render` before `executeDrawBatch`, `RenderRegion.delete`, `ShaderChunkRenderer.end/delete`. | Confirm geometry acceptance before activating a section. In active-region draws, supply frame time and timing buffer and update dirty entries. Restore texture units, uniform-buffer bindings and program state at normal pass teardown. Release buffer ownership with the region/world. |
| Vanilla-only adapter | Yarn `SectionBuilder.build`, `ChunkBuilder.BuiltChunk.RebuildTask.run`, `BlockRenderManager.renderBlock/renderFluid`, `WorldRenderer.renderLayer`, `GameRenderer.loadPrograms`, `RenderLayer.getSolid/getCutout/getCutoutMipped/getTranslucent`. | Separate implementation. Capture equivalent per-quad metadata at terrain mesh emission. Propagate a terrain-only extended format through allocation, upload and translucent sorting. Route only the terrain passes to compatible core programs. Vanilla and Sodium must select exclusive adapters. |

[Sodium vertex and shader definitions][sodium-format] · [Sodium program initialization][sodium-program] · [Sodium meshing source][sodium-mesh] · [Sodium region uploads][sodium-upload] · [Yarn section build][vanilla-builder] · [Yarn vanilla rebuild task][vanilla-rebuild] · [Yarn block render dispatch][vanilla-dispatch]

## Iris compatibility and fallback

**Verified.** The inspected Iris JAR and Sodium JAR accept one another through their metadata. Iris's source near the 1.8.8 release shows `MixinShaderChunkRenderer` replacing the compile call during `begin` with an Iris program and framebuffer when its rendering pipeline supplies them. `SodiumPrograms` constructs solid, cutout, translucent and shadow variants and invokes `TransformPatcher.patchSodium`. `MixinRenderSectionManager` also substitutes the Iris world vertex type for builder and renderer, and `MixinRenderRegionArenas` coordinates stride. Iris can use its own extended terrain attributes. The supported API `IrisApi.getInstance().isShaderPackInUse()` detects pack activity. It does not expose a generic hook for arbitrary atlas sample replacement. The 1.8.8 release JAR contains the documented Sodium compatibility classes. The linked Git commit `25d756f9c773879fb50e59626e5dd7f5bba1348f` is a contemporaneous 1.8.8 source snapshot, with no release tag match asserted. [Iris public API][iris-public] · [Iris Sodium Mixins][iris-mixins] · [Iris terrain programs][iris-program] · [Release metadata][iris-api]

| Configuration | Plan and release gate |
| --- | --- |
| Sodium 0.6.13 alone | Implement first and deliver the full rendering effect for supported terrain. Fail closed if capability probing, shader link, attributes or stride agreement fail. |
| Sodium 0.6.13 + Iris 1.8.8, shaders off | First prove launch and clean pass-through by disabling format-changing hooks when Iris is present. For effect support, explicitly compose with Iris's effective compact format selection on all three initialization sites and verify Sodium's ordinary program is the active one. Test both launch-time setting and toggling a pack. Claim effect support only after that matrix passes. |
| Sodium 0.6.13 + Iris 1.8.8, shaders on | First release behavior is reliable pass-through. A future adapter must work with the Iris-selected layout and shader programs, including shadow/depth, lightmap, normal/specular maps, PBR and custom material rules. Use a pack allowlist after validation. |
| Fabric without Sodium | Pass-through for the initial implementation. Vanilla terrain support requires its own adapter and performance validation. No renderer-specific classes may load in this profile. |
| Unknown Sodium/Iris builds or other terrain replacement | Disable the effect cleanly and log the detected backend and version once. Check common conflicts, including Chunks Fade In and alternate renderer mods, with a specific test matrix. |

With shaders active, substituting a pack's generic UV varying can also shift normal/specular textures, lightmap calculations, material masks or animation. A pack that samples the atlas multiple times or reconstructs material from IDs may bypass a single replacement site. Prototype narrowly scoped albedo sampling in the transformed terrain programs, preserving original UV for all other lookups. Keep original alpha in every pass that writes depth or shadows. Test both regular and cutout/translucent variants plus optional geometry/tessellation stages that must forward new varyings. If repeatable support is needed for a specific pack, use explicit integration points in that pack or a validated transform. Avoid advertising support across arbitrary packs.

When shader compile/link validation fails during creation, choose a coherent ordinary backend and preserve vanilla rendering. If failure happens after an extended-format renderer exists, sustain an ordinary-looking shader that still reads the existing layout or recreate the renderer once with the ordinary format. A disabled boolean alone cannot repair a stride mismatch. Validate negative branches with deliberately unavailable capabilities and malformed shader anchors.

## Alternatives and known challenges

| Approach | Benefits | Trade-off and decision |
| --- | --- | --- |
| One-time exact owner/sprite metadata + shader sampling | Native draw order, exact block ownership and sprite-local UV, bounded CPU work independent of texture cycles. | Main approach. Verify the wider stride and encoder overhead. |
| Stock vertex format + shader infers ownership and source from positions and a texture-atlas lookup | Low initial integration effort and no stride expansion. Useful for comparing visual cost on full cubes. | Face vertices straddle cell boundaries. Offset foliage, partial models, fluids, and custom quads make ownership ambiguous. An atlas reverse lookup may cost more than explicit metadata. Suitable as a temporary full-cube experiment. |
| Active-only sidecar buffer or special mesh stream | Can spare historic geometry the wider stride. Per-quad data can be smaller if indexing is reliable. | Requires stable vertex/primitive indexing across region base-vertex offsets, arena relocation, multiple face groups, sorted translucent indices and Iris modes. Splitting draws can increase CPU work. Consider only if the 24-byte design misses performance targets. |
| One optional retirement rebuild after animation | Can drop the extended format for expired sections if the renderer supports separate streams/layouts. | Significant allocator and batching complexity, plus a deferred meshing burst. Consider only after measuring bandwidth and idle cost. |
| Coroutine or tick-driven model/FRAPI sprite replacement | Convenient for a visual prototype and normal model lighting at each bake. | Each texture phase needs new terrain UVs/meshes. Causes CPU/worker churn, uploads and visible backlog. |
| Animate or overwrite the shared block atlas | Rendering work is small once each tile has been updated. | A tile is global. Updates affect historical chunks, item rendering, and other users of a sprite, and cannot choose independently by block. |
| Second-pass terrain overlay or screen-space post effect | Useful for stylized chunk reveal demonstrations. | Redraws or needs extra buffers. Color/depth alone lack source-sprite UV, original alpha, and block identity. Fragile through translucency. |
| Anomaly-style block entity, entity, or substitute geometry | Straightforward to demonstrate with a few cells. | Causes per-block CPU work and changes geometry/material behavior. Excluded from the terrain design. |

The primary correctness risks are cross-sprite UVs, atlas-generation mismatches, changing the link or binding layout underneath a renderer, and different alpha behavior after pass downgrade. The primary performance risks are extra vertex bandwidth, extra fragment sampling on transparent overdraw, dirty-buffer uploads and GL cache synchronization. Region data is small but can stall when updated during use. Compare a dirty-subrange update with orphaning or a small ring of buffers before adopting more complex streaming. Check GL limits and actual renderer capabilities at launch. Intel lists 24 EUs and OpenGL 4.5 for the N5100, but Mesa version, active GPU and context determine what is available in practice. GLSL 330, buffer textures and UBOs cover the proposed data path without compute shaders, SSBOs, geometry shaders or bindless textures. [Intel specification][intel] · [OpenGL 3.3 core spec][gl-spec]

## Implementation roadmap

1. **Freeze the baseline.** Create the Fabric 1.21.1 / Java 21 skeleton with only the required Fabric API and client entrypoint. Resolve the pins and save a reproducible launch profile. Validate `runClient` with plain Fabric, Sodium alone and the pinned Iris pair. Use a minimal map containing opaque cubes, tinted blocks, transparent glass, foliage, partial models and fluids.
2. **Prove hook and shader linkage.** On Sodium alone, perturb one existing atlas sample for a known marked region without modifying geometry. Verify all render passes and pass-through, and record emitted shader and attribute diagnostics. Gate the Mixins by renderer profile. Confirm compatibility fallback on a deliberate source mismatch.
3. **Prove vertex layout and worker handoff.** Extend the compact format by one integer, feed a fixed visible/debug marker, and check stride consistency through builder, arena, multi-draw and translucent sorting. Validate face ownership across negative coordinates, dimension height, region boundaries and offset models. Compare idle and meshing performance before implementing animation.
4. **Build the catalog and implement the remap.** Validate alpha from real pack data, ensure a stable source rectangle per eligible quad, implement the opaque one-sample path, then add strict original-alpha sampling for cutout and translucent passes. Compare rendered fixtures with reference captures, including animated source sprites, rotations, cropped UVs, UV seams and mip levels.
5. **Implement lifetime and reveal.** Wire encounter history, pending column start on first submission, section tables, a stable player anchor, coarse phase updates, and maximum lifetime cleanup. Test repeated packets, unload/reload, teleport, block updates and repeated renderer reloads. Instrument mesh builds, region data uploads, active columns, mesh bytes and effect-only draw calls.
6. **Bring up broader terrain coverage.** Tag vanilla model inputs arriving through Sodium's FRAPI path, special materials with proven alpha behavior, and vanilla still/flowing fluid faces. Bypass unknown providers and custom renderers. Confirm source tint, translucency sorting and waterlogged-block cases. Stress a modpack with custom UV and texture emissions.
7. **Finish low-end profiling and compatibility.** Measure active and steady-state overhead on the target laptop. Fix regressions before adding Iris-shaders-off support. Test Iris installation, pack toggles, dimension changes and graphics-mode changes. Preserve ordinary rendering with active packs and missing/unknown backends. Optionally prototype one Iris pack integration or a vanilla-only adapter after the first path meets its budget.
8. **Package acceptance evidence.** Record exact dependency JARs, JVM, Mesa driver, settings, reproduction routes, screenshots and measurements. Advertise the configurations with passing evidence.

## N5100 performance testing

**Proposed target environment.** Test the Acer Extensa 215-32 on Arch Linux with Intel Jasper Lake UHD, using Mesa hardware rendering. Capture `glxinfo -B` or the game's effective GL renderer and `java -version`. Record Mesa/kernel, Java/JVM flags, power profile, CPU temperatures, memory setup, Minecraft video settings, monitor resolution and shader state. Keep AC power and a stable thermal baseline. Use built-in 1600×900 as the primary run and 1920×1080 as a second workload. Start with 8 chunks render distance, 5 simulation distance, VSync off and uncapped FPS, then repeat representative runs capped at 60 FPS. Test 12 chunks for stress. Record mipmap levels, graphics mode and Sodium translucent sort settings. Use identical render settings per comparison.

| Scenario | Reproducible route and signal |
| --- | --- |
| Idle steady state | Fixed pose at a dense terrain overlook after all deadlines and mesh uploads expire. Measure format overhead and verify the activity counters return to zero. |
| Traversal of pregenerated chunks | Same saved-world copy and repeatable camera/input path in fresh sessions. Isolates renderer and loading behavior from first-generation worldgen. Include a sustained fast flight and a sudden turn toward arriving chunks. |
| First generation and teleports | Repeat with fresh region data from the same world seed. Capture upload burst peaks and 10–30 seconds after each teleport. Record integrated-server load separately from the pregenerated route. |
| Transparency stress | Traverse a fixture with layered glass, leaf canopies, cutout plants, water, waterlogged blocks and adjacent solid terrain. Split opaque-only, transparent-only and both-pool measurements. Test both near-ground overdraw and a long view. |
| Resource pack and compatibility | Default textures, a 32× or 64× pack, animated textures and unusual UV models. Force atlas reloads, dimension travel, view-distance changes and pack on/off toggles. Include an active Iris pack for pass-through verification. |

Measure plain Sodium, Reality Pending installed but bypassing the adapter, the selected 24-byte adapter with all chunks resolved, and the adapter actively animating. Use separate runs or a reliably reset backend for each mode. Warm up 30–60 seconds. Capture at least five paired 60–120 second runs per primary scenario in alternating order. Log realistic intervals with active-effect fractions. Compute median and p95/p99 frame times and count frames above 33.3 ms and 50 ms. Optionally report 1% lows with the aggregation method documented. Keep steady-state and traversal metrics separate. Collect process RSS, native upload/arena byte counts, GC, queue depth, geometry rebuild and vertex upload counts, and per-region metadata upload counts/bytes. Use Java Flight Recorder for render and mesh-worker cost, or an equivalent profiler. Use asynchronous OpenGL elapsed-time queries in an instrumented profile for terrain pass GPU time, checking result availability from later frames to avoid waiting. Overlay captures or GPU diagnostics can perturb results, so run those separately. [OpenGL query objects][gl-query]

### Acceptance criteria

All thresholds below are proposed engineering gates, pending a benchmark on the target machine.

- **Visual and state correctness.** Each eligible face selects from the intended one of two pools. Air never draws or enters a pool. Verify on stone, leaves, glass and water, mixed-material models, partial/rotated/offset models, and negative coordinates. Both regular and flowing fluids qualify in the completed terrain backend. Verify position-seeded discrete phases and the nearer-before-farther order for a common start. Moving away, remeshing, returning to a column and replaying its packet never reactivate a resolved face. A fresh session can show the effect again.
- **Rendering invariants.** Geometry, indices, culling, layers, alpha and light inputs agree with the baseline. Compare high-contrast alpha masks and translucent overlap in captured fixtures. Compare resolved terrain to the matching baseline frame, allowing capture differences from normal effects such as time-of-day, animated sprites and particles. Collision, ray hits, gameplay and server state agree. Resource packs and world changes leave no stale atlas coordinates.
- **No animation churn.** On static, already meshed terrain the animation adds zero terrain mesh builds, zero vertex reuploads after initial geometry, zero extra terrain draws and zero new per-block objects or entity renderers. Timing table writes track starts/ends/lifecycle rather than animation phases. After quiescence, metadata uploads stop and instrumentation shows no growth across repeated world and renderer switches.
- **Target laptop.** At 1600×900 and 8 chunks with Sodium, median idle frame time regresses by at most 5% and p95 by at most 10% versus baseline. On pregenerated traversal, p95 regresses by at most 15% and p99 by at most 25%. A baseline at or above 60 FPS should not develop frequent effect-driven frames above 33.3 ms. Include actual measured deltas, and present 1080p and transparency-heavy results separately. If the transparent sample path dominates, tune concurrent active-region count or effect distance without changing either pool or restarting resolved columns, then retest. If a budget is needed, admit or skip whole new columns once and record the skip rate. Reduce scope only after quantifying the effect on ordinary travel.
- **Compatibility.** Fabric-only, the pinned Sodium backend, Iris present with packs off, and Iris with a pack enabled all launch and preserve terrain rendering. Record where the effect itself works versus where rendering falls back. Test the format-selection boundaries with repeated pack toggles and resource rebuilds, including graceful behavior on an unknown backend version. A working stock Sodium path with Iris fallback is a valid first milestone. Advertise Iris effect support only after its dedicated gate passes.

## Source index

The pinned source URLs are preferred over moving project pages for exact class and shader details. Display-version metadata and dependency constraints refer to the specific releases above.

[mc]: https://piston-meta.mojang.com/v1/packages/dfd8a7b2515a97eeea2c32af7645bc7794911eec/1.21.1.json
[eula]: https://www.minecraft.net/en-us/eula
[loader]: https://github.com/FabricMC/fabric-loader/tree/0.17.2
[loader-meta]: https://maven.fabricmc.net/net/fabricmc/fabric-loader/0.17.2/fabric-loader-0.17.2.json
[mixin]: https://github.com/SpongePowered/Mixin
[extras]: https://github.com/LlamaLad7/MixinExtras
[loom-maven]: https://maven.fabricmc.net/net/fabricmc/fabric-loom/1.10.5/fabric-loom-1.10.5.pom
[loom-module]: https://maven.fabricmc.net/net/fabricmc/fabric-loom/1.10.5/fabric-loom-1.10.5.module
[loom]: https://github.com/FabricMC/fabric-loom/blob/dev/1.10/LICENSE
[yarn-maven]: https://maven.fabricmc.net/net/fabricmc/yarn/1.21.1%2Bbuild.3/
[yarn]: https://maven.fabricmc.net/docs/yarn-1.21.1%2Bbuild.3/
[yarn-src]: https://github.com/FabricMC/yarn
[fabric-api]: https://modrinth.com/mod/fabric-api/version/Nlt8gI9z
[fabric-src]: https://github.com/FabricMC/fabric/tree/a4064d45e19e314f5a5407e496433fd03a073123
[fabric-chunk]: https://github.com/FabricMC/fabric/blob/a4064d45e19e314f5a5407e496433fd03a073123/fabric-lifecycle-events-v1/src/client/java/net/fabricmc/fabric/mixin/event/lifecycle/client/ClientChunkManagerMixin.java
[fabric-world]: https://github.com/FabricMC/fabric/blob/a4064d45e19e314f5a5407e496433fd03a073123/fabric-lifecycle-events-v1/src/client/java/net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientWorldEvents.java
[fabric-connection]: https://github.com/FabricMC/fabric/blob/a4064d45e19e314f5a5407e496433fd03a073123/fabric-networking-api-v1/src/client/java/net/fabricmc/fabric/api/client/networking/v1/ClientPlayConnectionEvents.java
[fabric-sprite]: https://github.com/FabricMC/fabric/blob/a4064d45e19e314f5a5407e496433fd03a073123/fabric-renderer-api-v1/src/client/java/net/fabricmc/fabric/api/renderer/v1/model/SpriteFinder.java
[fabric-shader]: https://github.com/FabricMC/fabric/blob/a4064d45e19e314f5a5407e496433fd03a073123/fabric-rendering-v1/src/client/java/net/fabricmc/fabric/api/client/rendering/v1/CoreShaderRegistrationCallback.java
[sodium]: https://modrinth.com/mod/sodium/version/u1OEbNKx
[sodium-src]: https://github.com/CaffeineMC/sodium/tree/8672650501117e72f5a809867092378fb5bc908a
[sodium-compact]: https://github.com/CaffeineMC/sodium/blob/mc1.21.1-0.6.13/common/src/main/java/net/caffeinemc/mods/sodium/client/render/chunk/vertex/format/impl/CompactChunkVertex.java
[sodium-glsl]: https://github.com/CaffeineMC/sodium/tree/mc1.21.1-0.6.13/common/src/main/resources/assets/sodium/shaders
[sodium-pipeline]: https://github.com/CaffeineMC/sodium/tree/mc1.21.1-0.6.13/common/src/main/java/net/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline
[sodium-region]: https://github.com/CaffeineMC/sodium/blob/mc1.21.1-0.6.13/common/src/main/java/net/caffeinemc/mods/sodium/client/render/chunk/region/RenderRegion.java
[sodium-renderer]: https://github.com/CaffeineMC/sodium/blob/mc1.21.1-0.6.13/common/src/main/java/net/caffeinemc/mods/sodium/client/render/chunk/DefaultChunkRenderer.java
[sodium-format]: https://github.com/CaffeineMC/sodium/tree/mc1.21.1-0.6.13/common/src/main/java/net/caffeinemc/mods/sodium/client/render/chunk/vertex/format
[sodium-program]: https://github.com/CaffeineMC/sodium/blob/mc1.21.1-0.6.13/common/src/main/java/net/caffeinemc/mods/sodium/client/render/chunk/ShaderChunkRenderer.java
[sodium-mesh]: https://github.com/CaffeineMC/sodium/blob/mc1.21.1-0.6.13/common/src/main/java/net/caffeinemc/mods/sodium/client/render/chunk/compile/tasks/ChunkBuilderMeshingTask.java
[sodium-upload]: https://github.com/CaffeineMC/sodium/blob/mc1.21.1-0.6.13/common/src/main/java/net/caffeinemc/mods/sodium/client/render/chunk/region/RenderRegionManager.java
[iris]: https://modrinth.com/mod/iris/version/zsoi0dso
[iris-api]: https://api.modrinth.com/v2/version/zsoi0dso
[iris-src]: https://github.com/IrisShaders/Iris/tree/25d756f9c773879fb50e59626e5dd7f5bba1348f
[iris-public]: https://github.com/IrisShaders/Iris/blob/25d756f9c773879fb50e59626e5dd7f5bba1348f/common/src/api/java/net/irisshaders/iris/api/v0/IrisApi.java
[iris-mixins]: https://github.com/IrisShaders/Iris/tree/25d756f9c773879fb50e59626e5dd7f5bba1348f/common/src/main/java/net/irisshaders/iris/compat/sodium/mixin
[iris-program]: https://github.com/IrisShaders/Iris/blob/25d756f9c773879fb50e59626e5dd7f5bba1348f/common/src/main/java/net/irisshaders/iris/pipeline/programs/SodiumPrograms.java
[modmenu]: https://modrinth.com/mod/modmenu/version/YIfqIJ8q
[indium]: https://modrinth.com/mod/indium
[satin]: https://modrinth.com/mod/satin-api/version/Tq9qJzQz
[satin-src]: https://github.com/Ladysnake/Satin
[glsl-transformer]: https://github.com/douira/glsl-transformer/blob/v2.0.1/LICENSE
[cfi]: https://modrinth.com/mod/chunks-fade-in/version/2fy935Zy
[cfi-src]: https://github.com/kerudion/chunksfadein/tree/v3.0.26-1.21
[cfi-v6]: https://github.com/kerudion/chunksfadein/tree/v3.0.26-1.21/common/src/sodium_v6/java/com/koteinik/chunksfadein/compat/sodium/v6/mixin/ext
[cfi-core]: https://github.com/kerudion/chunksfadein/tree/v3.0.26-1.21/common/src/main/java/com/koteinik/chunksfadein
[cfi-iris]: https://github.com/kerudion/chunksfadein/tree/v3.0.26-1.21/common/src/main/java/com/koteinik/chunksfadein/compat/iris
[bop]: https://modrinth.com/mod/biomes-o-plenty/version/fhyqphwv
[bop-src]: https://github.com/Glitchfiend/BiomesOPlenty/blob/32ec5f0a17c2101802fc0458f3c6ea85052f70fb/LICENSE
[bop-block]: https://github.com/Glitchfiend/BiomesOPlenty/blob/32ec5f0a17c2101802fc0458f3c6ea85052f70fb/common/src/main/java/biomesoplenty/block/AnomalyBlock.java
[bop-be]: https://github.com/Glitchfiend/BiomesOPlenty/blob/32ec5f0a17c2101802fc0458f3c6ea85052f70fb/common/src/main/java/biomesoplenty/block/entity/AnomalyBlockEntity.java
[bop-renderer]: https://github.com/Glitchfiend/BiomesOPlenty/blob/32ec5f0a17c2101802fc0458f3c6ea85052f70fb/common/src/main/java/biomesoplenty/client/renderer/AnomalyRenderer.java
[vanilla-builder]: https://maven.fabricmc.net/docs/yarn-1.21.1%2Bbuild.3/net/minecraft/client/render/chunk/SectionBuilder.html
[vanilla-world]: https://maven.fabricmc.net/docs/yarn-1.21.1%2Bbuild.3/net/minecraft/client/render/WorldRenderer.html
[vanilla-rebuild]: https://maven.fabricmc.net/docs/yarn-1.21.1%2Bbuild.3/net/minecraft/client/render/chunk/ChunkBuilder.BuiltChunk.RebuildTask.html
[vanilla-dispatch]: https://maven.fabricmc.net/docs/yarn-1.21.1%2Bbuild.3/net/minecraft/client/render/block/BlockRenderManager.html
[vanilla-sprite]: https://maven.fabricmc.net/docs/yarn-1.21.1%2Bbuild.3/net/minecraft/client/texture/Sprite.html
[vanilla-spritecontents]: https://maven.fabricmc.net/docs/yarn-1.21.1%2Bbuild.3/net/minecraft/client/texture/SpriteContents.html
[intel]: https://www.intel.com/content/www/us/en/products/sku/212329/intel-celeron-processor-n5100-4m-cache-up-to-2-80-ghz/specifications.html
[gl-spec]: https://registry.khronos.org/OpenGL/specs/gl/glspec33.core.pdf
[gl-buffer]: https://wikis.khronos.org/opengl/Buffer_Texture
[gl-sampler]: https://wikis.khronos.org/opengl/Sampler_(GLSL)
[gl-query]: https://wikis.khronos.org/opengl/Query_Object
