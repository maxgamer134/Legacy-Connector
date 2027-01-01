package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_6_4.forward.EntitySounds164;
import legacyconnector.v1_7_10.net.minecraft.client.audio.ISound;
import legacyconnector.v1_7_10.net.minecraft.client.audio.SoundManager;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Statics that hold a level, its chunks or its entities let go of them when the world is left. */
class HeldAfterWorldTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static Object field(String type, String name) throws ReflectiveOperationException {
        var f = Class.forName(type).getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null);
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> map(String type, String name) throws ReflectiveOperationException {
        return (Map<Object, Object>) field(type, name);
    }

    private static final class Silent extends SoundManager {
        Silent() {
            super(null);
        }

        @Override
        public void playSound(ISound sound) {}

        @Override
        public boolean isSoundPlaying(ISound sound) {
            return true;
        }
    }

    @Test
    void soundsBoundToEntities() throws Exception {
        var bound = map("legacyconnector.v1_6_4.forward.EntitySounds164", "BOUND");
        bound.clear();
        var manager = new Silent();
        Entity gone = Allocated.of(EntityItem.class), here = Allocated.of(EntityItem.class), other = Allocated.of(EntityItem.class);
        EntitySounds164.play(manager, "mob.test", gone, 1, 1);
        EntitySounds164.play(manager, "mob.test", here, 1, 1);
        Entity.mcc$set$isDead(gone, true);
        EntitySounds164.play(manager, "mob.test", other, 1, 1);
        assertEquals(2, bound.size(), "an entity that is gone stays until the world is left");
        assertTrue(EntitySounds164.playing(manager, here), "one that is there keeps its sound");
        WorldStateReset.clientLoggedOut();
        assertEquals(Map.of(), new HashMap<>(bound));
        assertFalse(EntitySounds164.playing(manager, here));
    }

    @Test
    void sectionsAModKeepsOutsideTheGrid() throws Exception {
        var type = Class.forName("org.kylebeep.legacyconnector.client.DetachedSection");
        var make = type.getDeclaredConstructor(Object.class, int.class, int.class, int.class);
        make.setAccessible(true);
        Object owner = new Object(), section = make.newInstance(owner, 0, 0, 0);
        BlockEntity chest = Allocated.of(net.minecraft.world.level.block.entity.ChestBlockEntity.class);
        Allocated.set(section, type, "blockEntities", List.of(chest));
        Allocated.set(section, type, "dirty", false);
        @SuppressWarnings("unchecked")
        var live = (List<Object>) field(type.getName(), "LIVE");
        live.add(section);
        try {
            WorldStateReset.clientLoggedOut();
            var kept = type.getDeclaredField("blockEntities");
            kept.setAccessible(true);
            assertEquals(List.of(), kept.get(section));
            assertTrue((boolean) type.getMethod("isDirty").invoke(section), "it compiles again in the next world");
            assertTrue(live.contains(section), "the mod still has it");
        } finally {
            live.remove(section);
        }
    }

    @Test
    void writesOfAStoppingServer() throws Exception {
        String type = "org.kylebeep.legacyconnector.v1_7_10.bridge.RawStorageWrites";
        LevelChunk chunk = Allocated.of(LevelChunk.class);
        map(type, "LIGHT").put(Allocated.of(ServerLevel.class), new it.unimi.dsi.fastutil.longs.LongOpenHashSet());
        map(type, "CHANGES").put(chunk, new int[1]);
        map(type, "BLOCK_ENTITIES").put(chunk, new it.unimi.dsi.fastutil.longs.LongOpenHashSet());
        @SuppressWarnings("unchecked")
        var sky = (java.util.Set<Object>) field(type, "SKY");
        sky.add(chunk);
        WorldStateReset.serverStopped();
        for (String name : List.of("LIGHT", "CHANGES", "BLOCK_ENTITIES")) assertTrue(map(type, name).isEmpty(), name);
        assertTrue(sky.isEmpty(), "SKY");
    }

    @Test
    void biomeArraysOfAStoppingServer() throws Exception {
        org.kylebeep.legacyconnector.v1_12_2.bridge.ChunkBiomes1122.array(Allocated.of(ServerLevel.class), Allocated.of(LevelChunk.class), () -> new byte[256]);
        var views = map("org.kylebeep.legacyconnector.v1_12_2.bridge.ChunkBiomes1122", "VIEWS");
        assertFalse(views.isEmpty());
        WorldStateReset.serverStopped();
        assertTrue(views.isEmpty());
    }

    @Test
    void tileEntitiesOfUnfinishedChunksAndStacksOfWorkers() throws Exception {
        var tiles = map("org.kylebeep.legacyconnector.v1_7_10.adapter.GenerationTiles", "KEPT");
        var stacks = map("org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122", "WORKERS_TOUCHED");
        tiles.put(Allocated.of(ServerLevel.class), new HashMap<>());
        stacks.put(Thread.currentThread(), new java.util.HashSet<>());
        WorldStateReset.serverStopped();
        assertTrue(tiles.isEmpty());
        assertTrue(stacks.isEmpty());
    }

    @Test
    void thePlayerClassOfABetaServer() throws Exception {
        var donors = map("org.kylebeep.legacyconnector.vb1_7_3.PlayerClassOverridesB173", "DONORS");
        donors.put(java.util.UUID.randomUUID(), Allocated.of(legacyconnector.vb1_7_3.net.minecraft.entity.player.ClientPlayerEntity.class));
        WorldStateReset.clientLoggedOut();
        assertTrue(donors.isEmpty(), "the next server has not handed it over");
    }

    @Test
    void theTemplatesOfAWorldFolder() {
        var saves = new java.io.File("build", "held-after-world");
        var before = new legacyconnector.v1_12_2.net.minecraft.world.storage.SaveHandler(saves, "same name", false, null).getStructureTemplateManager();
        var again = new legacyconnector.v1_12_2.net.minecraft.world.storage.SaveHandler(saves, "same name", false, null);
        assertTrue(before == again.getStructureTemplateManager(), "one per world folder while the world runs");
        WorldStateReset.serverStopped();
        assertFalse(before == again.getStructureTemplateManager(), "the next world of that name reads its own");
    }

    private static List<net.minecraft.world.item.crafting.RecipeHolder<?>> smelting(net.minecraft.world.item.Item result) {
        return List.of(new net.minecraft.world.item.crafting.RecipeHolder<>(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("changing", "smelted"),
                new net.minecraft.world.item.crafting.SmeltingRecipe("", net.minecraft.world.item.crafting.CookingBookCategory.MISC,
                        net.minecraft.world.item.crafting.Ingredient.of(net.minecraft.world.item.Items.STICK), new net.minecraft.world.item.ItemStack(result), 0, 200)));
    }

    /** A server's /reload fills the client's recipe manager anew; it stays the same object. */
    @Test
    void aFurnaceAnswerFollowsTheRecipesTheServerSends() throws Exception {
        var registries = net.minecraft.core.RegistryAccess.EMPTY;
        var manager = new net.minecraft.world.item.crafting.RecipeManager(registries);
        var ask = legacyconnector.v1_7_10.net.minecraft.item.crafting.FurnaceRecipes.class.getDeclaredMethod("mcc$smelted",
                net.minecraft.world.item.crafting.RecipeManager.class, net.minecraft.world.level.Level.class, net.minecraft.core.HolderLookup.Provider.class,
                net.minecraft.world.item.Item.class);
        ask.setAccessible(true);
        for (var result : List.of(net.minecraft.world.item.Items.BONE, net.minecraft.world.item.Items.COAL)) {
            manager.replaceRecipes(smelting(result));
            var got = (net.minecraft.world.item.ItemStack) ask.invoke(null, manager, null, registries, net.minecraft.world.item.Items.STICK);
            assertEquals(result, got.getItem());
        }
    }
}
