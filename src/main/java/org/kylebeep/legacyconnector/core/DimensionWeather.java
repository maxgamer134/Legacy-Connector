package org.kylebeep.legacyconnector.core;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.level.storage.ServerLevelData;

/**
 * Legacy mod dimensions keep weather of their own ({@code dimensions.ownWeather}, on). A secondary dimension's level data is a
 * {@link DerivedLevelData}: it reads the overworld's weather and drops every write, so each mod dimension rained exactly when the
 * overworld did. A legacy dimension's derived data gets one of these instead: its rain and thunder state and timers live here, the
 * level's own weather cycle ({@code ServerLevel.advanceWeatherCycle}) runs on them, and they are saved with the dimension
 * ({@code data/legacyconnector_weather.dat}). Everything else still comes from the overworld. A new dimension starts with the
 * overworld's current weather. NeoForge already sends weather packets only to the players in that dimension; {@code /weather} run
 * there sets that dimension's weather ({@code WeatherCommandOwnWeatherMixin}).
 */
public final class DimensionWeather extends SavedData {
    private static final String NAME = "legacyconnector_weather";
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Weather");

    /** Implemented by {@link DerivedLevelData} (mixin): the weather it answers with instead of the overworld's, or null. */
    public interface Holder {
        DimensionWeather legacyconnector$ownWeather();

        void legacyconnector$setOwnWeather(DimensionWeather weather);
    }

    public boolean raining;
    public boolean thundering;
    public int rainTime;
    public int thunderTime;
    public int clearWeatherTime;

    public static void register(net.neoforged.bus.api.IEventBus gameBus) {
        gameBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.neoforge.event.level.LevelEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel level) attach(level);
        });
    }

    /** Whether a level is a legacy mod's dimension (any legacy version), not the overworld. */
    public static boolean legacyDimension(Level level) {
        if (level.dimension() == Level.OVERWORLD) return false;
        var location = level.dimension().identifier();
        try {
            if (org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.idOf(location) != null) return true;
        } catch (RuntimeException | LinkageError ignored) {
            // no 1.7.10 dimensions
        }
        try {
            return org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.idOf(location) != null;
        } catch (RuntimeException | LinkageError ignored) {
            return false;
        }
    }

    private static void attach(ServerLevel level) {
        if (!LegacyConfig.dimensionOwnWeather()) return;
        if (!(level.getLevelData() instanceof DerivedLevelData derived) || !(derived instanceof Holder holder)) return;
        if (!level.dimensionType().hasSkyLight() || !legacyDimension(level)) return;
        try {
            ServerLevelData overworld = level.getServer().getWorldData().overworldData();
            DimensionWeather weather = level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(() -> {
                DimensionWeather fresh = new DimensionWeather();
                fresh.raining = overworld.isRaining();
                fresh.thundering = overworld.isThundering();
                fresh.rainTime = overworld.getRainTime();
                fresh.thunderTime = overworld.getThunderTime();
                fresh.clearWeatherTime = overworld.getClearWeatherTime();
                fresh.setDirty();
                return fresh;
            }, DimensionWeather::load, null), NAME);
            holder.legacyconnector$setOwnWeather(weather);
            level.setRainLevel(weather.raining ? 1.0F : 0.0F);
            level.setThunderLevel(weather.thundering ? 1.0F : 0.0F);
        } catch (RuntimeException e) {
            LOG.warn("Dimension {} keeps the overworld's weather: its own could not be set up", level.dimension().identifier(), e);
        }
    }

    /** The level whose weather a command run from {@code source} changes: its own dimension when that has weather of its own. */
    public static ServerLevel commandLevel(ServerLevel overworld, net.minecraft.commands.CommandSourceStack source) {
        ServerLevel here = source == null ? null : source.getLevel();
        if (here != null && here.getLevelData() instanceof Holder holder && holder.legacyconnector$ownWeather() != null) return here;
        return overworld;
    }

    private static DimensionWeather load(CompoundTag tag, HolderLookup.Provider registries) {
        DimensionWeather weather = new DimensionWeather();
        weather.raining = tag.getBooleanOr("raining", false);
        weather.thundering = tag.getBooleanOr("thundering", false);
        weather.rainTime = tag.getIntOr("rainTime", 0);
        weather.thunderTime = tag.getIntOr("thunderTime", 0);
        weather.clearWeatherTime = tag.getIntOr("clearWeatherTime", 0);
        return weather;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putBoolean("raining", raining);
        tag.putBoolean("thundering", thundering);
        tag.putInt("rainTime", rainTime);
        tag.putInt("thunderTime", thunderTime);
        tag.putInt("clearWeatherTime", clearWeatherTime);
        return tag;
    }
}
