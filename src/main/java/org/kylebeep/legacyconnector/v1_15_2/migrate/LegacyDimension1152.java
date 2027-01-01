package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.phys.Vec3;

/**
 * Minecraft 1.15.2's {@code Dimension} (forward stage A0 renames the class to this one): the per-level object behind {@code world.getDimension()}, with
 * the dimension's rules (sky light, ceiling, time of day, fog) and Forge's {@code IForgeDimension} defaults. 1.16 moved those rules into the data-driven
 * {@link DimensionType} and dropped the class. {@code world.getDimension()} answers a {@link View} of the level ({@link Dims1152#dimension}), which
 * reads the rules from the level's 1.21.1 dimension type.
 *
 * <p>A mod's own subclass is made by its {@code ModDimension} for the level of its dimension ({@link #ofMod}); the dimension's type, generator and
 * client effects come from it ({@code v1_15_2/world/ModDimensions1152}).
 */
public abstract class LegacyDimension1152 implements ForgeDimension1152 {
    /** Vanilla's table (the same in 1.15.2 and 1.21.1), written out so this class's initialiser does not load DimensionType. */
    protected static final float[] MOON_BRIGHTNESS_PER_PHASE = {1.0F, 0.75F, 0.5F, 0.25F, 0.0F, 0.25F, 0.5F, 0.75F};

    protected final Level level;
    private final LegacyDimensionType1152 type;
    protected boolean ultraWarm;
    protected boolean hasCeiling;
    protected final float[] brightnessRamp = new float[16];
    private final float[] sunriseCol = new float[4];

    private final float ambient;

    protected LegacyDimension1152(Level level, LegacyDimensionType1152 type, float ambient) {
        this.ambient = ambient;
        this.level = level;
        this.type = type;
        for (int i = 0; i <= 15; i++) {
            float f = i / 15.0F;
            float f1 = f / (4.0F - 3.0F * f);
            brightnessRamp[i] = net.minecraft.util.Mth.lerp(ambient, f1, 1.0F);
        }
    }

    /** 1.14.4's constructor: a dimension brighter than the overworld fills {@link #brightnessRamp} in {@link #updateLightRamp} instead of naming its light. */
    protected LegacyDimension1152(Level level, LegacyDimensionType1152 type) {
        this(level, type, 0.0F);
        updateLightRamp();
    }

    /** 1.14.4's hook of the constructor (the ramp of a dimension without ambient light is there already). */
    protected void updateLightRamp() {}

    /** The light a place without any has: the constructor's last argument, or what a 1.14.4 dimension put at the ramp's start. */
    public final float ambientLight() {
        return Math.max(ambient, brightnessRamp[0]);
    }

    /** 1.15's day time of the overworld (0 at noon). */
    public static float overworldTimeOfDay(long dayTime) {
        double d = net.minecraft.util.Mth.frac(dayTime / 24000.0D - 0.25D);
        return (float) (d * 2.0D + (0.5D - Math.cos(d * Math.PI) / 2.0D)) / 3.0F;
    }

    public LegacyDimensionType1152 getType() {
        return type;
    }

    public int getMoonPhase(long dayTime) {
        return (int) (dayTime / 24000L % 8L + 8L) % 8;
    }

    /** 1.15's sunrise colour (the same formula 1.21.1's DimensionSpecialEffects uses). */
    public float[] getSunriseColor(float timeOfDay, float partialTicks) {
        float f1 = net.minecraft.util.Mth.cos(timeOfDay * ((float) Math.PI * 2F)) - 0.0F;
        if (f1 >= -0.4F && f1 <= 0.4F) {
            float f3 = (f1 + 0.0F) / 0.4F * 0.5F + 0.5F;
            float f4 = 1.0F - (1.0F - net.minecraft.util.Mth.sin(f3 * (float) Math.PI)) * 0.99F;
            f4 = f4 * f4;
            sunriseCol[0] = f3 * 0.3F + 0.7F;
            sunriseCol[1] = f3 * f3 * 0.7F + 0.2F;
            sunriseCol[2] = f3 * f3 * 0.0F + 0.2F;
            sunriseCol[3] = f4;
            return sunriseCol;
        }
        return null;
    }

    public float getCloudHeight() {
        return LegacyLevelType1152.of(level).getCloudHeight();
    }

