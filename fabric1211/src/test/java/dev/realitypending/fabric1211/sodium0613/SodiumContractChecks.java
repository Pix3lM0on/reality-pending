package dev.realitypending.fabric1211.sodium0613;

import net.caffeinemc.mods.sodium.client.gl.shader.ShaderConstants;
import net.caffeinemc.mods.sodium.client.gl.shader.ShaderParser;
import net.caffeinemc.mods.sodium.client.render.chunk.LocalSectionIndex;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.impl.CompactChunkVertex;
import org.lwjgl.system.MemoryUtil;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

/** Reads the actual named dependency; checks contract assumptions without creating a GL context. */
public final class SodiumContractChecks {
    private static final String BASE = "net/caffeinemc/mods/sodium/";
    public static void main(String[] args) throws Exception {
        require(CompactChunkVertex.STRIDE == 20, "Pinned base stride");
        formatReads("client/render/chunk/RenderSectionManager", 2);
        formatReads("client/render/chunk/region/RenderRegion$DeviceResources", 1);
        pushSites();
        encodeBytes();
        sectionIndex();
        shaderAnchors();
        cachedTextureSwitches();
        SearchChecks.main(new String[0]);
        if (args.length > 0) shaders(Path.of(args[0]));
        System.out.println("PASS: installed Sodium contracts, 1,000 exact encoder comparisons, section index, shader anchors");
        System.out.println("Mixin application, actual GL rendering and target-device cost still require the client.");
    }

    private static ClassNode read(String name) throws Exception {
        try (var stream = SodiumContractChecks.class.getClassLoader().getResourceAsStream(BASE + name + ".class")) {
            if (stream == null) throw new AssertionError("Missing pinned class " + name);
            ClassNode node = new ClassNode(); new ClassReader(stream).accept(node, 0); return node;
        }
    }

    private static void formatReads(String name, int expected) throws Exception {
        int matches = 0;
        for (MethodNode method : read(name).methods) if (method.name.equals("<init>")) {
            for (var instruction : method.instructions) if (instruction instanceof FieldInsnNode field
                    && field.owner.endsWith("/ChunkMeshFormats") && field.name.equals("COMPACT")) matches++;
        }
        require(matches == expected, "Format constructor sites " + name);
    }

    private static void pushSites() throws Exception {
        for (String[] target : new String[][]{
                {"client/render/chunk/compile/pipeline/BlockRenderer", "bufferQuad"},
                {"client/render/chunk/compile/pipeline/DefaultFluidRenderer", "writeQuad"}}) {
            int matches = 0;
            for (MethodNode method : read(target[0]).methods) if (method.name.equals(target[1])) {
                for (var instruction : method.instructions) if (instruction instanceof MethodInsnNode call
                        && call.owner.endsWith("/ChunkMeshBufferBuilder") && call.name.equals("push")) matches++;
            }
            require(matches == 1, "Final quad emission site " + target[0]);
        }
        int indexed = 0, ordinary = 0;
        for (MethodNode method : read("client/render/chunk/DefaultChunkRenderer").methods) if (method.name.equals("fillCommandBuffer")) {
            for (var instruction : method.instructions) if (instruction instanceof MethodInsnNode call) {
                if (call.name.equals("addIndexedDrawCommands")) indexed++;
                if (call.name.equals("addNonIndexedDrawCommands")) ordinary++;
                if (call.name.equals("addIndexedDrawCommands") || call.name.equals("addNonIndexedDrawCommands")) {
                    int at = method.instructions.indexOf(instruction);
                    var integers = method.localVariables.stream().filter(local -> local.desc.equals("I")
                            && method.instructions.indexOf(local.start) <= at && method.instructions.indexOf(local.end) > at)
                            .sorted(java.util.Comparator.comparingInt(local -> local.index)).toList();
                    require(integers.size() > 3 && integers.get(3).name.equals("sectionIndex"), "Actual section local ordinal 3");
                }
            }
            require(method.localVariables.stream().anyMatch(local -> local.name.equals("sectionIndex") && local.desc.equals("I")),
                    "Section index local remains available");
        }
        require(indexed == 1 && ordinary == 1, "Both terrain submission branches");
    }

    private static void encodeBytes() {
        Random random = new Random(0x5eed);
        long stock = MemoryUtil.nmemAlloc(80), extended = MemoryUtil.nmemAlloc(112);
        try {
            var vertices = ChunkVertexEncoder.Vertex.uninitializedQuad();
            var encoder = new CompactChunkVertex().getEncoder();
            var wider = ExtendedVertex.INSTANCE.getEncoder();
            require(ExtendedVertex.INSTANCE.getVertexFormat().getStride() == 24, "Wider stride");
            for (int iteration = 0; iteration < 1_000; iteration++) {
                for (var vertex : vertices) {
                    vertex.x = random.nextFloat() * 18 - 1; vertex.y = random.nextFloat() * 18 - 1;
                    vertex.z = random.nextFloat() * 18 - 1; vertex.u = random.nextFloat(); vertex.v = random.nextFloat();
                    vertex.color = random.nextInt(); vertex.ao = random.nextFloat(); vertex.light = random.nextInt();
                }
                int material = random.nextInt(256), section = random.nextInt(256), word = random.nextInt();
                EmissionContext.LOCAL.get().word = word;
                MemoryUtil.memSet(extended, 0x5a, 112);
                encoder.write(stock, material, vertices, section);
                require(wider.write(extended + 8, material, vertices, section) == extended + 104, "Encoder pointer");
                for (int vertex = 0; vertex < 4; vertex++) {
                    for (int offset = 0; offset < 20; offset++) {
                        require(MemoryUtil.memGetByte(stock + vertex * 20L + offset)
                                == MemoryUtil.memGetByte(extended + 8 + vertex * 24L + offset), "Stock bytes preserved");
                    }
                    require(MemoryUtil.memGetInt(extended + 8 + vertex * 24L + 20) == word, "Metadata copied");
                }
                for (int offset = 0; offset < 8; offset++) require(MemoryUtil.memGetByte(extended + offset) == 0x5a
                        && MemoryUtil.memGetByte(extended + 104 + offset) == 0x5a, "Guard bytes preserved");
            }
        } finally { MemoryUtil.nmemFree(stock); MemoryUtil.nmemFree(extended); EmissionContext.LOCAL.remove(); }
    }

