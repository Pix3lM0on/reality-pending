package dev.realitypending.fabric1211.sodium0613;

import net.caffeinemc.mods.sodium.client.gl.shader.ShaderConstants;
import net.caffeinemc.mods.sodium.client.gl.shader.ShaderParser;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.impl.CompactChunkVertex;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL31;

/** Once-only GL and shader validation before any renderer can acquire the wider format. */
public final class AdapterGate {
    public static boolean extended;
    private static boolean checked;
    private AdapterGate() { }

    public static ChunkVertexType select(ChunkVertexType original) {
        if (!checked) {
            checked = true;
            try {
                if (!GL.getCapabilities().OpenGL33 || GL20.glGetInteger(GL20.GL_MAX_VERTEX_ATTRIBS) < 5
                        || GL20.glGetInteger(GL31.GL_MAX_UNIFORM_BLOCK_SIZE) < 4096
                        || GL20.glGetInteger(GL31.GL_MAX_UNIFORM_BUFFER_BINDINGS) <= 7
                        || GL20.glGetInteger(GL20.GL_MAX_TEXTURE_IMAGE_UNITS) < 11
                        || GL20.glGetInteger(GL20.GL_MAX_VERTEX_TEXTURE_IMAGE_UNITS) < 4) {
                    throw new IllegalStateException("Insufficient GL 3.3 terrain capabilities");
                }
                if (!(original instanceof CompactChunkVertex) || original.getVertexFormat().getStride() != 20) {
                    throw new IllegalStateException("Unexpected Sodium vertex format");
                }
                validate(false); validate(true);
                extended = true;
                SodiumRuntime.LOG.info("Reality Pending: verified Sodium 0.6.13 shader linkage; selected 24-byte terrain format");
            } catch (RuntimeException failure) {
                SodiumRuntime.LOG.warn("Reality Pending: using ordinary terrain format", failure);
            }
        }
        return extended ? ExtendedVertex.INSTANCE : original;
    }

    private static void validate(boolean cutout) {
        ShaderConstants.Builder constants = ShaderConstants.builder();
        constants.add("USE_VERTEX_COMPRESSION"); constants.add("USE_FOG");
        if (cutout) constants.add("USE_FRAGMENT_DISCARD");
        ShaderConstants defines = constants.build();
        int vertex = 0, fragment = 0, program = 0;
        try {
            vertex = compile(GL20.GL_VERTEX_SHADER, "blocks/block_layer_opaque.vsh", defines);
            fragment = compile(GL20.GL_FRAGMENT_SHADER, "blocks/block_layer_opaque.fsh", defines);
            program = GL20.glCreateProgram();
            GL20.glAttachShader(program, vertex); GL20.glAttachShader(program, fragment);
            GL20.glBindAttribLocation(program, 0, "a_Position"); GL20.glBindAttribLocation(program, 1, "a_Color");
            GL20.glBindAttribLocation(program, 2, "a_TexCoord"); GL20.glBindAttribLocation(program, 3, "a_LightAndData");
            GL20.glLinkProgram(program);
            if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == 0) throw new IllegalStateException(GL20.glGetProgramInfoLog(program));
        } finally {
            if (program != 0) GL20.glDeleteProgram(program);
            if (vertex != 0) GL20.glDeleteShader(vertex);
            if (fragment != 0) GL20.glDeleteShader(fragment);
        }
    }

    private static int compile(int type, String path, ShaderConstants defines) {
        int shader = GL20.glCreateShader(type);
        try {
            String text = ShaderPatcher.patch(path, ShaderPatcher.read("/assets/sodium/shaders/" + path));
            GL20.glShaderSource(shader, ShaderParser.parseShader(text, defines));
            GL20.glCompileShader(shader);
            if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == 0) throw new IllegalStateException(GL20.glGetShaderInfoLog(shader));
            return shader;
        } catch (RuntimeException failure) { GL20.glDeleteShader(shader); throw failure; }
    }
}
