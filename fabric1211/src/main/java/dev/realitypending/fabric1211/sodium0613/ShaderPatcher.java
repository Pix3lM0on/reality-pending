package dev.realitypending.fabric1211.sodium0613;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Narrow source additions, validated against the installed 0.6.13 assets before format selection. */
public final class ShaderPatcher {
    public static boolean baseline;
    private static final String VERTEX_MODULE = read("/assets/reality_pending/shaders/sodium0613/reveal_vertex.glsl");
    private static final String FRAGMENT_MODULE = read("/assets/reality_pending/shaders/sodium0613/reveal_fragment.glsl");
    private ShaderPatcher() { }

    public static String patch(String path, String source) {
        if (path.equals("blocks/block_layer_opaque.vsh")) {
            source = replaceOnce(source, "void main() {", VERTEX_MODULE
                    + "\nlayout(location = 4) in uint rp_Metadata;\nout vec2 rp_AlternativeUV;\nflat out uint rp_TransparentPending;\nvoid main() {");
            return replaceOnce(source, "v_MaterialMipBias = _material_mip_bias(_material_params);",
                    "v_TexCoord = rpRemap(rp_Metadata, _draw_id, v_TexCoord, rp_AlternativeUV, rp_TransparentPending);\n"
                            + "    v_MaterialMipBias = _material_mip_bias(_material_params);");
        }
        if (path.equals("blocks/block_layer_opaque.fsh")) {
            source = replaceOnce(source, "void main() {", FRAGMENT_MODULE
                    + "\nin vec2 rp_AlternativeUV;\nflat in uint rp_TransparentPending;\nvoid main() {");
            return replaceOnce(source, "texture(u_BlockTex, v_TexCoord, v_MaterialMipBias)",
                    "rpSample(u_BlockTex, v_TexCoord, rp_AlternativeUV, v_MaterialMipBias, rp_TransparentPending)");
        }
        return source;
    }

    static String replaceOnce(String source, String anchor, String replacement) {
        int index = source.indexOf(anchor);
        if (index < 0 || source.indexOf(anchor, index + anchor.length()) >= 0) {
            throw new IllegalStateException("Sodium shader anchor mismatch: " + anchor);
        }
        return source.substring(0, index) + replacement + source.substring(index + anchor.length());
    }

    public static String read(String path) {
        try (var stream = ShaderPatcher.class.getResourceAsStream(path)) {
            if (stream == null) throw new IllegalStateException("Missing shader " + path);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException failure) { throw new IllegalStateException("Cannot read shader " + path, failure); }
    }
}
