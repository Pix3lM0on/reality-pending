// Original Reality Pending addition. Apply original lighting, tint, discard and fog after this call.
vec4 rpSample(sampler2D atlas, vec2 ordinaryUV, vec2 alternativeUV,
              float materialMipBias, uint transparentPending) {
    // Derivatives must be evaluated before the flat per-primitive branch.
    vec2 candidateDx = dFdx(alternativeUV);
    vec2 candidateDy = dFdy(alternativeUV);
    vec4 color = texture(atlas, ordinaryUV, materialMipBias);
    if (transparentPending != 0u) {
        float biasScale = exp2(materialMipBias);
        color.rgb = textureGrad(atlas, alternativeUV, candidateDx * biasScale, candidateDy * biasScale).rgb;
    }
    return color; // Original alpha reaches the existing cutout/blend/depth rules unchanged.
}
