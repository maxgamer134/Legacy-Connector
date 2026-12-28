package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.level.block.Block;
import org.kylebeep.legacyconnector.core.pack.FarmlandPlants;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * The plants of mods for 1.13.2 to 1.20.1 that keep farmland, in the tag 1.21.1's farmland asks. Forge's patch of the farmland block was the same in
 * all of them. Only the hosted mods' blocks: a mod made for 1.21.1 tags its own, and the game's plants keep the game's rule.
 */
public final class FarmlandPlants1201 {
    private FarmlandPlants1201() {}

    public static void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA) return;
        Map<String, Set<String>> tags = new LinkedHashMap<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            Identifier id = BuiltInRegistries.BLOCK.getKey(block);
            if (LegacyCallers.hostedInPlace(id.getNamespace()) && keepsFarmland(block)) FarmlandPlants.add(tags, id.toString());
        }
        for (var e : tags.entrySet()) {
            Identifier tag = Identifier.parse(e.getKey());
            JsonArray values = new JsonArray();
            e.getValue().forEach(values::add);
            JsonObject json = new JsonObject();
            json.addProperty("replace", false);
            json.add("values", values);
            byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
            out.put("data/" + tag.getNamespace() + "/tags/block/" + tag.getPath() + ".json", () -> bytes);
        }
    }

    /** Forge's {@code FarmBlock.shouldMaintainFarmland}: an {@code IPlantable} that farmland sustains. */
    static boolean keepsFarmland(Block block) {
        return block instanceof IPlantable plant && FarmlandPlants.keeps(
                (field, soil) -> MiddleCompat.stateCanSustainPlant(field.getBlockState(soil), field, soil, Direction.UP, plant));
    }
}
