// Original Reality Pending additions. Search progress is integrated at fixed wall-time steps.
// This shader has no reveal deadline, elapsed-time multiplier or wrapping animation phase.
uniform bool rpRegionEnabled;
uniform float rpSearchFraction;
uniform ivec3 rpRegionBlockOrigin;
uniform ivec2 rpPoolCounts;
uniform ivec2 rpPoolOffsets;
uniform samplerBuffer rpSourceRects;
uniform samplerBuffer rpCandidateRects;
uniform samplerBuffer rpSearchData; // sparse vec4(previous progress, current progress, owner, packed discovery ranks)
layout(std140) uniform RPSectionTiming {
    vec4 rpSectionTiming[256]; // X = sparse record base, negative = ordinary rendering
};

uint rpMix(uint value) {
    value ^= value >> 16u;
    value *= 0x7feb352du;
    value ^= value >> 15u;
    value *= 0x846ca68bu;
    return value ^ (value >> 16u);
}
uint rpSeed(ivec3 block, bool transparent) {
    uint z = rpMix(uint(block.z));
    return rpMix(uint(block.x) ^ rpMix(uint(block.y)) ^ ((z << 16u) | (z >> 16u))
            ^ (transparent ? 0x85ebca6bu : 0x9e3779b9u));
}
float rpJitter(uint seed) { return float(rpMix(seed ^ 0x68bc21ebu) >> 8u) / 16777216.0; }
uint rpGcd(uint a, uint b) {
    while (b != 0u) { uint remainder = a % b; a = b; b = remainder; }
    return a;
}
// CPU reference: CandidateSequence.index. The caller never wraps an exhausted search.
uint rpCandidate(uint seed, uint attempt, uint count) {
    if (count == 1u) return 0u;
    uint step = 1u + rpMix(seed) % (count - 1u);
    for (uint tries = 0u; tries < count; ++tries) {
        if (rpGcd(step, count) == 1u) break;
        step = step == count - 1u ? 1u : step + 1u;
    }
    return (seed % count + attempt * step) % count;
}

vec2 rpRemap(uint metadata, uint sectionId, vec2 originalUV,
             out vec2 alternativeUV, out uint transparentPending) {
    alternativeUV = originalUV;
    transparentPending = 0u;
    if (!rpRegionEnabled || metadata == 0u || sectionId >= 256u) return originalUV;
    float base = rpSectionTiming[sectionId].x;
    if (base < 0.0) return originalUV;
    int recordIndex = int(base) + int(metadata & 4095u);
    if (recordIndex >= textureSize(rpSearchData)) return originalUV;
    vec4 search = texelFetch(rpSearchData, recordIndex);
    bool transparent = (metadata & (1u << 28u)) != 0u;
    if (search.x < 0.0) return originalUV;

    uint sourceId = (metadata >> 12u) & 65535u;
    if (sourceId == 0u || sourceId >= uint(textureSize(rpSourceRects))) return originalUV;
    int pool = transparent ? 1 : 0;
    int baseCount = rpPoolCounts[pool], offset = rpPoolOffsets[pool];
    if (baseCount <= 0 || baseCount > 64 || offset < 0
            || offset > textureSize(rpCandidateRects) - baseCount) return originalUV;
    uint count = uint(baseCount + 1); // The contextual original appearance is a real candidate, not a timeout.
    uint owner = uint(search.z);
    uvec3 localOwner = uvec3(owner) >> uvec3(0u, 4u, 8u) & uvec3(15u);
    uvec3 sectionCoord = uvec3(sectionId) >> uvec3(5u, 0u, 2u) & uvec3(7u, 3u, 7u);
    ivec3 worldOwner = rpRegionBlockOrigin + ivec3(sectionCoord * 16u + localOwner);
    uint seed = rpSeed(worldOwner, transparent);
    float progress = mix(search.x, search.y, rpSearchFraction);
    uint rank = (uint(search.w) >> (transparent ? 7u : 0u)) & 127u;
    if (progress >= float(rank) - rpJitter(seed)) return originalUV;
    uint attempt = uint(floor(progress + rpJitter(seed)));
    // Valid progress reaches its correct rank before exhausting this finite permutation.
    if (attempt >= count) return originalUV;
    uint candidate = rpCandidate(seed, attempt, count);
    if (candidate == uint(baseCount)) return originalUV;
    vec4 source = texelFetch(rpSourceRects, int(sourceId));
    vec4 target = texelFetch(rpCandidateRects, offset + int(candidate));
    vec2 localUV = (originalUV - source.xy) / (source.zw - source.xy);
    alternativeUV = target.xy + localUV * (target.zw - target.xy);
    transparentPending = transparent ? 1u : 0u;
    return transparent ? originalUV : alternativeUV;
}
