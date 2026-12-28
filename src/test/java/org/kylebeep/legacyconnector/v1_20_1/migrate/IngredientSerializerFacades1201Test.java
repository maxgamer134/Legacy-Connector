package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper;
import legacyconnector.v1_20_1.net.minecraftforge.common.crafting.LegacyPartialNBTIngredient;
import legacyconnector.v1_20_1.net.minecraftforge.common.crafting.PartialNBTIngredient$Serializer;
import legacyconnector.v1_20_1.net.minecraftforge.common.crafting.StrictNBTIngredient$Serializer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Forge's nested ingredient serializers ({@code PartialNBTIngredient.Serializer.INSTANCE}): a mod writing an ingredient's JSON names its type with
 * {@code CraftingHelper.getID(PartialNBTIngredient.Serializer.INSTANCE)} and reads it back through the same serializer.
 */
class IngredientSerializerFacades1201Test {
    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        if (dist.get(null) == null) dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void theNestedSerializersAnswerForgesIds() {
        assertEquals(Identifier.fromNamespaceAndPath("forge", "partial_nbt"), CraftingHelper.getID(PartialNBTIngredient$Serializer.INSTANCE));
        assertEquals(Identifier.fromNamespaceAndPath("forge", "nbt"), CraftingHelper.getID(StrictNBTIngredient$Serializer.INSTANCE));
    }

    @Test
    void thePartialSerializerReadsForgesJson() {
        LegacyPartialNBTIngredient read = PartialNBTIngredient$Serializer.INSTANCE.parse(
                JsonParser.parseString("{\"type\":\"forge:partial_nbt\",\"item\":\"minecraft:stick\"}").getAsJsonObject());
        assertTrue(read.test(new ItemStack(Items.STICK)));
        assertFalse(read.test(new ItemStack(Items.APPLE)));
    }
}
