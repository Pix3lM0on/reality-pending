package dev.realitypending.fabric1211.sodium0613;

import dev.realitypending.core.*;
import com.mojang.blaze3d.platform.GlStateManager;
import net.caffeinemc.mods.sodium.client.render.chunk.LocalSectionIndex;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.minecraft.client.texture.SpriteLoader;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.lwjgl.opengl.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/** Render-thread adapter only. Mesh workers read a task's immutable LiveCatalog snapshot. */
public final class SodiumRuntime {
    public static final Logger LOG = LoggerFactory.getLogger("Reality Pending");
    public static volatile LiveCatalog catalog;
    private static final AnimationSession SESSION = new AnimationSession(AnimationSettings.DEFAULT);
    private static final Map<RenderRegion, SearchRegion> REGIONS = new IdentityHashMap<>();
    private static final Map<Integer, Uniforms> PROGRAMS = new HashMap<>();
    private static final Long2ObjectOpenHashMap<Admission> ADMISSIONS = new Long2ObjectOpenHashMap<>();
    private static final int[] BUFFERS = new int[2];
    private static final int[] TEXTURES = new int[2];
    private static boolean connected;
    private static boolean failed;
    private static long generation;
    private static final FixedSearchClock CLOCK = new FixedSearchClock(AnimationSettings.DEFAULT.updatesPerSecond());
    private static int emptySearchBuffer, emptySearchTexture;
    private static long frameNanos;
    private static boolean reportedDraw;
    private static boolean passCatalogBound;
    private static int inactiveTimingBuffer;
    private static Uniforms passUniforms;
    private static int passTimingBuffer;
    public static long timingUploads;

    private SodiumRuntime() { }

    public static void connect() {
        SESSION.connect(); ADMISSIONS.clear(); connected = true;
        CLOCK.reset(); reportedDraw = false;
    }

    public static void disconnect() {
        connected = false; SESSION.disconnect(); ADMISSIONS.clear(); releaseGpu();
    }

    public static void cancel() {
        SESSION.cancelPending(); ADMISSIONS.clear(); CLOCK.reset(); releaseTiming();
    }

    public static void uploaded(SpriteLoader.StitchResult stitched) {
        cancel(); releaseGpu();
        catalog = LiveCatalog.build(++generation, stitched);
        LOG.info("Reality Pending atlas {}: {} source sprites, {} opaque and {} transparent candidates",
                generation, catalog.metadata.sourceCount(), catalog.metadata.candidates(TexturePool.OPAQUE).size(),
                catalog.metadata.candidates(TexturePool.TRANSPARENT).size());
    }

    public static void received(String dimension, int x, int z) {
        ColumnKey key = new ColumnKey(dimension, x, z);
        if (SESSION.chunkReceived(key, ready())) ADMISSIONS.put(key.packedPosition(), new Admission(key));
    }

    public static void unloaded(String dimension, int x, int z) {
        SESSION.chunkUnloaded(new ColumnKey(dimension, x, z));
        long packed = ((long) x << 32) | (z & 0xffff_ffffL);
        Admission admission = ADMISSIONS.get(packed);
        if (admission != null && admission.key.dimension().equals(dimension)) ADMISSIONS.remove(packed);
        // Consume visible slots immediately; recycled section slots must never inherit an old clock.
        for (var entry : REGIONS.entrySet()) {
            RenderRegion region = entry.getKey();
            for (int slot = 0; slot < 256; slot++) {
                if (region.getChunkX() + LocalSectionIndex.unpackX(slot) == x
                        && region.getChunkZ() + LocalSectionIndex.unpackZ(slot) == z) entry.getValue().clear(slot);
            }
        }
    }

    public static void frame(PlayerAnchor anchor) {
        if (!connected) return;
        frameNanos = System.nanoTime();
        SESSION.beginFrame(frameNanos, anchor);
        CLOCK.advance(frameNanos, anchor, (start, end, player) -> {
            for (SearchRegion region : REGIONS.values()) region.advance(start, end, player);
        });
        for (SearchRegion region : REGIONS.values()) if (!region.hasPending()) region.deleteGpu();
    }

    public static boolean ready() { return connected && AdapterGate.extended && !failed && catalog != null; }
    public static long generation() { return catalog == null ? -1 : catalog.metadata.generation(); }

