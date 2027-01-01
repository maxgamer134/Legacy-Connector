package org.kylebeep.legacyconnector.v1_16_5.migrate;

/**
 * 1.16's {@code ErodedBadlandsSurfaceBuilder} ({@code SurfaceBuilder.ERODED_BADLANDS}), from its bytecode: the badlands' ground over pillars it raises first
 * from two noises of its own, and without an end after 15 blocks, so every floor of a column gets its bands. 1.21.1 raises the pillars of its own eroded
 * badlands with other noises ({@code SurfaceSystem.erodedBadlandsExtension}).
 */
final class ErodedBadlandsSurfaceBuilder1165 extends BadlandsSurfaceBuilder1165 {
    ErodedBadlandsSurfaceBuilder1165(String name) {
        super(name);
    }

    @Override
    int pillarTop(int x, int z, double noise) {
        double pillar = Math.min(Math.abs(noise), pillarNoise.getValue(x * 0.25D, z * 0.25D, false) * 15.0D);
        if (pillar <= 0.0D) return Integer.MIN_VALUE;
        double roof = Math.abs(pillarRoofNoise.getValue(x * 0.001953125D, z * 0.001953125D, false));
        return (int) (Math.min(pillar * pillar * 2.5D, Math.ceil(roof * 50.0D) + 14.0D) + 64.0D);
    }

    @Override
    int mostBlocks() {
        return Integer.MAX_VALUE;
    }
}
