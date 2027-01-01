package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import legacyconnector.v1_7_10.cpw.mods.fml.client.GuiModList;
import legacyconnector.v1_7_10.cpw.mods.fml.client.IModGuiFactory;
import legacyconnector.v1_7_10.cpw.mods.fml.common.DummyModContainer;
import legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer;
import legacyconnector.v1_7_10.cpw.mods.fml.common.ModMetadata;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerEnchantment;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerRepair;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.MobSpawnerBaseLogic;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.world.Explosion;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraft.world.storage.ISaveHandler;
import legacyconnector.v1_7_10.net.minecraft.world.storage.SaveHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/**
 * Coremod hooks at the start or the end of whole methods, called through the shim's own methods or the entry the mixin of the place calls. Each hook is bound as a
 * start binds it, and runs once.
 */
class CoremodSitesEditsTest {
    public static final List<String> TOLD = new ArrayList<>();

    public static class Hooks {
        public static long millis = 25L;

        public static void migrate(NBTTagCompound tag) {
            TOLD.add("tag");
            tag.setByte("Count", (byte) 7);
        }

        public static NBTTagCompound swapped(NBTTagCompound tag) {
            TOLD.add("tile " + tag.getString("id"));
            tag.setString("id", "Furnace");
            return tag;
        }

        public static void ownData(EntityPlayer player, NBTTagCompound tag) {
            tag.setInteger("own", tag.getInteger("own") + 1);
        }

        public static float halved(EntityPlayer player, DamageSource source, float amount) {
            TOLD.add("hurt " + amount);
            return amount / 2;
        }

        public static void shrink(Explosion e) {
            TOLD.add("explosion " + e.explosionSize + " " + e.isFlaming + " " + e.isSmoking);
            e.explosionSize /= 2;
            e.isSmoking = false;
        }

        public static boolean refuse(Explosion e) {
            return true;
        }

        public static ItemStack crafted(InventoryCrafting grid, World world) {
            TOLD.add("lookup");
            return new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.diamond, 3);
        }

        public static boolean tick(World world, int x, int y, int z, Random random) {
            TOLD.add("leaves " + x + " " + y + " " + z);
            return y > 60;
        }

        public static boolean neighbour(Block block, World world, int x, int y, int z, Block other) {
            TOLD.add("trapdoor " + (other == legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone));
            return y > 60;
        }

        public static boolean kept(World world, int x, int y, int z) {
            return y > 60;
        }

        public static void upright(Block block, IBlockAccess world, int x, int y, int z) {
            if (x == 1) block.setBlockBounds(0, 0, 0, 0.5F, 1, 1);
        }

        public static boolean cold(int x, int y, int z) {
            return y > 100;
        }

        public static float warmer(BiomeGenBase biome, int x, int y, int z, float own) {
            return own + 1;
        }

        public static void tracked(Entity entity) {
            TOLD.add("tracked");
        }

        public static boolean always(MobSpawnerBaseLogic logic) {
            return true;
        }

        public static void chunkSet(Chunk chunk, int x, int y, int z, Block block, int meta) {
            TOLD.add("set " + x + " " + y + " " + z + " " + meta);
        }

        public static boolean skipDraw(Tessellator t) {
            return true;
        }

        public static void dearer(ContainerRepair c) {
            TOLD.add("anvil " + c.maximumCost);
            c.maximumCost += 5;
        }

        public static void levels(ContainerEnchantment c, IInventory changed) {
            TOLD.add("enchanting " + (changed == c.tableInventory));
            c.enchantLevels = new int[] {5, 0, 9};
        }

        public static void buttons(GuiModList list) {
            TOLD.add("list of mods");
        }