    /** Called only when a section really appended draw commands, after Sodium's face mask checks. */
    public static void submitted(RenderRegion region, int slot) {
        if (!ready() || frameNanos == 0 || ADMISSIONS.isEmpty()) return;
        int x = region.getChunkX() + LocalSectionIndex.unpackX(slot);
        int z = region.getChunkZ() + LocalSectionIndex.unpackZ(slot);
        Admission admission = ADMISSIONS.get(((long) x << 32) | (z & 0xffff_ffffL));
        if (admission == null) return;
        if (admission.animation == null) admission.animation = SESSION.terrainSubmitted(admission.key);
        ColumnEncounter animation = admission.animation;
        if (animation == null) return;
        SearchLayout layout = ((SectionLayoutAccess) region.getSection(slot)).rp$layout();
        if (layout == null || layout.size() == 0) return;
        SearchRegion timing = REGIONS.computeIfAbsent(region, ignored -> new SearchRegion());
        timing.set(slot, region, layout);
        if (!reportedDraw) { reportedDraw = true; LOG.info("Reality Pending: first terrain reveal submitted"); }
    }

    public static void regionDeleted(RenderRegion region) {
        SearchRegion timing = REGIONS.remove(region);
        if (timing != null) timing.delete();
    }

    public static void rendererDeleted() {
        cancel(); releaseGpu();
    }

    public static void disable(RuntimeException failure) {
        failed = true; cancel();
        LOG.warn("Reality Pending: animation disabled; retaining the renderer's existing vertex stride", failure);
    }

    public record PassState(int activeTexture, int sourceTexture, int candidateTexture, int searchTexture,
                            int uniformBuffer, long uniformOffset, long uniformSize, int genericUniformBuffer) { }

