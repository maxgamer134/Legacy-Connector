package org.kylebeep.legacyconnector.mixinplugin.late;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;

/** Prints how fast the game's tools dig some blocks. */
public final class OwnToolRuleRun {
    private OwnToolRuleRun() {}

    static class Carved extends Block {
        Carved() {
            super(Material.rock);
        }

        @Override
        public boolean isToolEffective(String type, int metadata) {
            return "axe".equals(type);
        }
    }

    static class Plain extends Block {
        Plain() {
            super(Material.rock);
        }
    }

    static class Carved1122 extends legacyconnector.v1_12_2.net.minecraft.block.Block {
        Carved1122() {
            super(legacyconnector.v1_12_2.net.minecraft.block.material.Material.ROCK);
        }

        @Override
        public boolean isToolEffective(String type, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            return "axe".equals(type);
        }
    }

    public static void main(String[] args) throws Exception {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
        var blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
        try (var game = new RunningGame()) {
            var carved = new Carved();
            var carvedHost = LegacyBlockAdapter.create(carved).block();
            carved.mcc$modern = carvedHost; // as its registration does
            dig("1.7.10", registered("carved", carvedHost));
            var axe = legacyconnector.v1_7_10.net.minecraft.init.Items.iron_axe;
            var pickaxe = legacyconnector.v1_7_10.net.minecraft.init.Items.iron_pickaxe;
            System.out.println("1.7.10 asked by a mod axe=" + axe.getDigSpeed(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(axe), carved, 0)
                    + " pickaxe=" + pickaxe.getDigSpeed(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(pickaxe), carved, 0));
            dig("plain", registered("plain", LegacyBlockAdapter.create(new Plain()).block()));
            var later = new Carved1122();
            var host = new Legacy1122PlainBlock(later, BlockBehaviour.Properties.of());
            later.mcc$modern = host;
            dig("1.12.2", registered("later", host));
            dig("stone", net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        } finally {
            blocks.restore();
        }
        System.exit(0);
    }

    /** A tool's rules compare the block's key with theirs. */
    private static BlockState registered(String name, net.minecraft.world.level.block.Block block) {
        return net.minecraft.core.Registry.register(BuiltInRegistries.BLOCK, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("own_tool_rule", name), block).defaultBlockState();
    }

    private static void dig(String name, BlockState state) {
        System.out.println(name + " axe=" + new ItemStack(Items.IRON_AXE).getDestroySpeed(state) + " pickaxe=" + new ItemStack(Items.IRON_PICKAXE).getDestroySpeed(state)
                + " sword=" + new ItemStack(Items.IRON_SWORD).getDestroySpeed(state) + " stick=" + new ItemStack(Items.STICK).getDestroySpeed(state)
                + " stone axe=" + new ItemStack(Items.STONE_AXE).getDestroySpeed(state));
    }
}
