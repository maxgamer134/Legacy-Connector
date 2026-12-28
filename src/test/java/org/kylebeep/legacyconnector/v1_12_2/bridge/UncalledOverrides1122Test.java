package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock;
import org.kylebeep.legacyconnector.v1_12_2.entity.EntityHost1122;
import testmod1122.Overrides1122;

/** Overrides of 1.12.2 mods that only the old game called (tools/compat/uncalled_overrides.py lists them). */
class UncalledOverrides1122Test {
    private static final BlockPos AT = new BlockPos(1, 64, 2);

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.living();
        GameForTests.entities();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
        if (BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    @Test
    void aBlockHearsItsNeighbourChange() throws Exception {
        var watcher = new Overrides1122.Watcher();
        watcher.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("overrides", "watcher"));
        var modern = new Legacy1122PlainBlock(watcher, BlockBehaviour.Properties.of());
        watcher.mcc$modern = modern;
        var state = modern.defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state));
        assertEquals(state, state.updateShape(Direction.UP, Blocks.STONE.defaultBlockState(), level, AT, AT.above()));
        assertEquals(List.of("1 64 2 from 1 65 2"), watcher.heard);
    }

    /** The bar shows seven points; the attribute, which the damage follows, stays. */
    @Test
    void specialArmorIsShownInTheBarAlone() throws Exception {
        var items = OpenItemRegistry.open();
        try {
            var suit = Registry.register(BuiltInRegistries.ITEM, Identifier.fromNamespaceAndPath("testmod", "overrides_suit"),
                    new Legacy1122Item(new Overrides1122.Suit(), 0, new net.minecraft.world.item.Item.Properties()));
            var player = AServerPlayer.of(BlocksLevel.of(Map.of()), GameType.SURVIVAL);
            assertEquals(3, ArmorBridge1122.displayed(player, 3), "nothing worn");
            player.getInventory().armor.set(EquipmentSlot.CHEST.getIndex(), new ItemStack(suit));
            assertEquals(10, ArmorBridge1122.displayed(player, 3));
            assertEquals(0, player.getArmorValue());
        } finally {
            items.restore();
        }
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void theCrosshairFindsAnEntityByItsBorder() throws Exception {
        var level = BlocksLevel.of(Map.of());
        var world = WorldBridge1122.wrap(level);
        var type = (EntityType) EntityType.MARKER;
        assertEquals(1.5F, new EntityHost1122(type, level, new Overrides1122.Wide(world)).getPickRadius());
        assertEquals(0.0F, new EntityHost1122(type, level, new Overrides1122.Quiet(world)).getPickRadius());
    }
}
