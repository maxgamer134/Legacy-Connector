package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockContainer;
import legacyconnector.v1_12_2.net.minecraft.block.SoundType;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBlock;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;

/** What Forge 1.12.2 did when a mod's code or item set a block, and whom it told about a changed tile entity (read from World, Chunk, ItemBlock and MobSpawnerBaseLogic). */
class PlacedByMods1122Test {
    private static final net.minecraft.core.BlockPos AT = new net.minecraft.core.BlockPos(3, 70, 5);
    private static int count;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static <T extends Block> T registered(T block) {
        block.setRegistryName(new ResourceLocation("placedbymods", "block" + count++));
        BlockBridge1122.register(block);
        return block;
    }

    private static net.minecraft.world.level.block.state.BlockState modern(Block block) {
        return BlockBridge1122.modern(block).defaultBlockState();
    }

    private static BlocksLevel writing() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        level.writes = true;
        level.madeTiles = new HashMap<>();
        return level;
    }

    // ------------------------------------------------------------------ the sound of a placed block

    public static class Chime extends Block {
        public Chime() {
            super(Material.ROCK);
            setSoundType(SoundType.STONE);
        }

        @Override
        public SoundType getSoundType(IBlockState state, World world, BlockPos pos, Entity entity) {
            return SoundType.GLASS;
        }
    }

    private static final class Hand extends EntityPlayer {
        Hand(Player modern) {
            super(modern);
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }
    }

    @Test
    void theBlockSaysHowItSoundsWhereItWasPut() throws Exception {
        var chime = registered(new Chime());
        var level = BlocksLevel.of(Map.of(AT.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState())).withServer().withWorldData().writable();
        level.heard = new ArrayList<>();
        var player = AServerPlayer.source(level);
        player.setItemInHand(InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK, 2));
        var use = new java.util.concurrent.FutureTask<>(() -> new ItemBlock(chime).onItemUse(new Hand(player), WorldBridge1122.wrap(level), BlockPos.mcc$of(AT.below()),
                EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 1.0F, 0.5F));
        net.neoforged.fml.util.thread.SidedThreadGroups.SERVER.newThread(use).start();
        assertEquals(EnumActionResult.SUCCESS, use.get());
        assertEquals(modern(chime), level.getBlockState(AT));
        assertEquals(List.of("minecraft:block.glass.place"), level.heard);
    }

    // ------------------------------------------------------------------ onBlockAdded while an item's placement is recorded

    public static class Box extends BlockContainer {
        int added;

        public Box() {
            super(Material.WOOD);
        }

        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            return null;
        }

        @Override
        public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
            added++;
        }
    }

    public static class Plain extends Block {
        int added;

        public Plain() {
            super(Material.WOOD);
        }

        @Override
        public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
            added++;
        }
    }

    @Test
    void aBlockWithATileEntityIsAddedBeforeThePlacementGoesOn() throws ReflectiveOperationException {
        var box = registered(new Box());
        var plain = registered(new Plain());
        // the game has the tile entities' one type from registration on; the world asks for the tile entity once the block stands
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        var type = TileEntityBridge1122.class.getDeclaredField("type");
        type.setAccessible(true);
        Object before = type.get(null);
        type.set(null, net.minecraft.world.level.block.entity.BlockEntityType.Builder
                .of(org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity::new, modern(box).getBlock()).build(null));
        try {
            addedBefore(box, plain);
        } finally {
            type.set(null, before);
        }
    }

    private static void addedBefore(Box box, Plain plain) throws ReflectiveOperationException {
        var level = writing();
        var world = WorldBridge1122.wrap(level);
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        level.captureBlockSnapshots = true;
        world.setBlockState(BlockPos.mcc$of(AT), box.getDefaultState(), 11);
        world.setBlockState(BlockPos.mcc$of(AT.above()), plain.getDefaultState(), 11);
        assertEquals(1, box.added, "at once: the code after it finds the block ready");
        assertEquals(0, plain.added, "a block without one waits until the placement is allowed");
        level.captureBlockSnapshots = false;
        modern(box).onPlace(level, AT, air, false);
        modern(plain).onPlace(level, AT.above(), air, false);
        assertEquals(1, box.added, "not a second time when the placement is allowed");
        assertEquals(1, plain.added);
        level.put(AT, air);
        world.setBlockState(BlockPos.mcc$of(AT), box.getDefaultState(), 3);
        assertEquals(2, box.added, "the next one is added as always");
    }

    // ------------------------------------------------------------------ a tile entity two blocks away

    public static class Reader extends Block {
        final List<String> told = new ArrayList<>();

        public Reader() {
            super(Material.ROCK);
        }

        @Override
        public boolean getWeakChanges(IBlockAccess world, BlockPos pos) {
            return true;
        }

        @Override
        public void onNeighborChange(IBlockAccess world, BlockPos pos, BlockPos neighbor) {
            told.add("tile " + neighbor.mcc$modern().subtract(pos.mcc$modern()).toShortString());
        }

        @Override
        public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
            told.add("block " + from.mcc$modern().subtract(pos.mcc$modern()).toShortString());
        }
    }

    @Test
    void aChangeBehindASolidBlockIsAChangeOfTheTileEntity() throws ReflectiveOperationException {
        var reader = registered(new Reader());
        var level = BlocksLevel.of(Map.of(AT, modern(reader))).withServer().withWorldData();
        var chest = net.minecraft.world.level.block.Blocks.CHEST;
        modern(reader).handleNeighborChanged(level, AT, chest, AT.north(2), false);
        modern(reader).handleNeighborChanged(level, AT, chest, AT.north(), false);
        modern(reader).handleNeighborChanged(level, AT, chest, AT.north().east(), false);
        assertEquals(List.of("tile 0, 0, -2", "block 0, 0, -1", "block 1, 0, -1"), reader.told);
    }

    // ------------------------------------------------------------------ the monster spawner's first mob

    private static String mob(net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
        var data = ((SpawnerBlockEntity) level.getBlockEntity(pos)).getSpawner().nextSpawnData;
        return data == null ? null : data.entityToSpawn().getString("id");
    }

    @Test
    void aSpawnerAModPutsThereHoldsAPig() throws ReflectiveOperationException {
        var level = writing();
        WorldBridge1122.wrap(level).setBlockState(BlockPos.mcc$of(AT), Blocks.MOB_SPAWNER.getDefaultState(), 3);
        assertEquals("minecraft:pig", mob(level, AT));
        level.setBlock(AT.above(), net.minecraft.world.level.block.Blocks.SPAWNER.defaultBlockState(), 3);
        assertNull(mob(level, AT.above()), "the game's own spawners stay as they are");
    }

    @Test
    void soDoesOneOfAGenerator() throws ReflectiveOperationException {
        var region = GenRegionForTests.empty().withTiles();
        WorldBridge1122.wrap((net.minecraft.world.level.LevelAccessor) region).setBlockState(BlockPos.mcc$of(AT), Blocks.MOB_SPAWNER.getDefaultState(), 2);
        assertNotNull(region.getChunk(AT).getBlockEntity(AT));
        assertEquals("minecraft:pig", mob(region.getChunk(AT), AT));
    }

    /** 1.8.9 to 1.11.2 mods write through the same two calls. */
    @Test
    void theMobTheModSetsNextIsTheOne() throws ReflectiveOperationException {
        var level = writing();
        var world = WorldBridge1122.wrap(level);
        world.setBlockState(BlockPos.mcc$of(AT), Blocks.MOB_SPAWNER.getDefaultState(), 2);
        var spawner = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityMobSpawner) world.getTileEntity(BlockPos.mcc$of(AT));
        spawner.getSpawnerBaseLogic().setEntityId(new ResourceLocation("zombie"));
        assertEquals("minecraft:zombie", mob(level, AT));
        world.setBlockState(BlockPos.mcc$of(AT), Blocks.MOB_SPAWNER.getDefaultState(), 2);
        assertEquals("minecraft:zombie", mob(level, AT), "written over itself it stays");
    }

    private static legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag(String text) {
        try {
            return new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(net.minecraft.nbt.TagParser.parseTag(text));
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new AssertionError(text, e);
        }
    }

    private static legacyconnector.v1_12_2.net.minecraft.tileentity.MobSpawnerBaseLogic placed(BlocksLevel level) {
        var world = WorldBridge1122.wrap(level);
        world.setBlockState(BlockPos.mcc$of(AT), Blocks.MOB_SPAWNER.getDefaultState(), 2);
        assertEquals("minecraft:pig", mob(level, AT));
        return ((legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityMobSpawner) world.getTileEntity(BlockPos.mcc$of(AT))).getSpawnerBaseLogic();
    }

    /** MobSpawnerBaseLogic made nothing of an id without a mob. */
    @Test
    void aMobNobodyKnowsIsNoPig() throws ReflectiveOperationException {
        var level = writing();
        var logic = placed(level);
        logic.setEntityId(new ResourceLocation("nosuch", "mob"));
        assertEquals("", mob(level, AT));
        assertEquals("nosuch:mob", logic.getEntityId().toString());
        logic.setEntityId(new ResourceLocation("zombie"));
        assertEquals("minecraft:zombie", mob(level, AT));
        logic.setEntityId(null);
        assertEquals("minecraft:zombie", mob(level, AT), "no id changes nothing");
        logic.setNextSpawnData(new legacyconnector.v1_12_2.net.minecraft.util.WeightedSpawnerEntity(1, tag("{id:\"nosuch:mob\",Fire:3s}")));
        assertEquals("", mob(level, AT));
        logic.setEntityId(new ResourceLocation("zombie"));
        logic.setNextSpawnData(new legacyconnector.v1_12_2.net.minecraft.util.WeightedSpawnerEntity(1, tag("{Fire:3s}")));
        assertEquals("", mob(level, AT), "an entry without an id");
        var own = new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityMobSpawner();
        own.getSpawnerBaseLogic().setEntityId(new ResourceLocation("nosuch", "mob"));
        logic.setEntityId(new ResourceLocation("zombie"));
        org.junit.jupiter.api.Assertions.assertTrue(TileViews1122.fill(WorldBridge1122.wrap(level), level.getBlockEntity(AT), own, level.registryAccess()));
        assertEquals("", mob(level, AT), "setTileEntity");
    }

    /** MobSpawnerBaseLogic.readFromNBT: without SpawnData one of the list at once. */
    @Test
    void aListWithoutANextMobGivesOneOfItAtOnce() throws ReflectiveOperationException {
        String list = "SpawnPotentials:[{Weight:1,Entity:{id:\"minecraft:zombie\"}},{Weight:1,Entity:{id:\"minecraft:skeleton\",Fire:3s}}]";
        var seen = new java.util.TreeSet<String>();
        for (int i = 0; i < 60; i++) {
            var level = writing();
            placed(level).readFromNBT(tag("{Delay:20s," + list + "}"));
            seen.add(mob(level, AT));
            var potentials = ((SpawnerBlockEntity) level.getBlockEntity(AT)).getSpawner().save(new net.minecraft.nbt.CompoundTag()).getList("SpawnPotentials", 10);
            assertEquals("minecraft:zombie", potentials.getCompound(0).getCompound("data").getCompound("entity").getString("id"), "the list stays as it was");
            assertEquals("minecraft:skeleton", potentials.getCompound(1).getCompound("data").getCompound("entity").getString("id"));
        }
        assertEquals(new java.util.TreeSet<>(List.of("minecraft:skeleton", "minecraft:zombie")), seen);
        var level = writing();
        placed(level).readFromNBT(tag("{SpawnData:{id:\"minecraft:spider\"}," + list + "}"));
        assertEquals("minecraft:spider", mob(level, AT));
        placed(level = writing()).readFromNBT(tag("{Delay:20s,SpawnPotentials:[]}"));
        assertEquals("minecraft:pig", mob(level, AT), "an empty list changes nothing");
    }

    /** A mod's code that hands a spawner its data; the test loads it from a jar of its own. */
    public static final class SpawnerReader implements java.util.function.BiConsumer<legacyconnector.v1_12_2.net.minecraft.tileentity.MobSpawnerBaseLogic,
            legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound> {
        @Override
        public void accept(legacyconnector.v1_12_2.net.minecraft.tileentity.MobSpawnerBaseLogic logic, legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
            logic.readFromNBT(tag);
        }
    }

    @SuppressWarnings("unchecked")
    private static java.util.function.BiConsumer<legacyconnector.v1_12_2.net.minecraft.tileentity.MobSpawnerBaseLogic,
            legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound> readerOf(java.nio.file.Path dir, String name, String source) throws Exception {
        String type = SpawnerReader.class.getName(), entry = type.replace('.', '/') + ".class";
        var jar = dir.resolve(name + ".jar");
        try (var out = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(jar)); var in = SpawnerReader.class.getClassLoader().getResourceAsStream(entry)) {
            out.putNextEntry(new java.util.zip.ZipEntry(entry));
            out.write(in.readAllBytes());
            out.putNextEntry(new java.util.zip.ZipEntry("META-INF/legacyconnector/provenance.json"));
            out.write(("{\"legacyVersion\": \"1.12.2\"" + (source == null ? "" : ", \"sourceVersion\": \"" + source + "\"") + "}").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        var boot = ModuleLayer.boot();
        var configuration = boot.configuration().resolve(java.lang.module.ModuleFinder.of(jar), java.lang.module.ModuleFinder.of(), List.of(name));
        return (java.util.function.BiConsumer<legacyconnector.v1_12_2.net.minecraft.tileentity.MobSpawnerBaseLogic, legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound>)
                boot.defineModulesWithOneLoader(configuration, SpawnerReader.class.getClassLoader()).findLoader(name).loadClass(type).getConstructor().newInstance();
    }

    /** 1.8.9 wrote the name beside the data. */
    @Test
    void whatA189ModSavesIsRead(@org.junit.jupiter.api.io.TempDir(cleanup = org.junit.jupiter.api.io.CleanupMode.NEVER) java.nio.file.Path dir) throws Exception {
        var old = readerOf(dir, "oldspawners", "1.8.9");
        var level = writing();
        readerOf(dir, "newspawners", null).accept(placed(level), tag("{EntityId:\"Zombie\",Delay:20s}"));
        assertEquals("minecraft:pig", mob(level, AT), "1.12.2 did not know the key");
        old.accept(placed(level = writing()), tag("{EntityId:\"Zombie\",Delay:20s}"));
        assertEquals("minecraft:zombie", mob(level, AT));
        old.accept(placed(level = writing()), tag("{EntityId:\"Skeleton\",SpawnData:{Fire:3s},SpawnPotentials:[{Type:\"Zombie\",Weight:2,Properties:{Fire:4s}}]}"));
        assertEquals("minecraft:skeleton", mob(level, AT));
        var saved = ((SpawnerBlockEntity) level.getBlockEntity(AT)).getSpawner().save(new net.minecraft.nbt.CompoundTag());
        assertEquals("minecraft:zombie", saved.getList("SpawnPotentials", 10).getCompound(0).getCompound("data").getCompound("entity").getString("id"));
        old.accept(placed(level = writing()), tag("{EntityId:\"No such mob\"}"));
        assertEquals("", mob(level, AT));
    }

    @Test
    void soDoesOneWrittenIntoItsChunk() throws ReflectiveOperationException {
        var region = GenRegionForTests.empty().withTiles();
        legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.mcc$of(WorldBridge1122.wrap((net.minecraft.world.level.LevelAccessor) region), region.getChunk(AT))
                .setBlockState(BlockPos.mcc$of(AT), Blocks.MOB_SPAWNER.getDefaultState());
        assertEquals("minecraft:pig", mob(region.getChunk(AT), AT));
    }

    // ------------------------------------------------------------------ the ground of a column

    public static class Leafy extends Block {
        public Leafy() {
            super(Material.WOOD);
        }

        @Override
        public boolean isLeaves(IBlockState state, IBlockAccess world, BlockPos pos) {
            return true;
        }
    }

    public static class Bushy extends Block {
        public Bushy() {
            super(Material.WOOD);
        }

        @Override
        public boolean isFoliage(IBlockAccess world, BlockPos pos) {
            return true;
        }
    }

    public static class Solid extends Block {
        public Solid(Material material) {
            super(material);
        }
    }

    private static int ground(Block top) throws ReflectiveOperationException {
        var region = GenRegionForTests.readable();
        region.setBlock(new net.minecraft.core.BlockPos(3, 60, 5), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
        modern(top).initCache(); // as the game does when all blocks are there
        region.setBlock(new net.minecraft.core.BlockPos(3, 61, 5), modern(top), 2);
        return WorldBridge1122.wrap((net.minecraft.world.level.LevelAccessor) region).getTopSolidOrLiquidBlock(new BlockPos(3, 0, 5)).getY();
    }

    @Test
    void whatABlockCallsLeavesOrFoliageIsNoGround() throws ReflectiveOperationException {
        assertEquals(62, ground(registered(new Solid(Material.WOOD))));
        assertEquals(61, ground(registered(new Solid(Material.LEAVES))));
        assertEquals(61, ground(registered(new Leafy())));
        assertEquals(61, ground(registered(new Bushy())));
    }
}
