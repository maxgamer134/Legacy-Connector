package org.kylebeep.legacyconnector.v1_15_2.world;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyDimension1152;
import org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyDimensionType1152;

/**
 * How the client draws a 1.15 mod's dimension: 1.15 asked the {@code Dimension} for the fog colour, the fog, the sunrise, the clouds and whether to draw a
 * sky (only a natural dimension had one); 1.21.1 asks the effects named by the dimension type, which has the dimension's id
 * ({@link ModDimensions1152}).
 */
public final class DimensionEffects1152 extends DimensionSpecialEffects {
    private static final java.util.Map<ResourceLocation, DimensionSpecialEffects> MADE = new java.util.concurrent.ConcurrentHashMap<>();
    private final LegacyDimension1152 dimension;
    private final org.kylebeep.legacyconnector.core.FrameAnswer<Vec3> fog = new org.kylebeep.legacyconnector.core.FrameAnswer<>();

    private DimensionEffects1152(LegacyDimension1152 dimension) {
        super(dimension.getCloudHeight(), dimension.hasGround(), dimension.isNaturalDimension() ? SkyType.NORMAL : SkyType.NONE, false, false);
        this.dimension = dimension;
    }

    /** The effects of the mod dimension {@code id} the client is in, or null (not a mod's dimension, or it failed). */
    public static DimensionSpecialEffects of(ResourceLocation id) {
        if (id == null || !LegacyDimensionType1152.anyOfMods() || !LegacyDimensionType1152.ofMods().containsKey(id)) return null;
        var level = Minecraft.getInstance().level;
        DimensionSpecialEffects now = level != null && level.dimension().location().equals(id) ? of(level) : null;
        return now != null ? now : MADE.get(id);
    }

    /** The effects of a level of a mod's dimension, or null for any other level. A level under construction asks here: the game has no level yet then. */
    public static DimensionSpecialEffects of(net.minecraft.client.multiplayer.ClientLevel level) {
        LegacyDimension1152 dimension = LegacyDimension1152.ofMod(level);
        if (dimension == null) return null;
        ResourceLocation id = level.dimension().location();
        if (MADE.get(id) instanceof DimensionEffects1152 e && e.dimension == dimension) return e;
        try {
            DimensionSpecialEffects made = new DimensionEffects1152(dimension);
            MADE.put(id, made);
            RenderHandlers1152.apply(dimension, made);
            return made;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Whether these are the effects of {@code dimension} itself. */
    static boolean isOf(DimensionSpecialEffects effects, LegacyDimension1152 dimension) {
        return effects instanceof DimensionEffects1152 e && e.dimension == dimension;
    }

    @Override
    public float[] getSunriseColor(float timeOfDay, float partialTicks) {
        return dimension.getSunriseColor(timeOfDay, partialTicks);
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 biomeFog, float brightness) {
        var level = dimension.getWorld();
        Vec3 color = null;
        if (level != null) {
            // once a frame: the game asks once per biome sample around the camera
            var at = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            color = fog.get(dimension, 1.0F, level.getGameTime(), at.x, at.y, at.z, () -> dimension.getFogColor(level.getTimeOfDay(1.0F), 1.0F));
        }
        return color == null ? biomeFog : color;
    }

    @Override
    public boolean isFoggyAt(int x, int z) {
        return dimension.isFoggyAt(x, z);
    }
}
