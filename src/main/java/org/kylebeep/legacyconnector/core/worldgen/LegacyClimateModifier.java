package org.kylebeep.legacyconnector.core.worldgen;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Legacy mods changed the game's own biomes by writing their fields ({@code biome.temperature = 0.0F; biome.setEnableSnow();}: a winter mod makes the
 * forests snowy this way). This is the native way to say it: a biome modifier on the modern biome that sets its temperature (which also decides its grass
 * and foliage colour and whether it snows), downfall, precipitation and water colour. Only the vanilla biomes a mod changed get one; other biomes are
 * untouched. Config {@code legacy.biomeClimate}.
 */
public record LegacyClimateModifier(HolderSet<Biome> biomes, Optional<Float> temperature, Optional<Float> downfall, Optional<Boolean> precipitation,
        Optional<Integer> waterColor) implements BiomeModifier {
    public static final MapCodec<LegacyClimateModifier> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Biome.LIST_CODEC.fieldOf("biomes").forGetter(LegacyClimateModifier::biomes),
            Codec.FLOAT.optionalFieldOf("temperature").forGetter(LegacyClimateModifier::temperature),
            Codec.FLOAT.optionalFieldOf("downfall").forGetter(LegacyClimateModifier::downfall),
            Codec.BOOL.optionalFieldOf("precipitation").forGetter(LegacyClimateModifier::precipitation),
            Codec.INT.optionalFieldOf("water_color").forGetter(LegacyClimateModifier::waterColor)).apply(i, LegacyClimateModifier::new));
    public static final DeferredRegister<MapCodec<? extends BiomeModifier>> REGISTER = DeferredRegister.create(NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, "legacyconnector");

    static {
        REGISTER.register("legacy_climate", () -> CODEC);
    }

    @Override
    public MapCodec<? extends BiomeModifier> codec() {
        return CODEC;
    }

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.MODIFY || !biomes.contains(biome)) return;
        var climate = builder.getClimateSettings();
        temperature.ifPresent(climate::setTemperature);
        downfall.ifPresent(climate::setDownfall);
        precipitation.ifPresent(climate::setHasPrecipitation);
        waterColor.ifPresent(c -> builder.getSpecialEffects().waterColor(c));
    }

    /**
     * The modifier file of one vanilla biome a mod of {@code lane} changed. The legacy biome's fields are compared after every mod's init, so where several
     * mods of a lane write one biome the last write counts, as in the old game.
     */
    public static void contribute(Map<String, Supplier<byte[]>> out, String lane, Identifier biome, LegacyClimate.Change change) {
        JsonObject json = new JsonObject();
        json.addProperty("type", "legacyconnector:legacy_climate");
        json.addProperty("biomes", biome.toString());
        if (change.temperature() != null) json.addProperty("temperature", change.temperature());
        if (change.downfall() != null) json.addProperty("downfall", change.downfall());
        if (change.precipitation() != null) json.addProperty("precipitation", change.precipitation());
        if (change.waterColor() != null) json.addProperty("water_color", change.waterColor());
        // for user reports: which biome is colder or wetter because of a legacy mod
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Biomes").info("A legacy mod ({}) changed the climate of {}: {}", lane, biome, json);
        byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
        out.put("data/legacyconnector/neoforge/biome_modifier/climate_" + lane + "/" + biome.getPath() + ".json", () -> bytes);
    }
}