        public static IModGuiFactory factory(ModContainer mod) {
            TOLD.add("factory");
            return FACTORY;
        }
    }

    private static final IModGuiFactory FACTORY = new IModGuiFactory() {
        @Override
        public void initialize(legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc) {}

        @Override
        public Class<? extends GuiScreen> mainConfigGuiClass() {
            return GuiScreen.class;
        }

        @Override
        public Set<RuntimeOptionCategoryElement> runtimeGuiCategories() {
            return Set.of();
        }

        @Override
        public RuntimeOptionGuiHandler getHandlerFor(RuntimeOptionCategoryElement element) {
            return null;
        }
    };

    @BeforeAll
    static void boot() {
        GameForTests.entities();
        TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void forget() {
        TOLD.clear();
    }

    interface Body {
        void run() throws Exception;
    }

    /** The hook listed at the place while {@code run} runs. */
    @SuppressWarnings("unchecked")
    private static void with(CoremodSites.Site site, String name, String desc, String op, Body run) throws Exception {
        var modsField = LegacyMods.class.getDeclaredField("MODS");
        modsField.setAccessible(true);
        var mods = (List<LegacyModRecord>) modsField.get(null);
        List<LegacyModRecord> previous = new ArrayList<>(mods);
        var meta = new com.google.gson.JsonObject();
        meta.addProperty("modernId", "test");
        var rec = new LegacyModRecord("1.7.10", "test", Hooks.class.getName(), null, null, meta);
        rec.mainClass = Hooks.class;
        var ready = CoremodSites.class.getDeclaredField("ready");
        var list = CoremodSites.Site.class.getDeclaredField("listed");
        var any = CoremodSites.Site.class.getDeclaredField("any");
        var hooks = CoremodSites.Site.class.getDeclaredField("hooks");
        for (var f : List.of(ready, list, any, hooks)) f.setAccessible(true);
        Object readyBefore = ready.get(null), hooksBefore = hooks.get(site), anyBefore = any.get(site);
        var listed = new CoremodSites.Listed("test#head", Hooks.class.getName().replace('.', '/'), name, desc, op);
        try {
            mods.clear();
            mods.add(rec);
            ready.set(null, true);
            ((List<Object>) list.get(site)).add(listed);
            any.set(site, true);
            hooks.set(site, null);
            assertTrue(site.active(), name + " is bound");
            run.run();
            assertEquals(0, site.failureCount(), name);
        } finally {
            ((List<Object>) list.get(site)).remove(listed);
            any.set(site, anyBefore);
            hooks.set(site, hooksBefore);
            ready.set(null, readyBefore);
            mods.clear();
            mods.addAll(previous);
        }
    }

    private static final String TAG = "Lnet/minecraft/nbt/NBTTagCompound;", WORLD = "Lnet/minecraft/world/World;", BLOCK = "Lnet/minecraft/block/Block;";

    @Test
    void aStackIsReadFromWhatTheHookLeft() throws Exception {
        NBTTagCompound tag = new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, 2).writeToNBT(new NBTTagCompound());
        with(CoremodSitesEdits.STACK_LOADING, "migrate", "(" + TAG + ")V", "", () -> assertEquals(7, ItemStack.mcc$get$stackSize(ItemStack.loadItemStackFromNBT(tag))));
        assertEquals(List.of("tag"), TOLD);
    }

    @Test
    void aTileEntityIsReadFromTheTagTheHookAnswers() throws Exception {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("id", "old_oven");
        assertNull(TileEntity.createAndLoadEntity((NBTTagCompound) tag.copy()));
        with(CoremodSitesEdits.TILE_LOADING_TAG, "swapped", "(" + TAG + ")" + TAG, "", () -> assertNotNull(TileEntity.createAndLoadEntity(tag)));
        assertEquals(List.of("tile old_oven"), TOLD);
    }

    @Test
    void aPlayersDataPassesTheHookOnTheWayOutAndIn() throws Exception {
        NBTTagCompound tag = new NBTTagCompound();
        String desc = "(Lnet/minecraft/entity/player/EntityPlayer;" + TAG + ")V";
        with(CoremodSitesEdits.PLAYER_WRITE, "ownData", desc, "", () -> CoremodSitesEdits.playerData((EntityPlayer) null, tag, true));
        assertEquals(1, tag.getInteger("own"));
        with(CoremodSitesEdits.PLAYER_READ, "ownData", desc, "", () -> CoremodSitesEdits.playerData((EntityPlayer) null, tag, false));
        assertEquals(2, tag.getInteger("own"));
    }

    @Test
    void theDamageOfAPlayerIsWhatTheHookAnswers() throws Exception {
        var source = BlocksLevel.of(Map.of()).withServer().withDamage().damageSources().cactus();
        with(CoremodSitesEdits.PLAYER_HURT_AMOUNT, "halved", "(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/util/DamageSource;F)F", "",
                () -> assertEquals(2.0F, CoremodSitesEdits.playerHurt(null, source, 4.0F)));
        assertEquals(List.of("hurt 4.0"), TOLD);
    }

    @Test
    void anExplosionIsChangedOrRefusedBeforeItStarts() throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer().withDamage();
        var modern = new net.minecraft.world.level.Explosion(level, null, 1, 2, 3, 4.0F, true, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        assertNull(CoremodSitesEdits.explosion(modern, level, true, true), "no hook");
        with(CoremodSitesEdits.EXPLOSION, "shrink", "(Lnet/minecraft/world/Explosion;)V", "", () -> assertEquals(
                new CoremodSitesEdits.Blast(false, 2.0F, 1, 2, 3, true, false), CoremodSitesEdits.explosion(modern, level, true, true)));
        assertEquals(List.of("explosion 4.0 true true"), TOLD);
        with(CoremodSitesEdits.EXPLOSION, "refuse", "(Lnet/minecraft/world/Explosion;)Z", "", () -> assertTrue(CoremodSitesEdits.explosion(modern, level, true, true).cancelled()));
    }

    @Test
    void aGridTheHookAnswersForMakesItsStack() throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer();
        var grid = new TransientCraftingContainer(null, 3, 3);
        assertNull(CoremodSitesEdits.crafting(grid, level));
        with(CoremodSitesEdits.CRAFTING, "crafted", "(Lnet/minecraft/inventory/InventoryCrafting;" + WORLD + ")Lnet/minecraft/item/ItemStack;", "", () -> {
            var made = CoremodSitesEdits.crafting(grid, level);
            assertEquals(Items.DIAMOND, made.getItem());
            assertEquals(3, made.getCount());
        });
        assertEquals(List.of("lookup"), TOLD);
    }

    /** The number a hook leaves in the container of the anvil is the cost the player sees. */
    @Test
    void theAnvilCostsWhatTheHookLeft() throws Exception {
        var menu = new AnvilMenu(2, new Inventory(null));
        menu.setMaximumCost(12);
        assertNull(CoremodSitesEdits.anvil(menu), "no hook");
        with(CoremodSitesEdits.ANVIL, "dearer", "(Lnet/minecraft/inventory/ContainerRepair;)V", "", () -> assertEquals(17, CoremodSitesEdits.anvil(menu)[0]));
        assertEquals(List.of("anvil 12"), TOLD);
    }

    /** An array a hook puts into the container's field is what the table offers, and the field is the table's own again. */
    @Test
    void theTableOffersTheLevelsTheHookLeft() throws Exception {
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        // the menu asks its player for the seed: a player without a world is enough
        var player = (net.minecraft.world.entity.player.Player) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(net.minecraft.server.level.ServerPlayer.class);
        var menu = new EnchantmentMenu(2, new Inventory(player));
        with(CoremodSitesEdits.ENCHANTING, "levels", "(Lnet/minecraft/inventory/ContainerEnchantment;Lnet/minecraft/inventory/IInventory;)V", "",
                () -> CoremodSitesEdits.enchanting(menu, menu.slots.get(0).container));
        assertEquals(List.of("enchanting true"), TOLD);
        assertEquals(List.of(5, 0, 9), java.util.Arrays.stream(menu.costs).boxed().toList());
        assertSame(menu.costs, ((ContainerEnchantment) org.kylebeep.legacyconnector.v1_7_10.gui.ModernContainers1710.of(menu)).enchantLevels);
    }

    @Test
    void leavesTrapdoorsAndFluidsAskFirst() throws Exception {
        BlockPos high = new BlockPos(1, 70, 3), low = new BlockPos(1, 50, 3);
        var level = BlocksLevel.of(Map.of(high, Blocks.LAVA.defaultBlockState(), low, Blocks.LAVA.defaultBlockState(), high.above(), Blocks.STONE.defaultBlockState())).withServer();
        with(CoremodSitesEdits.LEAVES, "tick", "(" + WORLD + "IIILjava/util/Random;)Z", "", () -> {
            assertTrue(CoremodSitesEdits.leavesTicked(Blocks.OAK_LEAVES.defaultBlockState(), level, high));
            assertFalse(CoremodSitesEdits.leavesTicked(Blocks.OAK_LEAVES.defaultBlockState(), level, low));
        });
        with(CoremodSitesEdits.TRAPDOOR, "neighbour", "(" + BLOCK + WORLD + "III" + BLOCK + ")Z", "", () -> {
            assertTrue(CoremodSitesEdits.trapdoorTold(Blocks.OAK_TRAPDOOR.defaultBlockState(), level, high, Blocks.STONE));
            assertFalse(CoremodSitesEdits.trapdoorTold(Blocks.OAK_TRAPDOOR.defaultBlockState(), level, low, Blocks.DIRT));
        });
        assertEquals(List.of("leaves 1 70 3", "leaves 1 50 3", "trapdoor true", "trapdoor false"), TOLD);
        with(CoremodSitesEdits.LIQUID_MIX, "kept", "(" + WORLD + "III)Z", "", () -> {
            assertTrue(CoremodSitesEdits.liquidKept(level, high));
            assertFalse(CoremodSitesEdits.liquidKept(level, low));
            assertFalse(CoremodSitesEdits.liquidKept(level, high.above()), "only a fluid");
        });
    }

    @Test
    void aSlabTakesTheBoundsTheHookSets() throws Exception {
        var level = BlocksLevel.of(Map.of());
        var state = Blocks.STONE_SLAB.defaultBlockState();
        var own = Shapes.box(0, 0, 0, 1, 0.5, 1);
        with(CoremodSitesEdits.SLAB_BOUNDS, "upright", "(" + BLOCK + "Lnet/minecraft/world/IBlockAccess;III)V", "", () -> {
            assertEquals(new AABB(0, 0, 0, 0.5, 1, 1), CoremodSitesEdits.slab(state, level, new BlockPos(1, 5, 1), own).bounds());
            assertSame(own, CoremodSitesEdits.slab(state, level, new BlockPos(2, 5, 1), own));
            assertSame(own, CoremodSitesEdits.slab(state, EmptyBlockGetter.INSTANCE, new BlockPos(1, 5, 1), own));
        });
    }

    @Test
    void theTemperatureIsTheHooksNumber() throws Exception {
        float plains = BiomeGenBase.plains.getFloatTemperature(1, 50, 1);
        with(CoremodSitesEdits.TEMPERATURE, "cold", "(III)Z", "answers:true:0.05", () -> {
            assertEquals(0.05F, BiomeGenBase.plains.getFloatTemperature(1, 120, 1));
            assertEquals(plains, BiomeGenBase.plains.getFloatTemperature(1, 50, 1));
        });
        with(CoremodSitesEdits.TEMPERATURE, "cold", "(III)Z", "answers:true:0.05,false:0.7", () -> {
            assertEquals(0.05F, BiomeGenBase.plains.getFloatTemperature(1, 120, 1));
            assertEquals(0.7F, BiomeGenBase.plains.getFloatTemperature(1, 50, 1), "a method that returned on both answers");
        });
        with(CoremodSitesEdits.TEMPERATURE_RESULT, "warmer", "(Lnet/minecraft/world/biome/BiomeGenBase;IIIF)F", "",
                () -> assertEquals(plains + 1, BiomeGenBase.plains.getFloatTemperature(1, 50, 1)));
    }

    @Test
    void anEntityIsToldOnceAndLightningNever() throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer();
        with(CoremodSitesEdits.TRACKED, "tracked", "(Lnet/minecraft/entity/Entity;)V", "", () -> {
            CoremodSitesEdits.tracked(new net.minecraft.world.entity.item.ItemEntity(level, 0, 0, 0, new net.minecraft.world.item.ItemStack(Items.STICK)));
            CoremodSitesEdits.tracked(new net.minecraft.world.entity.LightningBolt(net.minecraft.world.entity.EntityType.LIGHTNING_BOLT, level));
        });
        assertEquals(List.of("tracked"), TOLD);
    }

    @Test
    void aSpawnerIsActiveWhenTheHookSaysSo() throws Exception {
        assertNull(CoremodSitesWorld.spawnerAnswer(null));
        with(CoremodSitesEdits.SPAWNER_ACTIVE, "always", "(Lnet/minecraft/tileentity/MobSpawnerBaseLogic;)Z", "answers:true:1", () -> {
            assertTrue(CoremodSitesWorld.spawnerListed());
            assertEquals(true, CoremodSitesWorld.spawnerAnswer(null));
        });
    }

    /** 1.7.10's chunk told the hook before it compared the old block with the new one. */
    @Test
    void theSameBlockWrittenAgainIsTold() throws Exception {
        var level = BlocksLevel.of(Map.of(new BlockPos(1, 5, 3), Blocks.STONE.defaultBlockState())).withServer();
        var world = World.mcc$wrap(level);
        with(CoremodSitesWorld.SET_BLOCK_PRE, "chunkSet", "(Lnet/minecraft/world/chunk/Chunk;III" + BLOCK + "I)V", "", () -> {
            assertFalse(world.setBlock(1, 5, 3, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, 0, 3));
            assertFalse(world.setBlockMetadataWithNotify(1, 5, 3, 0, 3));
        });
        assertEquals(2, TOLD.size(), TOLD.toString());
    }

    /** A static field read in place of the constant is asked each time. */
    @Test
    void aFieldInPlaceOfAConstantIsReadEachTime() throws Exception {
        with(CoremodSites.TICK_MILLIS, "millis", "J", "", () -> {
            assertEquals(25L, CoremodSites.TICK_MILLIS.modify(0, 50L));
            Hooks.millis = 100L;
            assertEquals(100L, CoremodSites.TICK_MILLIS.modify(0, 50L));
        });
        Hooks.millis = 25L;
    }

    @Test
    void theClientsPlacesAnswerForTheMethod() throws Exception {
        with(CoremodSitesEdits.Client.TESSELLATOR, "skipDraw", "(Lnet/minecraft/client/renderer/Tessellator;)Z", "answers:true:0",
                () -> assertEquals(0, CoremodSitesEdits.Client.tessellatorDraws(null)));
        var mod = new DummyModContainer(new ModMetadata());
        assertNull(CoremodSitesEdits.Client.guiFactory(mod));
        with(CoremodSitesEdits.Client.GUI_FACTORY, "factory", "(Lcpw/mods/fml/common/ModContainer;)Lcpw/mods/fml/client/IModGuiFactory;", "",
                () -> assertSame(FACTORY, CoremodSitesEdits.Client.guiFactory(mod)));
        with(CoremodSitesEdits.Client.MOD_LIST, "buttons", "(Lcpw/mods/fml/client/GuiModList;)V", "", () -> CoremodSitesEdits.Client.modList(null));
        assertEquals(List.of("factory", "list of mods"), TOLD);
    }

    /** What a mod puts into {@code World.saveHandler} is what the world answers from then on. */
    @Test
    void aWorldKeepsTheSaveHandlerItIsGiven() {
        ISaveHandler mine = new ISaveHandler() {
            @Override
            public void checkSessionLock() {}

            @Override
            public void flush() {}

            @Override
            public File getWorldDirectory() {
                return new File("elsewhere");
            }

            @Override
            public File getMapFileFromName(String name) {
                return new File("elsewhere", name + ".dat");
            }

            @Override
            public String getWorldDirectoryName() {
                return "elsewhere";
            }
        };
        World world = new World(mine, "own", null, (legacyconnector.v1_7_10.net.minecraft.world.WorldSettings) null) {};
        assertSame(mine, world.getSaveHandler());
        World.mcc$set$saveHandler(world, null);
        assertTrue(world.getSaveHandler() instanceof SaveHandler);
        World.mcc$set$saveHandler(world, mine);
        assertSame(mine, World.mcc$get$saveHandler(world));
    }
}