    private static void sectionIndex() {
        for (int slot = 0; slot < 256; slot++) {
            require(LocalSectionIndex.unpackX(slot) == ((slot >> 5) & 7), "Section X packing");
            require(LocalSectionIndex.unpackY(slot) == (slot & 3), "Section Y packing");
            require(LocalSectionIndex.unpackZ(slot) == ((slot >> 2) & 7), "Section Z packing");
        }
    }

    private static void shaderAnchors() {
        String fragment = ShaderPatcher.read("/assets/sodium/shaders/blocks/block_layer_opaque.fsh");
        String patched = ShaderPatcher.patch("blocks/block_layer_opaque.fsh", fragment);
        require(patched.contains("rpSample(u_BlockTex"), "Fragment remap inserted");
        require(patched.contains("diffuseColor *= v_Color;"), "Lighting retained");
        require(patched.contains("diffuseColor.a < v_MaterialAlphaCutoff"), "Alpha discard retained");
        boolean failed = false;
        try { ShaderPatcher.patch("blocks/block_layer_opaque.fsh", fragment + fragment); }
        catch (IllegalStateException expected) { failed = true; }
        require(failed, "Duplicate anchors fail closed");
        failed = false;
        try { ShaderPatcher.patch("blocks/block_layer_opaque.fsh", "void other() {}"); }
        catch (IllegalStateException expected) { failed = true; }
        require(failed, "Missing anchors fail closed");
    }

    private static void cachedTextureSwitches() throws Exception {
        int cachedCalls = 0;
        for (String name : new String[]{SodiumRuntime.class.getName(), SodiumRuntime.class.getName() + "$SearchRegion"}) {
            try (var stream = SodiumContractChecks.class.getClassLoader().getResourceAsStream(name.replace('.', '/') + ".class")) {
                require(stream != null, "Runtime class for texture-cache contract");
                ClassNode node = new ClassNode(); new ClassReader(stream).accept(node, 0);
                for (MethodNode method : node.methods) for (var instruction : method.instructions) {
                    if (!(instruction instanceof MethodInsnNode call)) continue;
                    require(!(call.owner.startsWith("org/lwjgl/opengl/") && call.name.equals("glActiveTexture")),
                            "Terrain helpers must not bypass Minecraft's active-unit cache");
                    if (call.owner.equals("com/mojang/blaze3d/platform/GlStateManager") && call.name.equals("_activeTexture")) cachedCalls++;
                }
            }
        }
        require(cachedCalls > 0, "Cached texture switches present");
    }

    private static void shaders(Path output) throws Exception {
        Files.createDirectories(output);
        // A real encoded Sodium quad for the optional surfaceless GL rendering check.
        long pointer = MemoryUtil.nmemAlloc(96);
        try {
            var vertices = ChunkVertexEncoder.Vertex.uninitializedQuad();
            for (int i = 0; i < 4; i++) {
                var vertex = vertices[i];
                vertex.x = i == 1 || i == 2 ? 1 : 0;
                vertex.y = i >= 2 ? 1 : 0;
                vertex.z = 0;
                vertex.u = vertex.x == 0 ? .1f : .4f;
                vertex.v = vertex.y == 0 ? .1f : .9f;
                vertex.color = -1; vertex.ao = 1; vertex.light = 0x00f000f0;
            }
            EmissionContext.LOCAL.get().word = QuadMetadata.encode(0, 0, 0, 1, dev.realitypending.core.TexturePool.OPAQUE);
            ExtendedVertex.INSTANCE.getEncoder().write(pointer, 3, vertices, 0);
            byte[] data = new byte[96]; MemoryUtil.memByteBuffer(pointer, 96).get(data);
            Files.write(output.resolve("quad.bin"), data);
        } finally { MemoryUtil.nmemFree(pointer); EmissionContext.LOCAL.remove(); }
        for (boolean cutout : new boolean[]{false, true}) {
            var constants = ShaderConstants.builder();
            constants.add("USE_VERTEX_COMPRESSION"); constants.add("USE_FOG");
            if (cutout) constants.add("USE_FRAGMENT_DISCARD");
            var defines = constants.build();
            for (String stage : new String[]{"vsh", "fsh"}) {
                String path = "blocks/block_layer_opaque." + stage;
                String text = ShaderParser.parseShader(ShaderPatcher.patch(path, ShaderPatcher.read("/assets/sodium/shaders/" + path)), defines);
                Files.writeString(output.resolve((cutout ? "cutout" : "solid") + (stage.equals("vsh") ? ".vert" : ".frag")), text);
            }
        }
    }

    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