    public static PassState beginPass() {
        if (!AdapterGate.extended) return null;
        passCatalogBound = false;
        passUniforms = null;
        passTimingBuffer = -1;
        // Sodium and vanilla post-processing use this cache. Raw glActiveTexture here would
        // leave it stale when Sodium changes units inside this pass, corrupting later binds.
        int active = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 8);
        int source = GL11.glGetInteger(GL31.GL_TEXTURE_BINDING_BUFFER);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 9);
        int candidate = GL11.glGetInteger(GL31.GL_TEXTURE_BINDING_BUFFER);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 10);
        int search = GL11.glGetInteger(GL31.GL_TEXTURE_BINDING_BUFFER);
        GlStateManager._activeTexture(active);
        return new PassState(active, source, candidate, search, GL30.glGetIntegeri(GL31.GL_UNIFORM_BUFFER_BINDING, 7),
                GL32.glGetInteger64i(GL31.GL_UNIFORM_BUFFER_START, 7), GL32.glGetInteger64i(GL31.GL_UNIFORM_BUFFER_SIZE, 7),
                GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING));
    }

    public static void endPass(PassState state) {
        if (state == null) return;
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 8); GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, state.sourceTexture());
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 9); GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, state.candidateTexture());
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 10); GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, state.searchTexture());
        if (state.uniformBuffer() == 0) GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, 7, 0);
        else GL30.glBindBufferRange(GL31.GL_UNIFORM_BUFFER, 7, state.uniformBuffer(), state.uniformOffset(), state.uniformSize());
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, state.genericUniformBuffer());
        GlStateManager._activeTexture(state.activeTexture());
    }

    /** The program is already bound by Sodium here, immediately before the existing region multi-draw. */
    public static void bindRegion(RenderRegion region) {
        if (!AdapterGate.extended) return;
        if (passUniforms == null) {
            int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
            passUniforms = PROGRAMS.computeIfAbsent(program, Uniforms::new);
        }
        Uniforms uniforms = passUniforms;
        if (uniforms.enabled < 0) return; // Compatible baseline shader after a compile failure.
        GL20.glUniform1i(uniforms.enabled, 0);
        try {
            // Active uniform blocks need valid storage even when the runtime branch is disabled.
            // Bind metadata textures once per pass; they never replace Sodium's atlas/light bindings.
            if (!passCatalogBound) {
                ensureCatalogGpu();
                int active = GlStateManager._getActiveTexture();
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 8); GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, TEXTURES[0]);
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 9); GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, TEXTURES[1]);
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 10); GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, emptySearchTexture);
                GlStateManager._activeTexture(active);
                passCatalogBound = true;
            }
            SearchRegion timing = REGIONS.get(region);
            if (!ready() || timing == null || !timing.hasPending()) {
                bindTiming(inactiveTimingBuffer);
                return;
            }
            timing.upload();
            bindTiming(timing.buffer);
            GL20.glUniform1f(uniforms.fraction, CLOCK.fraction(frameNanos));
            int active = GlStateManager._getActiveTexture();
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 10); GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, timing.texture);
            GlStateManager._activeTexture(active);
            GL20.glUniform3i(uniforms.origin, region.getOriginX(), region.getOriginY(), region.getOriginZ());
            GL20.glUniform1i(uniforms.enabled, 1);
        } catch (RuntimeException failure) {
            disable(failure);
            GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, 7, inactiveTimingBuffer);
        }
    }

    private static void bindTiming(int buffer) {
        if (passTimingBuffer == buffer) return;
        GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, 7, buffer);
        passTimingBuffer = buffer;
    }

    private static void ensureCatalogGpu() {
        if (TEXTURES[0] != 0) return;
        int active = GlStateManager._getActiveTexture();
        try {
            if (catalog == null) throw new IllegalStateException("No block atlas catalog");
            if (catalog.metadata.candidates(TexturePool.OPAQUE).size() > 64
                    || catalog.metadata.candidates(TexturePool.TRANSPARENT).size() > 64) throw new IllegalStateException("Pool exceeds 64 entries");
            float[][] data = {catalog.sourceRectangles(), catalog.candidateRectangles()};
            if (emptySearchBuffer == 0) {
                int previous = GL11.glGetInteger(GL31.GL_TEXTURE_BUFFER);
                emptySearchBuffer = GL15.glGenBuffers(); emptySearchTexture = GL11.glGenTextures();
                GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, emptySearchBuffer);
                GL15.glBufferData(GL31.GL_TEXTURE_BUFFER, new float[]{-1, 0, -1, -1}, GL15.GL_STATIC_DRAW);
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 10); GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, emptySearchTexture);
                GL31.glTexBuffer(GL31.GL_TEXTURE_BUFFER, GL30.GL_RGBA32F, emptySearchBuffer);
                GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, previous);
            }
            if (inactiveTimingBuffer == 0) {
                int previousUniform = GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING);
                inactiveTimingBuffer = GL15.glGenBuffers();
                GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, inactiveTimingBuffer);
                GL15.glBufferData(GL31.GL_UNIFORM_BUFFER, 4096L, GL15.GL_STATIC_DRAW);
                GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, previousUniform);
            }
            // GL_TEXTURE_BUFFER is also the core query token for this target's generic buffer binding.
            int previous = GL11.glGetInteger(GL31.GL_TEXTURE_BUFFER);
            try {
                for (int i = 0; i < 2; i++) {
                    BUFFERS[i] = GL15.glGenBuffers(); TEXTURES[i] = GL11.glGenTextures();
                    GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, BUFFERS[i]);
                    GL15.glBufferData(GL31.GL_TEXTURE_BUFFER, data[i], GL15.GL_STATIC_DRAW);
                    GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 8 + i);
                    GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, TEXTURES[i]);
                    GL31.glTexBuffer(GL31.GL_TEXTURE_BUFFER, GL30.GL_RGBA32F, BUFFERS[i]);
                }
            } finally { GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, previous); }
        } finally { GlStateManager._activeTexture(active); }
    }

    private static void releaseTiming() {
        for (SearchRegion timing : REGIONS.values()) timing.delete();
        REGIONS.clear();
    }

    private static void releaseGpu() {
        releaseTiming(); PROGRAMS.clear();
        if (inactiveTimingBuffer != 0) GL15.glDeleteBuffers(inactiveTimingBuffer);
        inactiveTimingBuffer = 0;
        if (emptySearchTexture != 0) GL11.glDeleteTextures(emptySearchTexture);
        if (emptySearchBuffer != 0) GL15.glDeleteBuffers(emptySearchBuffer);
        emptySearchTexture = emptySearchBuffer = 0;
        for (int i = 0; i < 2; i++) {
            if (TEXTURES[i] != 0) GL11.glDeleteTextures(TEXTURES[i]);
            if (BUFFERS[i] != 0) GL15.glDeleteBuffers(BUFFERS[i]);
        }
        Arrays.fill(TEXTURES, 0); Arrays.fill(BUFFERS, 0);
    }

    private static final class SearchRegion {
        final SectionSearch[] sections = new SectionSearch[256];
        final float[] table = new float[1024];
        float[] records = new float[0];
        int buffer, dataBuffer, texture, pendingSections;
        boolean structural = true;

        void set(int slot, RenderRegion region, SearchLayout layout) {
            SectionSearch section = sections[slot];
            if (section == null) {
                section = new SectionSearch(region.getOriginX() + LocalSectionIndex.unpackX(slot) * 16,
                        region.getOriginY() + LocalSectionIndex.unpackY(slot) * 16,
                        region.getOriginZ() + LocalSectionIndex.unpackZ(slot) * 16);
                sections[slot] = section;
            }
            if (section.layout != layout) {
                boolean wasPending = section.pending > 0;
                section.adopt(layout, frameNanos);
                pendingSections += (section.pending > 0 ? 1 : 0) - (wasPending ? 1 : 0);
                structural = true;
            }
        }
        void clear(int slot) {
            if (sections[slot] != null && sections[slot].pending > 0) pendingSections--;
            sections[slot] = null; structural = true;
        }
        boolean hasPending() { return pendingSections != 0; }
        void advance(long start, long end, PlayerAnchor player) {
            if (!hasPending()) return;
            for (SectionSearch section : sections) if (section != null && section.pending > 0) {
                section.advance(start, end, player, AnimationSettings.DEFAULT);
                if (section.pending == 0) { pendingSections--; structural = true; }
            }
        }
        void upload() {
            boolean dirty = structural;
            for (SectionSearch section : sections) if (section != null && section.pending > 0) dirty |= section.dirty;
            if (!dirty) return;
            if (structural) {
                int count = 0;
                Arrays.fill(table, -1);
                for (int slot = 0; slot < 256; slot++) {
                    SectionSearch section = sections[slot];
                    if (section == null || section.pending == 0) continue;
                    table[slot * 4] = count;
                    count += section.layout.size();
                }
                if (count > GL11.glGetInteger(GL31.GL_MAX_TEXTURE_BUFFER_SIZE)) throw new IllegalStateException("Search buffer exceeds GPU limit");
                records = new float[count * 4];
            }
            for (int slot = 0; slot < 256; slot++) {
                SectionSearch section = sections[slot];
                if (section != null && section.pending > 0) section.write(records, (int) table[slot * 4] * 4);
            }
            int oldUniform = GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING);
            int oldData = GL11.glGetInteger(GL31.GL_TEXTURE_BUFFER);
            int active = GlStateManager._getActiveTexture();
            try {
                if (buffer == 0) { buffer = GL15.glGenBuffers(); dataBuffer = GL15.glGenBuffers(); texture = GL11.glGenTextures(); structural = true; }
                if (structural) {
                    GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, buffer);
                    GL15.glBufferData(GL31.GL_UNIFORM_BUFFER, table, GL15.GL_STREAM_DRAW);
                }
                GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, dataBuffer);
                GL15.glBufferData(GL31.GL_TEXTURE_BUFFER, records, GL15.GL_STREAM_DRAW);
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 10); GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, texture);
                GL31.glTexBuffer(GL31.GL_TEXTURE_BUFFER, GL30.GL_RGBA32F, dataBuffer);
                structural = false; timingUploads++;
            } finally {
                GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, oldUniform);
                GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, oldData);
                GlStateManager._activeTexture(active);
            }
        }
        void deleteGpu() {
            if (buffer == 0 && records.length == 0) return;
            if (buffer != 0) GL15.glDeleteBuffers(buffer);
            if (dataBuffer != 0) GL15.glDeleteBuffers(dataBuffer);
            if (texture != 0) GL11.glDeleteTextures(texture);
            buffer = dataBuffer = texture = 0; records = new float[0]; structural = true;
        }
        void delete() { deleteGpu(); Arrays.fill(sections, null); }
    }

    private static final class Admission {
        final ColumnKey key;
        ColumnEncounter animation;
        Admission(ColumnKey key) { this.key = key; }
    }

    private static final class Uniforms {
        final int enabled, origin, fraction;
        Uniforms(int program) {
            enabled = GL20.glGetUniformLocation(program, "rpRegionEnabled");
            origin = GL20.glGetUniformLocation(program, "rpRegionBlockOrigin");
            fraction = GL20.glGetUniformLocation(program, "rpSearchFraction");
            if (enabled < 0) return;
            GL20.glUniform1i(GL20.glGetUniformLocation(program, "rpSourceRects"), 8);
            GL20.glUniform1i(GL20.glGetUniformLocation(program, "rpCandidateRects"), 9);
            GL20.glUniform1i(GL20.glGetUniformLocation(program, "rpSearchData"), 10);
            int opaque = catalog == null ? 0 : catalog.metadata.candidates(TexturePool.OPAQUE).size();
            int transparent = catalog == null ? 0 : catalog.metadata.candidates(TexturePool.TRANSPARENT).size();
            GL20.glUniform2i(GL20.glGetUniformLocation(program, "rpPoolCounts"), opaque, transparent);
            GL20.glUniform2i(GL20.glGetUniformLocation(program, "rpPoolOffsets"), 0, opaque);
            int block = GL31.glGetUniformBlockIndex(program, "RPSectionTiming");
            if (block != GL31.GL_INVALID_INDEX) GL31.glUniformBlockBinding(program, block, 7);
        }
    }
}