    public boolean hasGround() {
        return true;
    }

    public BlockPos getDimensionSpecificSpawn() {
        return null;
    }

    public double getClearColorScale() {
        return LegacyLevelType1152.of(level).voidFadeMagnitude();
    }

    public boolean isUltraWarm() {
        return ultraWarm;
    }

    public boolean isHasSkyLight() {
        return type == null || type.hasSkyLight();
    }

    public boolean isHasCeiling() {
        return hasCeiling;
    }

    public float getBrightness(int light) {
        return brightnessRamp[Math.max(0, Math.min(15, light))];
    }

    public float[] getBrightnessRamp() {
        return brightnessRamp;
    }

    /** Forge's {@code canSleepAt}: a bed works where the dimension type says so, elsewhere it explodes. */
    public SleepResult1152 canSleepAt(Player player, BlockPos pos) {
        return level == null || level.dimensionType().bedWorks() ? SleepResult1152.ALLOW : SleepResult1152.BED_EXPLODES;
    }

    public WorldBorder createWorldBorder() {
        return new WorldBorder();
    }

    public void saveData() {}

    public void tick() {}

    public abstract ChunkGenerator createRandomLevelGenerator();

    public abstract BlockPos getSpawnPosInChunk(ChunkPos chunk, boolean checkValid);

    public abstract BlockPos getValidSpawnPosition(int x, int z, boolean checkValid);

    public abstract float getTimeOfDay(long dayTime, float partialTicks);

    public abstract boolean isNaturalDimension();

    public abstract Vec3 getFogColor(float celestialAngle, float partialTicks);

    public abstract boolean mayRespawn();

    public abstract boolean isFoggyAt(int x, int z);

    // ------------------------------------------------------------------ Forge 1.15's IForgeDimension

    public LegacyDimension1152 getDimension() {
        return this;
    }

    public Level getWorld() {
        return level;
    }

    public double getMovementFactor() {
        return level != null ? level.dimensionType().coordinateScale() : 1.0D;
    }

    public boolean isDaytime() {
        return level != null && level.isDay();
    }

    public float getCurrentMoonPhaseFactor(long time) {
        return MOON_BRIGHTNESS_PER_PHASE[getMoonPhase(time)];
    }

    // Forge 28 (1.14.4) only: the light and colours of the sky, the level's own values unless a dimension overrides them (Forge 31 dropped these)

    public float getSunBrightness(float partialTicks) {
        return org.kylebeep.legacyconnector.v1_14_4.migrate.Env1144.skyBrightness(level, partialTicks);
    }

    public Vec3 getSkyColor(BlockPos cameraPos, float partialTicks) {
        return org.kylebeep.legacyconnector.v1_14_4.migrate.Env1144.skyColorBody(level, cameraPos, partialTicks);
    }

    public Vec3 getCloudColor(float partialTicks) {
        return org.kylebeep.legacyconnector.v1_14_4.migrate.Env1144.cloudColorBody(level, partialTicks);
    }

    public float getStarBrightness(float partialTicks) {
        return org.kylebeep.legacyconnector.v1_14_4.migrate.Env1144.starBrightnessBody(level, partialTicks);
    }

    public long getSeed() {
        return level instanceof net.minecraft.server.level.ServerLevel s ? s.getSeed() : 0L;
    }

    public long getWorldTime() {
        return level != null ? level.getDayTime() : 0L;
    }

    public void setWorldTime(long time) {
        if (level instanceof net.minecraft.server.level.ServerLevel s) s.setDayTime(time);
    }

    public BlockPos getSpawnPoint() {
        return level != null ? level.getSharedSpawnPos() : BlockPos.ZERO;
    }

    public void setSpawnPoint(BlockPos pos) {
        if (level instanceof net.minecraft.server.level.ServerLevel s) s.setDefaultSpawnPos(pos, 0.0F);
    }

    public boolean canMineBlock(Player player, BlockPos pos) {
        return level == null || level.mayInteract(player, pos);
    }

    public boolean isHighHumidity(BlockPos pos) {
        return level != null && level.isRainingAt(pos);
    }

    public int getHeight() {
        return level != null ? level.getMaxBuildHeight() : 256;
    }

