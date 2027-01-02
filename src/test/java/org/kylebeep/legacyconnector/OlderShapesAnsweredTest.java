package org.kylebeep.legacyconnector;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * A member a jar of an older version cannot have is never abstract in the shim (else its first call is an AbstractMethodError). The list comes from
 * {@code tools/compat/missing_interface_members.py}.
 */
class OlderShapesAnsweredTest {
    private static final String[] MEMBERS = {
        "v1_7_10.net.minecraft.client.renderer.entity.Render getEntityTexture",
        "v1_7_10.net.minecraft.world.gen.structure.StructureComponent writeStructureToNBT",
        "v1_7_10.net.minecraft.world.gen.structure.StructureComponent readStructureFromNBT",
        "v1_7_10.net.minecraft.inventory.IInventory getStackInSlotOnClosing",
        "v1_7_10.cpw.mods.fml.relauncher.IFMLLoadingPlugin getAccessTransformerClass",
        "v1_6_4.net.minecraft.network.INetworkManager getNetHandler",
        "v1_12_2.net.minecraft.block.properties.IProperty parseValue",
        "v1_12_2.net.minecraft.dispenser.IBlockSource getBlockState",
        "v1_12_2.net.minecraft.network.datasync.DataSerializer copyValue",
        "v1_12_2.net.minecraft.world.gen.IChunkGenerator isInsideStructure",
        "v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferInfo canHandle",
        "v1_12_2.mezz.jei.api.ingredients.IIngredientRenderer getTooltip",
    };

    @Test
    void noneOfThemIsAbstract() throws Exception {
        for (String member : MEMBERS) {
            String[] parts = member.split(" ");
            Class<?> type = Class.forName("legacyconnector." + parts[0], false, getClass().getClassLoader());
            List<Method> found = Arrays.stream(type.getDeclaredMethods()).filter(m -> m.getName().equals(parts[1])).toList();
            assertFalse(found.isEmpty(), member);
            for (Method m : found) assertFalse(Modifier.isAbstract(m.getModifiers()), member);
        }
    }
}
