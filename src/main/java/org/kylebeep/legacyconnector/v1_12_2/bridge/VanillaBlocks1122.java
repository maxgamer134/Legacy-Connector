package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.flatten.VanillaFlattening;

/**
 * 1.12.2 vanilla blocks and items as instances of their own legacy classes ({@code Blocks.SAND} is a {@code BlockSand}, so
 * {@code withProperty(BlockSand.VARIANT, RED_SAND)} and the metadata it saves are real): bound to the modern block of their
 * metadata 0 through the game's flattening table, with the modern block's hardness, resistance and light.
 * {@link StatesBridge1122} maps their states to modern ones by metadata.
 */
public final class VanillaBlocks1122 {
    private VanillaBlocks1122() {}

    /** 1.12 registry paths that are not the lower-case field name. */
    private static final Map<String, String> PATHS = Map.of("OAK_DOOR", "wooden_door");

    public static String legacyPath(String field) {
        return PATHS.getOrDefault(field, field.toLowerCase(java.util.Locale.ROOT));
    }

    /** Binds a legacy vanilla block made by {@code Blocks} to the modern block of the field and registers it under its 1.12 name. */
    public static <T extends Block> T block(String field, T b) {
        String path = legacyPath(field);
        // a block shared by two constants (EnumFlowerColor.getBlock() hands out RED_FLOWER) is named once
        if (b.getRegistryName() == null) b.setRegistryName("minecraft", path);
        net.minecraft.world.level.block.Block modern = null;
        int id = VanillaFlattening.blockId(path);
        if (id >= 0) modern = VanillaFlattening.state(id, 0).getBlock();
        if (modern == null || modern == net.minecraft.world.level.block.Blocks.AIR && !path.equals("air")) {
            ResourceLocation rl = ResourceLocation.withDefaultNamespace(path);
            if (BuiltInRegistries.BLOCK.containsKey(rl)) modern = org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.BLOCK, rl);
        }
        if (modern != null) {
            bind(b, modern);
            reverse(modern, b);
        }
        // 1.12.2's own answers of the block (after bind: its hardness, resistance and light are 1.12.2's, not the modern block's)
        var name = b.getRegistryName();
        if (b.mcc$vanilla == null && name != null && "minecraft".equals(name.getNamespace())) b.mcc$vanilla(VanillaTable1122.block(name.getPath()));
        Registries1122.BLOCKS.registerVanilla(b);
        // states read before Blocks was there are the plain wrapper's, or none (last: they are looked up by the registered name)
        StatesBridge1122.forgetLegacy();
        return b;
    }

    /** Today's blocks for the vanilla blocks of the vanilla class a mod's block extends, those of its own material: a mod's cable that is a pillar by class is no pillar. */
    public static java.util.List<net.minecraft.world.level.block.Block> todayOfItsClass(Block legacy) {
        Class<?> type = org.kylebeep.legacyconnector.core.WaterKinds.vanillaClass(legacy.getClass(), Block.class.getPackageName() + ".");
        if (type == null) return java.util.List.of();
        java.util.Objects.requireNonNull(legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE); // all of them are made now
        java.util.Set<net.minecraft.world.level.block.Block> out = new java.util.LinkedHashSet<>();
        for (Block vanilla : Block.REGISTRY) {
            if (vanilla.mcc$vanilla != null && vanilla.mcc$modern instanceof net.minecraft.world.level.block.Block modern && type.isInstance(vanilla)
                    && vanilla.getDefaultState().getMaterial() == legacy.getDefaultState().getMaterial()) out.add(modern);
        }
        return java.util.List.copyOf(out);
    }

    /** Copies native properties for both typed vanilla blocks and plain wrappers. */
    static void bind(Block legacy, net.minecraft.world.level.block.Block modern) {
        legacy.mcc$modern = modern;
        try {
            legacy.setHardness(modern.defaultDestroyTime());
            // setResistance multiplies by three, while the legacy getter divides by five.
            legacy.setResistance(modern.getExplosionResistance() * 5.0F / 3.0F);
            legacy.setLightLevel(modern.defaultBlockState().getLightEmission() / 15.0F);
            // a block of 1.12.2 takes both from its table or class afterwards
            if (legacy instanceof Vanilla1122.StandIn) legacy.mcc$laterTraits(modern.defaultBlockState());
        } catch (RuntimeException e) {
            // Unavailable native properties keep the class defaults.
        }
    }

    /** Binds a legacy vanilla item made by {@code Items} to the modern item of its name and registers it. */
    public static <T extends Item> T item(String field, String modernPath, T i) {
        String path = field.equals("POTIONITEM") ? "potion" : field.toLowerCase(java.util.Locale.ROOT);
        i.setRegistryName("minecraft", path);
        i.mcc$vanilla(VanillaTable1122.item(path));
        ResourceLocation rl = ResourceLocation.withDefaultNamespace(modernPath == null ? path : modernPath);
        if (BuiltInRegistries.ITEM.containsKey(rl)) {
            var modern = org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.ITEM, rl);
            i.mcc$modern = modern;
            i.mcc$vanillaModern = modern;
            reverseItem(modern, i);
        }
        Registries1122.ITEMS.registerVanilla(i);
        return i;
    }

    /**
     * Makes this legacy block the one the modern block reads back as (Vanilla1122's reverse map is private: it is filled through
     * reflection until that class offers a registration method). A plain wrapper made before is replaced; a typed one stays.
     */
    @SuppressWarnings("unchecked")
    private static void reverse(net.minecraft.world.level.block.Block modern, Block b) {
        try {
            var f = Vanilla1122.class.getDeclaredField("BLOCK_REVERSE");
            f.setAccessible(true);
            synchronized (Vanilla1122.class) {
                var map = (Map<net.minecraft.world.level.block.Block, Block>) f.get(null);
                Block old = map.get(modern);
                // (water and lava read back as their still block, whichever of the two was made first)
                if (old == null || old instanceof Vanilla1122.StandIn
                        || b instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockStaticLiquid && old instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockDynamicLiquid) map.put(modern, b);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            // the plain wrapper stays the reverse mapping
        }
    }

    @SuppressWarnings("unchecked")
    private static void reverseItem(net.minecraft.world.item.Item modern, Item i) {
        try {
            var f = Vanilla1122.class.getDeclaredField("ITEM_REVERSE");
            f.setAccessible(true);
            synchronized (Vanilla1122.class) {
                var map = (Map<net.minecraft.world.item.Item, Item>) f.get(null);
                Item old = map.get(modern);
                if (old == null || old instanceof Vanilla1122.VanillaItem || old instanceof Vanilla1122.VanillaItemBlock) map.put(modern, i);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            // the plain wrapper stays the reverse mapping
        }
    }
}
