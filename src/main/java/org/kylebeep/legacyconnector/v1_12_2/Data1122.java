package org.kylebeep.legacyconnector.v1_12_2;

import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;

/** Generated data for 1.12.2 content: enderman-carriable blocks, spawns (recipes and ore dictionary tags: the recipe pack, {@link org.kylebeep.legacyconnector.v1_12_2.bridge.RecipeBridge1122}). */
public final class Data1122 implements GeneratedPack.Contributor {
    @Override
    public void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        // the modern Patchouli reads book contents from the resource packs (clientside); only book.json stays in the mod jar's data folder
        if (type == PackType.CLIENT_RESOURCES) org.kylebeep.legacyconnector.compat.patchouli.PatchouliBooks1122.contribute(out);
        if (type != PackType.SERVER_DATA) return;
        org.kylebeep.legacyconnector.v1_12_2.bridge.RuntimeApis1122.generate(out);
        org.kylebeep.legacyconnector.v1_12_2.bridge.LegacyBiomes1122.contribute(out);
        org.kylebeep.legacyconnector.v1_12_2.bridge.LegacyWorldPresets1122.contribute(out);
        org.kylebeep.legacyconnector.v1_12_2.bridge.Spawns1122.contribute(out);
        org.kylebeep.legacyconnector.v1_12_2.bridge.BiomeBridge1122.contributeClimates(out);
        org.kylebeep.legacyconnector.v1_12_2.bridge.Records1122.contribute(out);
        org.kylebeep.legacyconnector.v1_12_2.bridge.Pictures1122.data(out);
        org.kylebeep.legacyconnector.v1_12_2.adapter.ArmorDye1122.contribute(out);
        org.kylebeep.legacyconnector.v1_12_2.bridge.ToolTags1122.contribute(out);
        org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122.contributeTags(out);
        org.kylebeep.legacyconnector.v1_12_2.bridge.CommonTags1122.contribute(out);
        org.kylebeep.legacyconnector.compat.bettercombat.BetterCombatWeapons1122.contribute(out);
        org.kylebeep.legacyconnector.v1_12_2.bridge.Enchantments1122.contribute(out);
        org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.contribute(out);
        if (org.kylebeep.legacyconnector.core.NativeMods.isLoaded("curios")) org.kylebeep.legacyconnector.compat.curios.CuriosBaubles1122.data(out);
        org.kylebeep.legacyconnector.compat.Compat1122.data(out);
    }
}
