package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.BiMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.Caps1201;
import legacyconnector.v1_20_1.Early1201;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import legacyconnector.v1_20_1.net.minecraftforge.fml.unsafe.UnsafeHacks;
import legacyconnector.v1_20_1.net.minecraftforge.resource.DelegatingPackResources;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Harvest1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ToolType1165;

/** Private members of Forge's and the game's classes that mods take by reflection, each used the way they use it. */
class ReflectedMembers1201Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    private static Object read(Class<?> owner, String field, Object of) throws Exception {
        return Early1201.fieldGet(Early1201.classGetDeclaredField(owner, field), of);
    }

    private static void write(Class<?> owner, String field, Object of, Object value) throws Exception {
        Early1201.fieldSet(Early1201.classGetDeclaredField(owner, field), of, value);
    }

    // ---- registry entries (up to 1.18.2)

    @Test
    void registryEntriesAnswerForgesPublicMembers() throws Exception {
        var name = Early1201.classGetMethod(Items.STONE.getClass(), "getRegistryName");
        assertEquals(ResourceLocation.parse("minecraft:stone"), Early1201.methodInvoke(name, Items.STONE));
        assertNotNull(Early1201.fieldGet(Early1201.classGetField(Item.class, "delegate"), Items.STONE));
        // inherited, so the class itself never declared them; and no other class had them
        assertThrows(NoSuchMethodException.class, () -> Early1201.classGetDeclaredMethod(Item.class, "getRegistryName"));
        assertThrows(NoSuchMethodException.class, () -> Early1201.classGetMethod(BlockPos.class, "getRegistryName"));
        assertThrows(NoSuchFieldException.class, () -> Early1201.classGetField(BlockPos.class, "delegate"));
    }

    // ---- harvest tools (1.16.5)

    @Test
    void theGamesBlocksHaveTheirToolBeforeTagsAreBound() throws Exception {
        assertEquals(1, read(Block.class, "harvestLevel", Blocks.IRON_ORE));
        assertSame(ToolType1165.PICKAXE, read(Block.class, "harvestTool", Blocks.IRON_ORE));
        assertEquals(3, read(Block.class, "harvestLevel", Blocks.OBSIDIAN));
        assertSame(ToolType1165.SHOVEL, read(Block.class, "harvestTool", Blocks.SAND));
        assertEquals(0, read(Block.class, "harvestLevel", Blocks.SAND));
        assertNull(read(Block.class, "harvestTool", Blocks.GLASS));
        assertEquals(-1, read(Block.class, "harvestLevel", Blocks.GLASS));
    }

    @Test
    void aWrittenToolIsTheBlocksOwn() throws Exception {
        try {
            write(Block.class, "harvestTool", Blocks.GLASS_PANE, ToolType1165.PICKAXE);
            assertEquals(-1, read(Block.class, "harvestLevel", Blocks.GLASS_PANE), "the other value stays");
            write(Block.class, "harvestLevel", Blocks.GLASS_PANE, 2);
            assertSame(ToolType1165.PICKAXE, Harvest1165.getHarvestTool(Blocks.GLASS_PANE.defaultBlockState()));
            assertEquals(2, Harvest1165.getHarvestLevel(Blocks.GLASS_PANE.defaultBlockState()));
            assertTrue(Harvest1165.blocksAbove(1).contains(ResourceLocation.parse("minecraft:glass_pane")), "the mining tags follow it");
            assertNull(read(Block.class, "harvestTool", Blocks.GLASS), "no other block changes");
        } finally {
            // the other test classes of this process get the game's own glass pane back
            var written = Harvest1165.class.getDeclaredField("BLOCK_FIELDS");
            written.setAccessible(true);
            ((Map<?, ?>) written.get(null)).remove(Blocks.GLASS_PANE);
        }
        assertNull(read(Block.class, "harvestTool", Blocks.GLASS_PANE));
        assertEquals(-1, read(Block.class, "harvestLevel", Blocks.GLASS_PANE));
    }

    @Test
    void blockAndItemProperties() throws Exception {
        BlockBehaviour.Properties block = BlockBehaviour.Properties.of();
        assertEquals(-1, read(BlockBehaviour.Properties.class, "harvestLevel", block));
        assertNull(read(BlockBehaviour.Properties.class, "harvestTool", block));
        write(BlockBehaviour.Properties.class, "harvestLevel", block, 2);
        write(BlockBehaviour.Properties.class, "harvestTool", block, ToolType1165.AXE);
        assertEquals(2, Harvest1165.getHarvestLevel(block));
        assertSame(ToolType1165.AXE, Harvest1165.getHarvestTool(block));

        Item.Properties item = new Item.Properties();
        Harvest1165.addToolType(item, ToolType1165.HOE, 3);
        assertEquals(Map.of(ToolType1165.HOE, 3), read(Item.Properties.class, "toolClasses", item));
        Map<ToolType1165, Integer> own = new java.util.HashMap<>(Map.of(ToolType1165.AXE, 1));
        write(Item.Properties.class, "toolClasses", item, own);
        assertSame(own, read(Item.Properties.class, "toolClasses", item));
        Supplier<Object> ister = () -> null;
        assertNull(read(Item.Properties.class, "ister", item));
        write(Item.Properties.class, "ister", item, ister);
        assertSame(ister, read(Item.Properties.class, "ister", item));
        write(Item.Properties.class, "ister", item, null);
        assertNull(read(Item.Properties.class, "ister", item));
    }

    @Test
    void theStackOfTheTooltipBeingDrawn() throws Exception {
        ItemStack stack = new ItemStack(Items.APPLE);
        org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.preItemToolTip(stack);
        try {
            assertSame(stack, read(net.neoforged.neoforge.client.gui.ScreenUtils.class, "cachedTooltipStack", null));
        } finally {
            org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.postItemToolTip();
        }
    }

    // ---- config specs

    @Test
    void aBuildersValueSpecs() throws Exception {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.worldRestart().define("a.b", 5);
        builder.define("a.c", 6);
        var storage = (com.electronwill.nightconfig.core.Config) read(ModConfigSpec.Builder.class, "storage", builder);
        Object restarts = storage.get("a.b"), plain = storage.get("a.c");
        assertEquals(true, read(ModConfigSpec.ValueSpec.class, "worldRestart", restarts));
        assertEquals(false, read(ModConfigSpec.ValueSpec.class, "worldRestart", plain));
        write(ModConfigSpec.ValueSpec.class, "worldRestart", plain, true);
        assertSame(ModConfigSpec.RestartType.WORLD, ((ModConfigSpec.ValueSpec) plain).restartType());
        write(ModConfigSpec.ValueSpec.class, "worldRestart", plain, false);
        assertSame(ModConfigSpec.RestartType.NONE, ((ModConfigSpec.ValueSpec) plain).restartType());
        // the builder's own object: what is put into it is in the spec
        assertSame(storage, read(ModConfigSpec.Builder.class, "storage", builder));
    }

    // ---- registries

    private static final ResourceKey<Registry<String>> WORDS = ResourceKey.createRegistryKey(ResourceLocation.parse("lctest:words"));

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("lctest", path);
    }

    private static MappedRegistry<String> words(String... words) {
        MappedRegistry<String> registry = new MappedRegistry<>(WORDS, com.mojang.serialization.Lifecycle.stable());
        for (String w : words) registry.register(ResourceKey.create(WORDS, id(w)), w, RegistrationInfo.BUILT_IN);
        return registry;
    }

    private static RegistryFields1201.Source source(MappedRegistry<String> registry) {
        return new RegistryFields1201.Source() {
            @Override
            public ResourceKey<?> registry() {
                return WORDS;
            }

            @Override
            public Object value(ResourceLocation name) {
                return registry.get(name);
            }

            @Override
            public ResourceLocation name(int id) {
                String value = registry.byId(id);
                return value == null || registry.getId(value) != id ? null : registry.getKey(value);
            }

            @Override
            public int id(Object value) {
                return registry.getId((String) value);
            }

            @Override
            public Map<ResourceLocation, Object> entries() {
                Map<ResourceLocation, Object> out = new java.util.LinkedHashMap<>();
                registry.entrySet().forEach(e -> out.put(e.getKey().location(), e.getValue()));
                return out;
            }

            @Override
            public void drop(ResourceLocation name) {
                RegistryOverrides1201.remove(registry, name);
            }
        };
    }

    /** A mod takes its own entries out again, name, id and key, and registers others: they get the ids that became free. */
    @Test
    void entriesAreRemovedThroughTheThreeMaps() {
        MappedRegistry<String> registry = words("one", "two", "three");
        var source = source(registry);
        for (String w : List.of("two", "three")) {
            assertEquals(w, RegistryFields1201.names(source).remove(id(w)));
            int number = registry.getId(w);
            assertTrue(number > 0, "the id is still known");
            assertNull(RegistryFields1201.names(source).remove(id(w)), "gone from this map");
            assertEquals(w, RegistryFields1201.ids(source).remove(number));
            assertEquals(w, registry.get(id(w)));
            assertEquals(w, RegistryFields1201.keys(source).remove(ResourceKey.create(WORDS, id(w))));
            assertNull(registry.get(id(w)));
            assertEquals(-1, registry.getId(w));
        }
        assertEquals(java.util.Set.of(id("one")), registry.keySet());
        List<String> left = new java.util.ArrayList<>();
        registry.iterator().forEachRemaining(left::add);
        assertEquals(List.of("one"), left);
        registry.register(ResourceKey.create(WORDS, id("four")), "four", RegistrationInfo.BUILT_IN);
        assertEquals(1, registry.getId("four"));
        assertEquals("four", registry.byId(1));
        // the same name again: nothing of the removed one is remembered
        registry.register(ResourceKey.create(WORDS, id("two")), "two again", RegistrationInfo.BUILT_IN);
        assertEquals("two again", RegistryFields1201.names(source).get(id("two")));
        assertEquals(java.util.Set.of(0, 1, 2), RegistryFields1201.ids(source).keySet());
    }

    @Test
    void forgesRegistryAnswersItsPrivateMaps() throws Exception {
        var items = legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.ITEMS;
        Class<?> type = legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry.class;
        ResourceLocation stone = ResourceLocation.parse("minecraft:stone");
        BiMap<?, ?> names = (BiMap<?, ?>) read(type, "names", items);
        assertSame(Items.STONE, names.get(stone));
        assertEquals(stone, names.inverse().get(Items.STONE));
        assertEquals(BuiltInRegistries.ITEM.size(), names.size());
        int number = BuiltInRegistries.ITEM.getId(Items.STONE);
        assertSame(Items.STONE, ((BiMap<?, ?>) read(type, "ids", items)).get(number));
        assertNull(((BiMap<?, ?>) read(type, "ids", items)).get(9_999_999));
        assertSame(Items.STONE, ((BiMap<?, ?>) read(type, "keys", items)).get(BuiltInRegistries.ITEM.getResourceKey(Items.STONE).orElseThrow()));
        assertTrue(((java.util.BitSet) read(type, "availabilityMap", items)).get(number));
        assertEquals(true, read(type, "hasWrapper", items));
        assertTrue(((BiMap<?, ?>) read(type, "owners", items)).isEmpty());
        assertNotNull(read(type, "overrides", items));
    }

    // ---- containers

    @Test
    void aContainersItemHandlerIsReplaced() throws Exception {
        BarrelBlockEntity barrel = new BarrelBlockEntity(BlockPos.ZERO, Blocks.BARREL.defaultBlockState());
        LazyOptional<?> forges = (LazyOptional<?>) read(net.minecraft.world.level.block.entity.BaseContainerBlockEntity.class, "itemHandler", barrel);
        assertEquals(27, ((net.neoforged.neoforge.items.IItemHandler) forges.resolve().orElseThrow()).getSlots());
        assertSame(forges, read(net.minecraft.world.level.block.entity.BaseContainerBlockEntity.class, "itemHandler", barrel));
        assertNull(ContainerHandlers1201.given(barrel, Direction.UP));
        LazyOptional<ItemStackHandler> closed = LazyOptional.of(() -> new ItemStackHandler(0));
        write(net.minecraft.world.level.block.entity.BaseContainerBlockEntity.class, "itemHandler", barrel, closed);
        assertSame(closed, Caps1201.getCapability(barrel, ForgeCapabilities.ITEM_HANDLER, Direction.UP));
        BarrelBlockEntity other = new BarrelBlockEntity(BlockPos.ZERO, Blocks.BARREL.defaultBlockState());
        assertNull(ContainerHandlers1201.given(other, Direction.UP), "another barrel keeps its own");
        // a furnace answers its sides with its sided handlers, as in Forge
        FurnaceBlockEntity furnace = new FurnaceBlockEntity(BlockPos.ZERO, Blocks.FURNACE.defaultBlockState());
        write(net.minecraft.world.level.block.entity.BaseContainerBlockEntity.class, "itemHandler", furnace, closed);
        assertNull(ContainerHandlers1201.given(furnace, Direction.UP));
        assertSame(closed, ContainerHandlers1201.given(furnace, null));
    }

    /** NeoForge asks its own provider after a null, so an empty or ended handler must not be told as null. */
    @Test
    void anEmptyHandlerCounts() throws Exception {
        var owner = net.minecraft.world.level.block.entity.BaseContainerBlockEntity.class;
        BarrelBlockEntity barrel = new BarrelBlockEntity(BlockPos.ZERO, Blocks.BARREL.defaultBlockState());
        assertNull(ContainerHandlers1201.forNeoForge(barrel, Direction.UP), "nothing written: NeoForge's own");
        ItemStackHandler items = new ItemStackHandler(3);
        LazyOptional<ItemStackHandler> given = LazyOptional.of(() -> items);
        write(owner, "itemHandler", barrel, given);
        assertSame(items, ContainerHandlers1201.forNeoForge(barrel, Direction.UP));
        given.invalidate();
        var ended = ContainerHandlers1201.forNeoForge(barrel, Direction.UP);
        assertNotNull(ended, "an ended one");
        assertEquals(0, ended.getSlots());
        write(owner, "itemHandler", barrel, LazyOptional.empty());
        var empty = ContainerHandlers1201.forNeoForge(barrel, Direction.UP);
        assertNotNull(empty, "an empty one");
        assertEquals(0, empty.getSlots());
    }

    /** Forge's {@code invalidateCaps()} ended the handler in the field, its own and a written one, and a revived container started with a new one. */
    @Test
    void aContainersHandlersEndWithIt() throws Exception {
        var owner = net.minecraft.world.level.block.entity.BaseContainerBlockEntity.class;
        BarrelBlockEntity barrel = new BarrelBlockEntity(BlockPos.ZERO, Blocks.BARREL.defaultBlockState());
        LazyOptional<?> own = (LazyOptional<?>) read(owner, "itemHandler", barrel);
        assertTrue(own.isPresent());
        Caps1201.invalidate(barrel);
        assertEquals(false, own.isPresent());
        LazyOptional<?> next = (LazyOptional<?>) read(owner, "itemHandler", barrel);
        assertTrue(next.isPresent(), "a new one");
        LazyOptional<ItemStackHandler> written = LazyOptional.of(() -> new ItemStackHandler(0));
        write(owner, "itemHandler", barrel, written);
        assertSame(written, ContainerHandlers1201.given(barrel, Direction.UP));
        Caps1201.invalidate(barrel);
        assertEquals(false, written.isPresent());
        assertNull(ContainerHandlers1201.given(barrel, Direction.UP));
    }

    @Test
    void aChestDropsItsHandlerWithItsState() throws Exception {
        ChestBlockEntity chest = new ChestBlockEntity(BlockPos.ZERO, Blocks.CHEST.defaultBlockState());
        assertNull(read(ChestBlockEntity.class, "chestHandler", chest));
        LazyOptional<ItemStackHandler> closed = LazyOptional.of(() -> new ItemStackHandler(0));
        write(ChestBlockEntity.class, "chestHandler", chest, closed);
        assertSame(closed, ContainerHandlers1201.given(chest, Direction.DOWN));
        chest.setBlockState(Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.TYPE, net.minecraft.world.level.block.state.properties.ChestType.LEFT));
        assertNull(ContainerHandlers1201.given(chest, Direction.DOWN));
    }

    /** A furnace and a brewing stand keep one handler for the top, one for the bottom and one for the sides; a mod changes an entry of the field's list. */
    @Test
    void theSidedHandlersOfAFurnaceAreReplacedOneByOne() throws Exception {
        for (net.minecraft.world.level.block.entity.BaseContainerBlockEntity container : List.of(new FurnaceBlockEntity(BlockPos.ZERO, Blocks.FURNACE.defaultBlockState()),
                new net.minecraft.world.level.block.entity.BrewingStandBlockEntity(BlockPos.ZERO, Blocks.BREWING_STAND.defaultBlockState()))) {
            Class<?> owner = container instanceof FurnaceBlockEntity ? net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity.class : container.getClass();
            LazyOptional<?>[] handlers = (LazyOptional<?>[]) read(owner, "handlers", container);
            assertEquals(3, handlers.length);
            assertSame(handlers, read(owner, "handlers", container));
            LazyOptional<ItemStackHandler> closed = LazyOptional.of(() -> new ItemStackHandler(0));
            LazyOptional<?> top = handlers[0];
            handlers[1] = closed;
            assertSame(top, Caps1201.getCapability(container, ForgeCapabilities.ITEM_HANDLER, Direction.UP));
            assertSame(closed, Caps1201.getCapability(container, ForgeCapabilities.ITEM_HANDLER, Direction.DOWN));
            assertSame(handlers[2], Caps1201.getCapability(container, ForgeCapabilities.ITEM_HANDLER, Direction.EAST));
            assertEquals(0, ContainerHandlers1201.forNeoForge(container, Direction.DOWN).getSlots());
            assertNull(ContainerHandlers1201.given(container, null), "the question without a side goes by itemHandler");
            write(owner, "handlers", container, new LazyOptional<?>[] {closed, top, top});
            assertSame(closed, Caps1201.getCapability(container, ForgeCapabilities.ITEM_HANDLER, Direction.UP));
            Caps1201.invalidate(container);
            assertEquals(false, closed.isPresent() || top.isPresent(), "they end with the container");
            assertNull(ContainerHandlers1201.given(container, Direction.UP));
        }
    }

    // ---- Forge's own classes

    private static PackResources pack(String name, String... namespaces) {
        return new DelegatingPackResources(name, false, null, List.of()) {
            @Override
            public java.util.Set<String> getNamespaces(PackType type) {
                return type == PackType.CLIENT_RESOURCES ? java.util.Set.of(namespaces) : java.util.Set.of();
            }
        };
    }

    @Test
    void aDelegatingPacksNamespaces() throws Exception {
        PackResources a = pack("a", "x", "y"), b = pack("b", "y");
        var both = new DelegatingPackResources("both", false, null, List.of(a, b));
        assertEquals(Map.of("x", List.of(a), "y", List.of(a, b)), open(DelegatingPackResources.class, "namespacesAssets").get(both));
        assertEquals(Map.of(), open(DelegatingPackResources.class, "namespacesData").get(both));
    }

    private static java.lang.reflect.Field open(Class<?> owner, String name) throws Exception {
        var field = Early1201.classGetDeclaredField(owner, name);
        field.setAccessible(true);
        return field;
    }

    @Test
    void theModLoadersListOfFiles() throws Exception {
        Object loader = legacyconnector.v1_20_1.net.minecraftforge.fml.ModLoader.get();
        assertSame(net.neoforged.fml.loading.LoadingModList.class, open(loader.getClass(), "loadingModList").getType());
    }

    /** A language provider's own container and context, both made without a constructor. */
    @Test
    void aLoadingContextWithItsOwnContainer() throws Exception {
        var bus = net.neoforged.bus.api.BusBuilder.builder().build();
        var container = UnsafeHacks.newInstance(net.neoforged.fml.javafmlmod.FMLModContainer.class);
        UnsafeHacks.setField(Early1201.classGetDeclaredField(net.neoforged.fml.javafmlmod.FMLModContainer.class, "eventBus"), container, bus);
        var context = UnsafeHacks.newInstance(FMLJavaModLoadingContext.class);
        UnsafeHacks.setField(Early1201.classGetDeclaredField(FMLJavaModLoadingContext.class, "container"), context, container);
        assertSame(bus, context.getModEventBus());
        assertSame(container, context.getContainer());
        assertSame(container, context.getActiveContainer());
    }

    /** {@code UnsafeHacks} on a field a lookup answered with a stand-in: through its helpers, never the stand-in's own memory. */
    @Test
    void unsafeAccessToAStandIn() throws Exception {
        BlockBehaviour.Properties p = BlockBehaviour.Properties.of();
        var level = Early1201.classGetDeclaredField(BlockBehaviour.Properties.class, "harvestLevel");
        UnsafeHacks.setIntField(level, p, 3);
        assertEquals(3, UnsafeHacks.getIntField(level, p));
        assertEquals(3, Harvest1165.getHarvestLevel(p));
        var tool = Early1201.classGetDeclaredField(BlockBehaviour.Properties.class, "harvestTool");
        UnsafeHacks.setField(tool, p, ToolType1165.HOE);
        assertSame(ToolType1165.HOE, UnsafeHacks.<ToolType1165>getField(tool, p));
    }

    @Test
    void theChatOfForgesGuiIsFound() throws Exception {
        assertNotNull(Early1201.classGetDeclaredMethod(org.kylebeep.legacyconnector.v1_18_2.client.gui.ForgeIngameGui1182.class, "renderChat", int.class, int.class,
                com.mojang.blaze3d.vertex.PoseStack.class));
    }

    // ---- the layer's stand-ins that extend the class they stand for

    @Test
    void theFieldsOfAStandInAreTheGamesAboveIt() throws Exception {
        Class<?> asked = LegacyMeleeAttackGoal.class;   // what MeleeAttackGoal.class is in a translated mod
        Object goal = UnsafeHacks.newInstance(asked);
        StairBases1201.setPrivateValue(asked, goal, 13, "ticksUntilNextAttack");
        assertEquals(13, ReflectiveFields1201.getPrivateValue(asked, goal, "ticksUntilNextAttack"));
        assertEquals(13, Round7Compat.findField(asked, "ticksUntilNextAttack").get(goal));
        assertThrows(RuntimeException.class, () -> ReflectiveFields1201.getPrivateValue(asked, goal, "noSuchField"));
    }

    @Test
    void theTexturedQuadWithAPoseStackIsFound() {
        Class<?> i = int.class, f = float.class;
        var method = Round7Compat.findMethod(org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyGuiComponent.class, "innerBlit",
                com.mojang.blaze3d.vertex.PoseStack.class, i, i, i, i, i, i, i, f, f, i, i);
        assertEquals("LegacyGuiComponent", method.getDeclaringClass().getSimpleName());
        assertTrue(java.lang.reflect.Modifier.isStatic(method.getModifiers()));
    }

    /** 1.16.5's {@code LootPool} constructor, taken by a mod that reads pools of its own files: the bonus rolls were a range. */
    @Test
    void aLootPoolOfArrays() throws Exception {
        var constructor = Early1201.classGetDeclaredConstructor(net.minecraft.world.level.storage.loot.LootPool.class,
                net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer[].class, net.minecraft.world.level.storage.loot.predicates.LootItemCondition[].class,
                net.minecraft.world.level.storage.loot.functions.LootItemFunction[].class, net.minecraft.world.level.storage.loot.providers.number.NumberProvider.class,
                net.minecraft.world.level.storage.loot.providers.number.UniformGenerator.class, String.class);
        var one = net.minecraft.world.level.storage.loot.entries.LootItem.lootTableItem(Items.APPLE).build();
        var pool = (net.minecraft.world.level.storage.loot.LootPool) Early1201.constructorNewInstance(constructor,
                new net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer[] {one}, new net.minecraft.world.level.storage.loot.predicates.LootItemCondition[0],
                new net.minecraft.world.level.storage.loot.functions.LootItemFunction[0], net.minecraft.world.level.storage.loot.providers.number.ConstantValue.exactly(2),
                net.minecraft.world.level.storage.loot.providers.number.UniformGenerator.between(0, 1), "main");
        assertEquals("main", pool.getName());
        assertEquals(net.minecraft.world.level.storage.loot.providers.number.ConstantValue.exactly(2), pool.getRolls());
    }

    // ---- suppliers Forge kept in stairs and liquid blocks, written through a looked-up Field

    @Test
    @SuppressWarnings("unchecked")
    void aStairsBaseIsWrittenAsASupplier() throws Exception {
        var stair = (net.minecraft.world.level.block.StairBlock) Blocks.OAK_STAIRS;
        var field = Round7Compat.findField(net.minecraft.world.level.block.StairBlock.class, "stateSupplier");
        var planks = stair.baseState;
        assertSame(planks, ((Supplier<Object>) Early1201.fieldGet(field, stair)).get());
        Supplier<Object> stone = Blocks.STONE::defaultBlockState;
        try {
            Early1201.fieldSet(field, stair, stone);
            assertSame(stone, Early1201.fieldGet(field, stair));
            StairBases1201.resolvePending();
            assertSame(Blocks.STONE.defaultBlockState(), stair.baseState);
            assertSame(Blocks.STONE.defaultBlockState(), ((Supplier<Object>) Early1201.fieldGet(field, stair)).get());
        } finally {
            StairBases1201.setBase(stair, planks);
        }
    }

    @Test
    void aLiquidsFluidIsWrittenAsASupplier() throws Exception {
        var water = (net.minecraft.world.level.block.LiquidBlock) Blocks.WATER;
        var field = Round7Compat.findField(net.minecraft.world.level.block.LiquidBlock.class, "supplier");
        assertSame(net.minecraft.world.level.material.Fluids.WATER, ((Supplier<?>) Early1201.fieldGet(field, water)).get());
        Object[] fluid = {null};
        try {
            Early1201.fieldSet(field, water, (Supplier<Object>) () -> fluid[0]);
            LiquidBlocks1201.resolvePending();
            assertSame(net.minecraft.world.level.material.Fluids.WATER, water.fluid);   // not registered yet: it waits
            fluid[0] = net.minecraft.world.level.material.Fluids.LAVA;
            LiquidBlocks1201.resolvePending();
            assertSame(net.minecraft.world.level.material.Fluids.LAVA, water.fluid);
        } finally {
            LiquidBlocks1201.setFluid(water, net.minecraft.world.level.material.Fluids.WATER);
        }
    }

    // ---- a head's owner (a game profile up to 1.20.1)

    @Test
    void aHeadsOwnerIsAGameProfile() throws Throwable {
        Class<?> skull = net.minecraft.world.level.block.entity.SkullBlockEntity.class;
        var head = new net.minecraft.world.level.block.entity.SkullBlockEntity(BlockPos.ZERO, Blocks.PLAYER_HEAD.defaultBlockState());
        // the field kept its name with another type: only a mod of an older version is answered in the old one
        var owner = FieldAccessRows1201.retyped(skull.getDeclaredField("owner"), FieldAccessRows1201.stageOf("1.16.5"));
        assertNull(owner.getter().invoke(head));
        var profile = new com.mojang.authlib.GameProfile(new java.util.UUID(1, 2), "Cow");
        profile.getProperties().put("textures", new com.mojang.authlib.properties.Property("textures", "skin"));
        owner.setter().invoke(head, profile);
        assertEquals(profile, owner.getter().invoke(head));
        assertEquals("Cow", head.getOwnerProfile().gameProfile().getName());
        owner.setter().invoke(head, (com.mojang.authlib.GameProfile) null);
        assertNull(head.getOwnerProfile());
    }

    // ---- a method the class overrides, whose row is the super class's

    @Test
    void theLootOfAMob() throws Exception {
        Class<?>[] asked = {net.minecraft.world.damagesource.DamageSource.class, int.class, boolean.class};
        var drop = Round7Compat.findMethod(net.minecraft.world.entity.Mob.class, "dropCustomDeathLoot", asked);
        var handle = CallRows1201.unreflect(java.lang.invoke.MethodHandles.lookup(), drop);
        assertEquals(java.lang.invoke.MethodType.methodType(void.class, net.minecraft.world.entity.Mob.class, asked), handle.type());
        // a cow has none of its own, as in 1.20.1
        assertNull(CallRows1201.declaredMethod(net.minecraft.world.entity.animal.Cow.class, "dropCustomDeathLoot", asked));
    }

    /** A field 1.21.1 renamed is found under the name of the mod's version, by the rows direct accesses follow; the old type must still fit. */
    @Test
    void aRenamedFieldIsFoundByItsOldName() throws Exception {
        ClassLoader loader = getClass().getClassLoader();
        // No Chat Reports 1.19.2: the ServerData the server list's listener captured, under the parameter name of Forge's own game
        Class<?> listener = Class.forName("net.minecraft.client.multiplayer.ServerStatusPinger$1", false, loader);
        var captured = Early1201.classGetDeclaredField(listener, "val$p_105460_");
        // the one captured ServerData: val$data in the game players run, val$serverData in a recompiled development game
        assertEquals(List.of(captured), java.util.Arrays.stream(listener.getDeclaredFields())
                .filter(f -> f.isSynthetic() && f.getType() == net.minecraft.client.multiplayer.ServerData.class).toList());
        assertTrue(java.util.Set.of("val$data", "val$serverData").contains(captured.getName()), captured.getName());
        assertEquals(captured, Early1201.classGetDeclaredField(listener, "val$data"));
        assertEquals("net.minecraft.client.multiplayer.ServerData", captured.getType().getName());
        assertEquals(captured, Round7Compat.lookup(listener, "val$p_105460_"));
        assertEquals("serverViewDistance", Early1201.classGetDeclaredField(net.minecraft.server.level.ChunkMap.class, "viewDistance").getName());
        assertThrows(NoSuchFieldException.class, () -> Early1201.classGetDeclaredField(listener, "val$p_1_"));
    }
}
