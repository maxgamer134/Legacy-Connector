package org.kylebeep.legacyconnector.compat.tinkers;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBlock;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compat label, keyed by mod id {@code tconstruct}: the items and blocks 1.12.2 add-ons read from the fields of Tinkers' Construct 1.12.2
 * ({@code TinkerCommons.matReinforcement}, {@code TinkerSmeltery.searedBlock}), whose own content modules do not run beside Tinkers 1.7.10 or a
 * native Tinkers. Each field gets the item of the same use of the Tinkers that does run: an item field a stack of it, a block field an object of
 * the original's class whose metadata stand for the other version's items. What the other version has no counterpart of stays empty.
 */
final class Content1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Tinkers1122On1710");
    private static final String API = "legacyconnector_relocated.sbs_1_12_2.slimeknights.tconstruct.";
    private static final String COMMONS = "shared.TinkerCommons", SMELTERY = "smeltery.TinkerSmeltery", TOOLS = "tools.TinkerTools";

    /** Where the running Tinkers keeps its content. */
    interface Source {
        /** The modern stack of the item, or an empty one. */
        net.minecraft.world.item.ItemStack stack(String name);

        /** The modern state of the block, or null. */
        BlockState state(String name);
    }

    /**
     * An item field of {@code TinkerCommons}: the 1.7.10 item ({@code <class>.<field>:<metadata>}) and the native mod's (registry path) of the same
     * use, null when there is none.
     */
    record ItemField(String field, String in1710, String inNative) {}

    /** A block field of the class {@code holder}: the original's registry name of the block, and per metadata the names as above. */
    record BlockField(String holder, String field, String name, List<String> in1710, List<String> inNative) {}

    private static final String T = "tools.TinkerTools.", S = "smeltery.TinkerSmeltery.", W = "world.TinkerWorld.";

    static final List<ItemField> ITEMS = List.of(
            new ItemField("searedBrick", T + "materials:2", "seared_brick"),
            new ItemField("matSlimeBallBlood", W + "strangeFood:1", null),
            new ItemField("matReinforcement", T + "largePlate:6", "obsidian_reinforcement"), // 1.7.10 reinforces with a large obsidian plate
            new ItemField("matCreativeModifier", T + "creativeModifier:0", "creative_slot"),
            new ItemField("matSilkyCloth", T + "materials:25", "silky_cloth"),
            new ItemField("matSilkyJewel", T + "materials:26", null),
            new ItemField("matNecroticBone", T + "materials:8", "necrotic_bone"),
            new ItemField("matMoss", T + "materials:6", null),
            new ItemField("matMendingMoss", T + "materials:6", null), // the ball of moss mends in 1.7.10
            new ItemField("bacon", W + "strangeFood:2", "bacon"),
            new ItemField("blockCobalt", W + "metalBlock:0", "cobalt_block"),
            new ItemField("blockArdite", W + "metalBlock:1", null));

    static final List<BlockField> BLOCKS = List.of(
            // stone, cobble, paver, brick, cracked, fancy, square, road, creeper, triangle, small, tile
            new BlockField(SMELTERY, "searedBlock", "seared",
                    of(S + "smeltery:", 4, 5, 6, 2, 7, 9, 10, 8, 9, 2, 2, 4),
                    List.of("seared_stone", "seared_cobble", "seared_paver", "seared_bricks", "seared_cracked_bricks", "seared_fancy_bricks", "seared_fancy_bricks",
                            "seared_paver", "seared_fancy_bricks", "seared_triangle_bricks", "seared_bricks", "seared_stone")),
            // tank, gauge, window
            new BlockField(SMELTERY, "searedTank", "seared_tank", of(S + "lavaTank:", 0, 1, 2),
                    List.of("seared_fuel_tank", "seared_fuel_gauge", "seared_fuel_gauge")),
            // table, basin
            new BlockField(SMELTERY, "castingBlock", "casting", of(S + "searedBlock:", 0, 2), List.of("seared_table", "seared_basin")),
            new BlockField(SMELTERY, "smelteryIO", "smeltery_io", of(S + "smeltery:", 1), List.of("seared_drain")),
            new BlockField(TOOLS, "toolForge", "toolforge", of(T + "toolForge:", 0), List.of("tinkers_anvil")),
            // crafting station, stencil table, part builder, tool station, pattern chest, part chest
            new BlockField(TOOLS, "toolTables", "tooltables",
                    List.of(T + "craftingStationWood:0", T + "toolStationWood:10", T + "toolStationWood:1", T + "toolStationWood:0", T + "toolStationWood:5", T + "toolStationWood:5"),
                    List.of("crafting_station", "part_builder", "part_builder", "tinker_station", "tinkers_chest", "part_chest")),
            new BlockField(COMMONS, "blockClearGlass", "clear_glass", of(S + "clearGlass:", 0), List.of("clear_glass")),
            // add-ons' glowing equipment calls its addGlow every tick: the object is there even when nothing can be placed for it
            new BlockField(COMMONS, "blockGlow", "glow", List.of(), List.of("glow")));

    /** The metals a 1.12.2 tool forge is made of, for add-ons that make a forge of their own of each. */
    private static final List<String> FORGE_METALS = List.of("Iron", "Pigiron", "Knightslime", "Alubrass", "Cobalt", "Ardite", "Manyullyn", "Copper", "Bronze",
            "Lead", "Silver", "Electrum", "Steel");

    private Content1122() {}

    private static List<String> of(String field, int... metas) {
        return java.util.Arrays.stream(metas).mapToObj(m -> field + m).toList();
    }

    /** After every preInit (the items of the Tinkers that runs are registered), before the 1.12.2 registry events in which add-ons read the fields. */
    static void bind() {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        String nativeId = ModList.get() == null ? null : NativeTinkers.id();
        boolean classic = NativeTinkers.classic();
        if (classic) nativeId = ClassicData1122.ID;
        boolean onNative = nativeId != null && org.kylebeep.legacyconnector.core.LegacyConfig.bridgeEnabled("tconstruct1122");
        if (!onNative && (nativeId != null || !Tinkers1122On1710.active())) return;
        Source source = onNative ? nativeSource(nativeId) : source1710(loader);
        List<ItemField> itemFields = classic ? ClassicData1122.items() : ITEMS;
        List<BlockField> blockFields = classic ? ClassicData1122.blocks() : BLOCKS;
        try {
            Class.forName(API + "library.TinkerRegistry", false, loader);
        } catch (ClassNotFoundException | LinkageError absent) {
            return; // no 1.12.2 API in the pack
        }
        int items = 0, blocks = 0;
        try {
            items = items(Class.forName(API + COMMONS, true, loader), source, onNative, itemFields);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("The items of Tinkers' Construct 1.12.2 stay empty for its add-ons", e);
        }
        for (BlockField f : blockFields) {
            try {
                Class<?> holder = Class.forName(API + f.holder(), true, loader);
                if (Tinkers1122On1710.asOriginal(() -> block(holder, f, source, onNative))) blocks++;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOG.warn("Tinkers' Construct 1.12.2 add-ons have no {}", f.field(), e.getCause() == null ? e : e.getCause());
            }
        }
        try {
            forgeMetals(Class.forName(API + TOOLS, true, loader));
            castFluids(Class.forName(API + SMELTERY, true, loader), Class.forName(API + "shared.TinkerFluids", true, loader));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.debug("Tinkers' Construct 1.12.2 lists for add-ons: {}", e.toString());
        }
        LOG.info("{} of {} items and {} of {} blocks that Tinkers' Construct 1.12.2 add-ons may name are those of {}", items, ITEMS.size(), blocks, BLOCKS.size(),
                onNative ? NativeTinkers.displayName(nativeId) : "Tinkers' Construct 1.7.10");
    }

    /** Fills the item fields that are still empty. @return how many */
    static int items(Class<?> holder, Source source, boolean onNative) throws ReflectiveOperationException {
        return items(holder, source, onNative, ITEMS);
    }

    private static int items(Class<?> holder, Source source, boolean onNative, List<ItemField> fields) throws ReflectiveOperationException {
        int count = 0;
        for (ItemField f : fields) {
            String name = onNative ? f.inNative() : f.in1710();
            Field field = field(holder, f.field());
            if (name == null || field == null || field.get(null) instanceof ItemStack s && !s.isEmpty()) continue;
            var modern = source.stack(name);
            if (modern.isEmpty()) continue;
            // the 1.12.2 view of the other version's item: what the add-on sees in a player's hand is the same item
            field.set(null, Stacks1122.fromModern(modern));
            count++;
        }
        return count;
    }

    /** Fills one block field that is still empty. @return whether it stands for a block of the running Tinkers */
    static boolean block(Class<?> holder, BlockField f, Source source, boolean onNative) throws ReflectiveOperationException {
        Field field = field(holder, f.field());
        if (field == null || field.get(null) != null) return false;
        List<String> names = onNative ? f.inNative() : f.in1710();
        Map<Integer, net.minecraft.world.item.Item> items = new LinkedHashMap<>();
        Map<Integer, BlockState> states = new LinkedHashMap<>();
        for (int meta = 0; meta < names.size(); meta++) {
            var stack = source.stack(names.get(meta));
            // a metadata the other version did not list as a subtype is a component on the base item: that item is not this subtype
            if (!stack.isEmpty() && stack.getComponentsPatch().isEmpty()) items.put(meta, stack.getItem());
            var state = source.state(names.get(meta));
            if (state != null && !state.isAir()) states.put(meta, state);
        }
        boolean found = !items.isEmpty() || !states.isEmpty();
        if (field.getType() == Block.class) { // no class of its own to be cast to: the running mod's block as 1.12.2 code sees it in the world
            if (states.isEmpty()) return false;
            field.set(null, Vanilla1122.standInBlock(states.values().iterator().next().getBlock()));
            return true;
        }
        if (!found && !f.field().equals("blockGlow")) return false; // null is what add-ons test for
        Block block = (Block) field.getType().getConstructor().newInstance();
        ResourceLocation name = new ResourceLocation("tconstruct", f.name());
        block.setRegistryName(name);
        if (!states.isEmpty()) StatesBridge1122.bindStates(block, states);
        if (!items.isEmpty()) {
            ItemBlock item = new ItemBlock(block);
            if (names.size() > 1) item.setHasSubtypes(true); // of the original's subtypes, though the running mod may have one of them only
            item.setRegistryName(name);
            ItemBridge1122.bindVariants(item, items);
            Registries1122.ITEMS.answer(name, item); // recipe files name it too
        }
        if (found) Registries1122.BLOCKS.answer(name, block);
        field.set(null, block);
        return found;
    }

    /** The ore names the original's tool forge has recipes for. */
    @SuppressWarnings("unchecked")
    private static void forgeMetals(Class<?> tools) throws ReflectiveOperationException {
        Object forge = tools.getField("toolForge").get(null);
        if (forge == null || !(Tinkers1122On1710.field(forge, "baseBlocks") instanceof Collection<?> names) || !names.isEmpty()) return;
        for (String metal : FORGE_METALS) {
            String ore = "block" + metal;
            if (!legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.getOres(ore, false).isEmpty()) ((Collection<Object>) names).add(ore);
        }
    }

    /** What the original pours over an item to make a cast of it (its init filled the list): two ingots of gold, one of a brass. */
    @SuppressWarnings("unchecked")
    private static void castFluids(Class<?> smeltery, Class<?> fluids) throws ReflectiveOperationException {
        if (!(smeltery.getField("castCreationFluids").get(null) instanceof Collection<?> list) || !list.isEmpty()) return;
        for (var e : Map.of("gold", 288, "brass", 144, "alubrass", 144).entrySet()) {
            if (fluids.getField(e.getKey()).get(null) instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid fluid)
                ((Collection<Object>) list).add(new legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack(fluid, e.getValue()));
        }
    }

    private static Field field(Class<?> holder, String name) {
        try {
            Field f = holder.getDeclaredField(name);
            if (!Modifier.isStatic(f.getModifiers())) return null;
            f.setAccessible(true);
            return f;
        } catch (NoSuchFieldException e) {
            return null; // an older 1.12.2 release
        }
    }

    // ------------------------------------------------------------------ the Tinkers that run

    private static Source nativeSource(String id) {
        return new Source() {
            @Override
            public net.minecraft.world.item.ItemStack stack(String name) {
                return BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(id, name))
                        .map(net.minecraft.world.item.ItemStack::new).orElse(net.minecraft.world.item.ItemStack.EMPTY);
            }

            @Override
            public BlockState state(String name) {
                return BuiltInRegistries.BLOCK.getOptional(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(id, name))
                        .map(net.minecraft.world.level.block.Block::defaultBlockState).orElse(null);
            }
        };
    }

    private static Source source1710(ClassLoader loader) {
        return new Source() {
            private Object value(String name) {
                String path = name.substring(0, name.lastIndexOf(':'));
                int dot = path.lastIndexOf('.');
                try {
                    return Class.forName("tconstruct." + path.substring(0, dot), true, loader).getField(path.substring(dot + 1)).get(null);
                } catch (ReflectiveOperationException | LinkageError e) {
                    return null; // a module that is switched off, or another release
                }
            }

            @Override
            public net.minecraft.world.item.ItemStack stack(String name) {
                Object value = value(name);
                if (value instanceof legacyconnector.v1_7_10.net.minecraft.block.Block b) value = legacyconnector.v1_7_10.net.minecraft.item.Item.getItemFromBlock(b);
                return value instanceof legacyconnector.v1_7_10.net.minecraft.item.Item i
                        ? org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.toModern(i, 1, meta(name)) : net.minecraft.world.item.ItemStack.EMPTY;
            }

            @Override
            public BlockState state(String name) {
                return value(name) instanceof legacyconnector.v1_7_10.net.minecraft.block.Block b
                        ? org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern(b, meta(name)) : null;
            }
        };
    }

    static int meta(String name) {
        return Integer.parseInt(name.substring(name.lastIndexOf(':') + 1));
    }
}
