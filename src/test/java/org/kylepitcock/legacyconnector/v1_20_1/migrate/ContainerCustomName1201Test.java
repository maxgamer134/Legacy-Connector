package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.LockCode;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The legacy {@code BaseContainerBlockEntity.setCustomName(Component)} (gone in 1.21.1) names the container and leaves its contents alone: a mod that
 * renames a container in play must not empty it.
 */
class ContainerCustomName1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void renamingAContainerKeepsItsItems() {
        ChestBlockEntity chest = new ChestBlockEntity(BlockPos.ZERO, Blocks.CHEST.defaultBlockState());
        ItemStack diamonds = new ItemStack(Items.DIAMOND, 5);
        chest.setItem(3, diamonds);
        Component name = Component.literal("Vault");
        GapCompat.setCustomName(chest, name);
        assertEquals(name, chest.getCustomName());
        assertSame(diamonds, chest.getItem(3), "the contents stay as they were");
        GapCompat.containerSetCustomName(chest, Component.literal("Vault 2"));
        assertEquals("Vault 2", chest.getCustomName().getString());
        assertEquals(5, chest.getItem(3).getCount());
    }

    @Test
    void theComponentFallbackKeepsLockItemsAndKeptComponents() {
        ChestBlockEntity chest = new ChestBlockEntity(BlockPos.ZERO, Blocks.CHEST.defaultBlockState());
        // a locked chest that also keeps a component of its own (lore: not one the container reads itself)
        var lore = new net.minecraft.world.item.component.ItemLore(List.of(Component.literal("old")));
        chest.applyComponents(net.minecraft.core.component.DataComponentMap.EMPTY, net.minecraft.core.component.DataComponentPatch.builder()
                .set(DataComponents.LOCK, new LockCode("key")).set(DataComponents.LORE, lore).build());
        chest.setItem(3, new ItemStack(Items.DIAMOND, 5));
        chest.setItem(7, new ItemStack(Items.STICK, 2));

        GapCompat.setCustomNameViaComponents(chest, Component.literal("Vault"));

        var after = chest.collectComponents();
        assertEquals("Vault", chest.getCustomName().getString());
        assertEquals(new LockCode("key"), after.get(DataComponents.LOCK), "the lock stays");
        assertEquals(lore, after.get(DataComponents.LORE), "a kept component stays");
        assertEquals(Items.DIAMOND, chest.getItem(3).getItem());
        assertEquals(5, chest.getItem(3).getCount());
        assertEquals(2, chest.getItem(7).getCount());
        assertTrue(chest.getItem(0).isEmpty());
    }
}
