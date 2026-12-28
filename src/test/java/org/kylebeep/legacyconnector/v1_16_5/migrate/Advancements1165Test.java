package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementRequirements;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.advancements.AdvancementTree;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.16's advancement rewards, requirement count and tree nodes ({@link Advancements1165}). */
class Advancements1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    // ids built when used: a Minecraft class loaded before the bootstrap above would fix FMLEnvironment's dist as null for the other tests of the JVM
    private static Identifier table() {
        return Identifier.fromNamespaceAndPath("mod", "chests/a");
    }

    private static Identifier recipe() {
        return Identifier.fromNamespaceAndPath("mod", "r");
    }

    @Test
    void builderListsReadAndAddThroughTheBuilder() {
        AdvancementRewards.Builder builder = new AdvancementRewards.Builder();
        List<Identifier> loot = Advancements1165.builderLoot(builder);
        assertTrue(loot.isEmpty());
        loot.add(table());
        Advancements1165.builderRecipes(builder).add(recipe());
        assertEquals(List.of(table()), Advancements1165.builderLoot(builder));
        AdvancementRewards rewards = builder.build();
        assertArrayEquals(new Identifier[] {table()}, Advancements1165.rewardLoot(rewards));
        assertArrayEquals(new Identifier[] {recipe()}, Advancements1165.rewardRecipes(rewards));
    }

    @Test
    void requirementGroupsAndTreeNodes() {
        Advancement root = new Advancement(Optional.empty(), Optional.empty(), AdvancementRewards.EMPTY, java.util.Map.of(),
                new AdvancementRequirements(List.of(List.of("a", "b"), List.of("c"))), false);
        AdvancementHolder holder = new AdvancementHolder(Identifier.fromNamespaceAndPath("mod", "root"), root);
        assertEquals(2, Advancements1165.getMaxCriteraRequired(holder));
        AdvancementTree tree = new AdvancementTree();
        tree.addAll(List.of(holder));
        AdvancementNode node = Advancements1165.of(tree, holder);
        assertSame(holder, node.holder());
        Advancement other = new Advancement(Optional.empty(), Optional.empty(), AdvancementRewards.EMPTY, java.util.Map.of(),
                AdvancementRequirements.EMPTY, false);
        assertEquals(null, Advancements1165.of(tree, new AdvancementHolder(holder.id(), other)), "another object with the same id");
        assertTrue(!Advancements1165.getChildren(holder).iterator().hasNext(), "no server, no client: no tree holds it");
    }
}
