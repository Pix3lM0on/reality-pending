package dev.realitypending.fabric1211.sodium0613;

import net.caffeinemc.mods.sodium.client.gl.attribute.GlVertexAttributeFormat;
import net.caffeinemc.mods.sodium.client.gl.attribute.GlVertexFormat;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.impl.CompactChunkVertex;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.impl.DefaultChunkMeshAttributes;
import net.caffeinemc.mods.sodium.client.render.vertex.VertexFormatAttribute;
import org.lwjgl.system.MemoryUtil;

/** Preserves Sodium's encoder and its exact original bytes; safe backwards expansion per quad. */
public final class ExtendedVertex implements ChunkVertexType {
    public static final ExtendedVertex INSTANCE = new ExtendedVertex();
    public static final int STRIDE = 24;
    private static final GlVertexFormat FORMAT = GlVertexFormat.builder(STRIDE)
            .addElement(DefaultChunkMeshAttributes.POSITION, 0, 0)
            .addElement(DefaultChunkMeshAttributes.COLOR, 1, 8)
            .addElement(DefaultChunkMeshAttributes.TEXTURE, 2, 12)
            .addElement(DefaultChunkMeshAttributes.LIGHT_MATERIAL_INDEX, 3, 16)
            .addElement(new VertexFormatAttribute("rp_Metadata", GlVertexAttributeFormat.UNSIGNED_INT, 1, false, true), 4, 20)
            .build();
    private final ChunkVertexEncoder original = new CompactChunkVertex().getEncoder();

    private ExtendedVertex() { }
    @Override public GlVertexFormat getVertexFormat() { return FORMAT; }
    @Override public ChunkVertexEncoder getEncoder() {
        return (pointer, material, vertices, section) -> {
            original.write(pointer, material, vertices, section);
            int word = EmissionContext.LOCAL.get().word;
            for (int vertex = 3; vertex >= 0; vertex--) {
                for (int offset = 16; offset >= 0; offset -= 4) {
                    int value = MemoryUtil.memGetInt(pointer + vertex * 20L + offset);
                    MemoryUtil.memPutInt(pointer + vertex * 24L + offset, value);
                }
                MemoryUtil.memPutInt(pointer + vertex * 24L + 20, word);
            }
            return pointer + 4L * STRIDE;
        };
    }
}