    public int getActualHeight() {
        return level != null ? level.dimensionType().logicalHeight() : 256;
    }

    public int getSeaLevel() {
        return 63;
    }

    private org.kylebeep.legacyconnector.v1_15_2.world.LegacyRenderHandler1152 skyRenderer;
    private org.kylebeep.legacyconnector.v1_15_2.world.LegacyRenderHandler1152 cloudRenderer;

    /** Forge 1.15: what draws the sky instead of the game, null: the game. */
    public org.kylebeep.legacyconnector.v1_15_2.world.LegacyRenderHandler1152 getSkyRenderer() {
        return skyRenderer;
    }

    public void setSkyRenderer(org.kylebeep.legacyconnector.v1_15_2.world.LegacyRenderHandler1152 handler) {
        this.skyRenderer = handler;
        if (level != null && level.isClientSide) org.kylebeep.legacyconnector.v1_15_2.world.RenderHandlers1152.changed(this);
    }

    public org.kylebeep.legacyconnector.v1_15_2.world.LegacyRenderHandler1152 getCloudRenderer() {
        return cloudRenderer;
    }

    public void setCloudRenderer(org.kylebeep.legacyconnector.v1_15_2.world.LegacyRenderHandler1152 handler) {
        this.cloudRenderer = handler;
        if (level != null && level.isClientSide) org.kylebeep.legacyconnector.v1_15_2.world.RenderHandlers1152.changed(this);
    }

    /** Forge 1.15: a player entered the level, or left it. */
    public void onPlayerAdded(net.minecraft.server.level.ServerPlayer player) {}

    public void onPlayerRemoved(net.minecraft.server.level.ServerPlayer player) {}

    public boolean canDoLightning(net.minecraft.world.level.chunk.LevelChunk chunk) {
        return true;
    }

    public boolean canDoRainSnowIce(net.minecraft.world.level.chunk.LevelChunk chunk) {
        return true;
    }

    public double getHorizonHeight() {
        // 1.15: the sea level for normal worlds (1.21.1 asks the client level data; common code must not load client classes)
        return level != null ? level.getSeaLevel() : 63.0D;
    }

    public boolean shouldMapSpin(String entity, double x, double z, double rotation) {
        return type == LegacyDimensionType1152.THE_END;
    }

    public LegacyDimensionType1152 getRespawnDimension(net.minecraft.server.level.ServerPlayer player) {
        return mayRespawn() ? type : LegacyDimensionType1152.OVERWORLD;
    }

    public void resetRainAndThunder() {
        if (level instanceof net.minecraft.server.level.ServerLevel s) s.setWeatherParameters(0, 0, false, false);
    }

    // ------------------------------------------------------------------ the dimension of a 1.21.1 level

    /** Implemented (by a mixin) by levels: the dimension refers to its level, so a weak map kept every level of the session alive. */
    public interface Holder {
        LegacyDimension1152 legacyconnector$dimension();

        void legacyconnector$dimension(LegacyDimension1152 dimension);
    }

    /** Where the layer's mixins are absent (unit tests). */
    private static final Map<Level, LegacyDimension1152> WITHOUT_MIXIN = java.util.Collections.synchronizedMap(new WeakHashMap<>());

    private static LegacyDimension1152 known(Level level) {
        return level instanceof Holder h ? h.legacyconnector$dimension() : WITHOUT_MIXIN.get(level);
    }

    private static void keep(Level level, LegacyDimension1152 dimension) {
        if (level instanceof Holder h) h.legacyconnector$dimension(dimension);
        else WITHOUT_MIXIN.put(level, dimension);
    }

    /** The mod's own {@code Dimension} of a level of its dimension (made once per level), or null for any other level. */
    public static LegacyDimension1152 ofMod(Level level) {
        if (level == null || !LegacyDimensionType1152.anyOfMods()) return null;
        LegacyDimension1152 known = known(level);
        if (known != null && known.getType().getModType() != null) return known;
        LegacyDimensionType1152 type = LegacyDimensionType1152.of(level);
        if (type.getModType() == null) return null;
        LegacyDimension1152 made = null;
        try {
            made = type.make(level);
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.15.2").error("A 1.15 mod could not make its dimension {}", type.getRegistryName(), e);
        }
        if (made == null) made = new View(level, type);
        keep(level, made);
        return made;
    }

    /** The {@code Dimension} of a level: its 1.21.1 dimension type answers the rules. */
    static LegacyDimension1152 viewOf(Level level) {
        LegacyDimension1152 own = ofMod(level);
        if (own != null) return own;
        LegacyDimension1152 view = known(level);
        if (view != null) return view;
        synchronized (WITHOUT_MIXIN) {
            view = known(level);
            if (view == null) keep(level, view = view(level));
        }
        return view;
    }

    private static View view(Level l) {
        if (l.dimension() == Level.NETHER) return new Nether(l, LegacyDimensionType1152.NETHER);
        if (l.dimension() == Level.END) return new End(l, LegacyDimensionType1152.THE_END);
        if (l.dimension() == Level.OVERWORLD) return new Overworld(l, LegacyDimensionType1152.OVERWORLD);
        return new View(l, LegacyDimensionType1152.of(l));
    }

    /** {@code world.getDimension()} of a 1.21.1 level. The three vanilla dimensions get their 1.15 subclass, so {@code instanceof} tests hold. */
    public static class View extends LegacyDimension1152 {
        public View(Level level, LegacyDimensionType1152 type) {
            super(level, type, level.dimensionType().ambientLight());
            this.ultraWarm = level.dimensionType().ultraWarm();
            this.hasCeiling = level.dimensionType().hasCeiling();
        }

        @Override
        public ChunkGenerator createRandomLevelGenerator() {
            // a level under construction has no chunk source yet
            return level instanceof net.minecraft.server.level.ServerLevel s && s.getChunkSource() != null ? s.getChunkSource().getGenerator() : null;
        }

        @Override
        public BlockPos getSpawnPosInChunk(ChunkPos chunk, boolean checkValid) {
            return null;
        }

        @Override
        public BlockPos getValidSpawnPosition(int x, int z, boolean checkValid) {
            return null;
        }

        @Override
        public int getSeaLevel() {
            return level.getSeaLevel();
        }

        @Override
        public float getTimeOfDay(long dayTime, float partialTicks) {
            return level.dimensionType().timeOfDay(dayTime);
        }

        @Override
        public int getMoonPhase(long dayTime) {
            return level.dimensionType().moonPhase(dayTime);
        }

        @Override
        public boolean isNaturalDimension() {
            return level.dimensionType().natural();
        }

        @Override
        public Vec3 getFogColor(float celestialAngle, float partialTicks) {
            float f = net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.cos(celestialAngle * ((float) Math.PI * 2F)) * 2.0F + 0.5F, 0.0F, 1.0F);
            return new Vec3(0.7529412F * (f * 0.94F + 0.06F), 0.84705883F * (f * 0.94F + 0.06F), 1.0F * (f * 0.91F + 0.09F));
        }

        @Override
        public boolean mayRespawn() {
            return level.dimensionType().bedWorks();
        }

        @Override
        public boolean isFoggyAt(int x, int z) {
            return false;
        }

        @Override
        public boolean hasGround() {
            return level.dimensionType().natural();
        }

        @Override
        public boolean isHasSkyLight() {
            return level.dimensionType().hasSkyLight();
        }
    }

    /** 1.15's {@code NormalDimension} (the overworld; mc-classes.tsv renames the class to this one). */
    public static class Overworld extends View {
        public Overworld(Level level, LegacyDimensionType1152 type) {
            super(level, type);
        }
    }

    /** 1.15's {@code NetherDimension}. */
    public static class Nether extends View {
        public Nether(Level level, LegacyDimensionType1152 type) {
            super(level, type);
        }
    }

    /** 1.15's {@code end.TheEndDimension}. */
    public static class End extends View {
        protected net.minecraft.world.level.dimension.end.EndDragonFight dragonFight;

        public End(Level level, LegacyDimensionType1152 type) {
            super(level, type);
            this.dragonFight = level instanceof net.minecraft.server.level.ServerLevel l ? l.getDragonFight() : null;
        }

        /** The end's fight of this level, or null (a client, or an end without one). */
        public net.minecraft.world.level.dimension.end.EndDragonFight getDragonFight() {
            return dragonFight != null || !(level instanceof net.minecraft.server.level.ServerLevel l) ? dragonFight : l.getDragonFight();
        }
    }
}
