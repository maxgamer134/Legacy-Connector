package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * 1.19.2's block {@code Material} on 1.21.1 (stage C rows): 1.20 dropped it and moved what it said into {@link BlockBehaviour.Properties}
 * (map colour, push reaction, replaceable, liquid, ignited by lava, solid, note block instrument). {@code Properties.of(Material...)} sets
 * those from the {@link LegacyMaterial1192} stand-in and remembers which material the properties came from, so {@code state.getMaterial()}
 * answers the mod's own material for its blocks; for any other block (vanilla, a modern mod's) the material is guessed from its class and
 * properties ({@link #classify}).
 */
public final class Materials1192 {
    private Materials1192() {}

    /** Properties made from a material: the block keeps its Properties object, so a block maps back to its material. */
    private static final Map<BlockBehaviour.Properties, LegacyMaterial1192> BY_PROPERTIES = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Block, LegacyMaterial1192> GUESSED = new ConcurrentHashMap<>();

    // ------------------------------------------------------------------ Properties.of(Material, ...)

    public static BlockBehaviour.Properties of(LegacyMaterial1192 material) {
        return of(material, material.getColor());
    }

    public static BlockBehaviour.Properties of(LegacyMaterial1192 material, DyeColor color) {
        return of(material, color.getMapColor());
    }

    public static BlockBehaviour.Properties of(LegacyMaterial1192 material, MapColor color) {
        return apply(BlockBehaviour.Properties.of().mapColor(color), material);
    }

    public static BlockBehaviour.Properties of(LegacyMaterial1192 material, Function<BlockState, MapColor> color) {
        return apply(BlockBehaviour.Properties.of().mapColor(color), material);
    }

    /**
     * {@code super(material, color)} in a mod's own subclass of {@code Properties} (1.19.2's constructor, opened by access transformers): the subclass
     * calls the private no-argument constructor, then this gives the new object what {@link #of(LegacyMaterial1192, Function)} gives a fresh one.
     */
    @SuppressWarnings("unchecked")
    public static void superOf(Object properties, Object material, Object color) {
        BlockBehaviour.Properties p = (BlockBehaviour.Properties) properties;
        if (color != null) p.mapColor((Function<BlockState, MapColor>) color);
        apply(p, (LegacyMaterial1192) material);
    }

    /** What 1.20 moved from the material into the properties, as Mojang converted its own blocks. */
    static BlockBehaviour.Properties apply(BlockBehaviour.Properties p, LegacyMaterial1192 m) {
        // not p.air() for the material air: up to 1.19.2 only Properties.air() (to 1.15.2 the class AirBlock) made a state air. A light block of that material
        // is a block to the chunk; taken for air it was not placed in a section with nothing else in it.
        if (m.isLiquid()) p.liquid();
        if (m.isReplaceable()) p.replaceable();
        if (m.isFlammable()) p.ignitedByLava();
        // 1.19.2 asked the material wherever 1.21.1 asks state.isSolid(): fluids, signs, banners, hanging entities, portals, lakes, path finding, height maps.
        // Left to the shape, a small or dynamic-shaped metal block was no longer solid and water washed it away. solid() below answers for the state.
        if (m.isSolid()) p.forceSolidOn();
        else p.forceSolidOff();
        if (m.getPushReaction() != PushReaction.NORMAL) p.pushReaction(m.getPushReaction());
        conductor(p, m);
        NoteBlockInstrument instrument = instrument(m);
        if (instrument != null) p.instrument(instrument);
        BY_PROPERTIES.put(p, m);
        return p;
    }

    /**
     * The default {@code isRedstoneConductor} of 1.16.5 to 1.19.2: {@code material.isSolidBlocking()} and a full collision shape. 1.21.1's asks the shape alone,
     * so a mod's full cube of glass, ice or leaves conducted redstone. A mod that says its own answer does so afterwards.
     */
    private static void conductor(BlockBehaviour.Properties p, LegacyMaterial1192 m) {
        if (!m.isSolidBlocking()) p.isRedstoneConductor((state, level, pos) -> false);
    }

    /**
     * {@code BlockBehaviour.Properties.copy(block)} of 1.19.2: 1.20.1's copy but for the emissive rendering, which 1.19.2 left at its default, and the
     * material of the source's properties. (The original reads {@code block.material} first and then writes {@code block.properties.material} over it: a
     * material written to the block alone does not reach the copy.)
     */
    public static BlockBehaviour.Properties copy(BlockBehaviour source) {
        LegacyMaterial1192 m = BY_PROPERTIES.get(source.properties());
        if (m == null) m = GUESSED.computeIfAbsent((Block) source, Materials1192::classify);
        BlockBehaviour.Properties p = org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.copyProperties(source).emissiveRendering((state, level, pos) -> false);
        conductor(p, m);
        sound(p, m, source);
        BY_PROPERTIES.put(p, m);
        return p;
    }

    /**
     * The note block sound of a copy: {@code NoteBlockInstrument.byState} up to 1.19.2 gave the iron, gold, bone and other single blocks theirs, and any other
     * block, also one made from their properties, the sound of its material. 1.21.1's copy takes the block's own. The guitar went by the wool tag, which is not
     * known yet: a copy of wool keeps it.
     */
    private static void sound(BlockBehaviour.Properties p, LegacyMaterial1192 m, BlockBehaviour source) {
        if (((Block) source).defaultBlockState().instrument() == NoteBlockInstrument.GUITAR) return;
        NoteBlockInstrument of = instrument(m);
        p.instrument(of != null ? of : NoteBlockInstrument.HARP);
    }

    /** {@link #copy} of 1.16.5 to 1.18.2, where the block and not its properties said how far a plant stands off the middle ({@code BlockAnswers1182}). */
    public static BlockBehaviour.Properties copyInPlace(BlockBehaviour source) {
        return copy(source).offsetType(BlockBehaviour.OffsetType.NONE);
    }

    /**
     * 1.15.2's {@code Properties.copy}: the new properties have the material of the block they were copied from (what it moved into them is copied already),
     * and no offset, as {@link #copyInPlace}.
     */
    public static BlockBehaviour.Properties copied(BlockBehaviour.Properties p, BlockBehaviour source) {
        LegacyMaterial1192 m = material(source);
        sound(p, m, source);
        BY_PROPERTIES.put(p, m);
        return p.offsetType(BlockBehaviour.OffsetType.NONE);
    }

    /** 1.19.2's NoteBlockInstrument.byState chose these from the material of the block below; 1.20 made them block properties. */
    static NoteBlockInstrument instrument(LegacyMaterial1192 m) {
        if (m == LegacyMaterial1192.STONE) return NoteBlockInstrument.BASEDRUM;
        if (m == LegacyMaterial1192.SAND) return NoteBlockInstrument.SNARE;
        if (m == LegacyMaterial1192.GLASS) return NoteBlockInstrument.HAT;
        if (m == LegacyMaterial1192.WOOD || m == LegacyMaterial1192.NETHER_WOOD) return NoteBlockInstrument.BASS;
        return null;
    }

    // ------------------------------------------------------------------ state.getMaterial(), block.material

    /** The material recorded for properties made by {@link #of}, or null. */
    static LegacyMaterial1192 recorded(BlockBehaviour.Properties p) {
        return BY_PROPERTIES.get(p);
    }

    /**
     * A write of 1.19.2's {@code BlockBehaviour.Properties.material} (a mod's own subclass of the properties, e.g. Architectury's copy): the properties
     * now have that material, with what 1.20 moved from it into the properties.
     */
    public static void setPropertiesMaterial(BlockBehaviour.Properties p, LegacyMaterial1192 material) {
        if (p == null) throw new NullPointerException("material of null properties");
        if (material == null) BY_PROPERTIES.remove(p);
        else apply(p, material);
    }

    /** Fabric API's settings accessor is the properties themselves at run time; its material is not on the 1.21.1 accessor, so the calls come here. */
    public static LegacyMaterial1192 accessorMaterial(Object properties) {
        return propertiesMaterial((BlockBehaviour.Properties) properties);
    }

    public static void setAccessorMaterial(Object properties, LegacyMaterial1192 material) {
        setPropertiesMaterial((BlockBehaviour.Properties) properties, material);
    }

    /**
     * {@code BlockBehaviour.Properties.material} (a field in 1.19.2; a mod copying a block's properties reads {@code block.properties.material}):
     * the material the properties were made from, else the material of the registered block that holds these properties ({@link #material}),
     * else stone (properties of no block yet, made without a material: 1.19.2 had no such properties).
     */
    public static LegacyMaterial1192 propertiesMaterial(BlockBehaviour.Properties p) {
        if (p == null) throw new NullPointerException("material of null properties"); // a field read through null, as in 1.19.2
        LegacyMaterial1192 m = BY_PROPERTIES.get(p);
        if (m != null) return m;
        try {
            for (Block b : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
                if (b.properties() == p) return material(b);
            }
        } catch (RuntimeException ignored) {
            // the registry is being written: fall through to the default
        }
        return LegacyMaterial1192.STONE;
    }

    /** Materials written to a block or a state afterwards ({@link #setMaterial}, {@link #setStateMaterial}); most games never write one. */
    private static final Map<Block, LegacyMaterial1192> SET_ON_BLOCK = new ConcurrentHashMap<>();
    private static final Map<BlockBehaviour.BlockStateBase, LegacyMaterial1192> SET_ON_STATE = new ConcurrentHashMap<>();

    public static LegacyMaterial1192 getMaterial(BlockBehaviour.BlockStateBase state) {
        if (!SET_ON_STATE.isEmpty()) {
            LegacyMaterial1192 set = SET_ON_STATE.get(state);
            if (set != null) return set;
        }
        LegacyMaterial1192 m = BY_PROPERTIES.get(state.getBlock().properties());
        // a state took its material when it was made: a later write to the block does not reach it
        return m != null ? m : GUESSED.computeIfAbsent(state.getBlock(), Materials1192::classify);
    }

    /**
     * A write of 1.19.2's {@code BlockBehaviour.material}. Its readers there ({@code canBeReplaced}, {@code getPistonPushReaction}) ask the state in 1.21.1,
     * so what the game does with the block follows {@link #setStateMaterial}; mods that read the block's material get the new one.
     */
    public static void setMaterial(BlockBehaviour block, LegacyMaterial1192 material) {
        SET_ON_BLOCK.put((Block) block, java.util.Objects.requireNonNull(material, "material"));
    }

    /**
     * A write of 1.19.2's {@code BlockStateBase.material}: what 1.20 moved from the material into the state changes with it (liquid, replaceable, ignited by
     * lava, solid, push reaction, and the note block sound where the material chose it). Unlike {@link #apply}, both answers of a flag are written, as the
     * new material replaces the old one. The game works solid out again whenever tags load, and asks {@link #given} then: the properties, where a block says
     * it for all its states, may be shared with other blocks.
     */
    public static void setStateMaterial(BlockBehaviour.BlockStateBase state, LegacyMaterial1192 material) {
        SET_ON_STATE.put(state, java.util.Objects.requireNonNull(material, "material"));
        var fields = (org.kylebeep.legacyconnector.mixin.BlockStateMaterialAccess1192) state;
        fields.legacyconnector$setLiquid(material.isLiquid());
        fields.legacyconnector$setReplaceable(material.isReplaceable());
        fields.legacyconnector$setIgnitedByLava(material.isFlammable());
        fields.legacyconnector$setPushReaction(material.getPushReaction());
        fields.legacyconnector$setLegacySolid(fields.legacyconnector$calculateSolid()); // asks given()
        NoteBlockInstrument sound = instrumentAfter(state.instrument(), material);
        if (sound != state.instrument()) fields.legacyconnector$setInstrument(sound);
    }

    /**
     * The material a mod gave this state, its block's properties, or the block it copied them from; null for a block of the game or of a newer mod. The state
     * is solid and stops movement as that one says ({@code BlockStateSolidLegacy1192Mixin}).
     */
    public static LegacyMaterial1192 given(BlockBehaviour.BlockStateBase state) {
        LegacyMaterial1192 set = SET_ON_STATE.isEmpty() ? null : SET_ON_STATE.get(state);
        return set != null ? set : BY_PROPERTIES.get(state.getBlock().properties());
    }

    /**
     * Whether a fluid may not flow into the state for its material: {@code FlowingFluid.canHoldFluid} of 1.14.4 to 1.19.2 refused these four before it asked
     * whether the material stops movement. 1.21.1 names the game's own portals and the structure void instead, so water washed a mod's portal away.
     */
    public static boolean refusesFluid(BlockBehaviour.BlockStateBase state) {
        LegacyMaterial1192 m = given(state);
        return m == LegacyMaterial1192.PORTAL || m == LegacyMaterial1192.STRUCTURAL_AIR || m == LegacyMaterial1192.WATER_PLANT || m == LegacyMaterial1192.REPLACEABLE_WATER_PLANT;
    }

    /**
     * Whether a village's iron golem may not stand on the state for its material: up to 1.19.2 it had to be solid blocking (not glass, ice, a cactus, ...).
     * 1.21.1 names the game's own such blocks and asks whether the state is solid.
     */
    public static boolean refusesGolem(BlockBehaviour.BlockStateBase state) {
        LegacyMaterial1192 m = given(state);
        return m != null && !m.isSolidBlocking();
    }

    /**
     * 1.19.2's {@code NoteBlockInstrument.byState} asked for single blocks and the wool tag first (clay, gold, ice, bone, ...) and for the material after
     * that: an instrument only those give stays, one of the material's (or the harp, its answer for every other material) follows the new material.
     */
    static NoteBlockInstrument instrumentAfter(NoteBlockInstrument now, LegacyMaterial1192 material) {
        return switch (now) {
            case HARP, BASEDRUM, SNARE, HAT, BASS -> {
                NoteBlockInstrument sound = instrument(material);
                yield sound != null ? sound : NoteBlockInstrument.HARP;
            }
            default -> now;
        };
    }

    /** {@code BlockBehaviour.material} (a protected field in 1.19.2). */
    public static LegacyMaterial1192 material(BlockBehaviour block) {
        if (!SET_ON_BLOCK.isEmpty()) {
            LegacyMaterial1192 set = SET_ON_BLOCK.get((Block) block);
            if (set != null) return set;
        }
        LegacyMaterial1192 m = BY_PROPERTIES.get(block.properties());
        if (m != null) return m;
        Block b = (Block) block;
        return GUESSED.computeIfAbsent(b, Materials1192::classify);
    }

    /**
     * The 1.19.2 material of a block that was not made from one: by class first (the vanilla block families), then by sound and properties.
     * Reads only what a block knows without a level and without tags (tags are not bound while mods load).
     */
    static LegacyMaterial1192 classify(Block b) {
        BlockState s = b.defaultBlockState();
        if (s.isAir()) return LegacyMaterial1192.AIR;
        LegacyMaterial1192 family = family(b);
        if (family != null) return family;
        if (b instanceof LiquidBlock) {
            FluidState f = s.getFluidState();
            return f.getType().isSame(Fluids.LAVA) ? LegacyMaterial1192.LAVA : LegacyMaterial1192.WATER;
        }
        if (b instanceof BubbleColumnBlock) return LegacyMaterial1192.BUBBLE_COLUMN;
        if (b instanceof LeavesBlock) return LegacyMaterial1192.LEAVES;
        if (b instanceof BaseFireBlock) return LegacyMaterial1192.FIRE;
        if (b instanceof NetherPortalBlock || b instanceof EndPortalBlock || b instanceof EndGatewayBlock) return LegacyMaterial1192.PORTAL;
        if (b instanceof WebBlock) return LegacyMaterial1192.WEB;
        if (b instanceof CactusBlock) return LegacyMaterial1192.CACTUS;
        if (b instanceof SnowLayerBlock) return LegacyMaterial1192.TOP_SNOW;
        if (b instanceof PowderSnowBlock) return LegacyMaterial1192.POWDER_SNOW;
        if (b instanceof IceBlock) return LegacyMaterial1192.ICE;
        if (b instanceof ShulkerBoxBlock) return LegacyMaterial1192.SHULKER_SHELL;
        if (b instanceof SpongeBlock || b instanceof WetSpongeBlock) return LegacyMaterial1192.SPONGE;
        if (b instanceof TntBlock) return LegacyMaterial1192.EXPLOSIVE;
        if (b instanceof CakeBlock) return LegacyMaterial1192.CAKE;
        if (b instanceof BambooSaplingBlock) return LegacyMaterial1192.BAMBOO_SAPLING;
        if (b instanceof BambooStalkBlock) return LegacyMaterial1192.BAMBOO;
        if (b instanceof CarpetBlock) return LegacyMaterial1192.CLOTH_DECORATION;
        if (b instanceof BedBlock) return LegacyMaterial1192.WOOL;
        if (b instanceof KelpBlock || b instanceof KelpPlantBlock) return LegacyMaterial1192.WATER_PLANT;
        if (b instanceof SeagrassBlock || b instanceof TallSeagrassBlock) return LegacyMaterial1192.REPLACEABLE_WATER_PLANT;
        if (b instanceof TallGrassBlock || b instanceof DoublePlantBlock || b instanceof VineBlock) return LegacyMaterial1192.REPLACEABLE_PLANT;
        if (b instanceof BushBlock) return LegacyMaterial1192.PLANT;
        if (b instanceof TorchBlock || b instanceof ScaffoldingBlock || b instanceof BaseRailBlock || b instanceof RedStoneWireBlock) {
            return LegacyMaterial1192.DECORATION;
        }
        if (b instanceof net.minecraft.world.level.block.piston.PistonBaseBlock || b instanceof net.minecraft.world.level.block.piston.MovingPistonBlock) return LegacyMaterial1192.PISTON;
        if (b instanceof AnvilBlock) return LegacyMaterial1192.HEAVY_METAL;
        if (b instanceof PumpkinBlock || b instanceof CarvedPumpkinBlock || b == Blocks.MELON) return LegacyMaterial1192.VEGETABLE;
        if (b instanceof TurtleEggBlock || b instanceof SnifferEggBlock || b instanceof DragonEggBlock) return LegacyMaterial1192.EGG;
        if (b instanceof BarrierBlock) return LegacyMaterial1192.BARRIER;
        if (b == Blocks.REDSTONE_LAMP) return LegacyMaterial1192.BUILDABLE_GLASS;
        if (b == Blocks.BEACON) return LegacyMaterial1192.GLASS;
        return bySound(s);
    }

    /**
     * Blocks whose sound, push reaction or super class suggest another material than 1.19.2 gave them, or null: every block of the game was compared with
     * the material its line in 1.19.2's {@code Blocks} names (1.15.2's are the same where it had the block).
     */
    private static LegacyMaterial1192 family(Block b) {
        if (b instanceof LightBlock) return LegacyMaterial1192.AIR;
        if (b instanceof StructureVoidBlock) return LegacyMaterial1192.STRUCTURAL_AIR;
        if (b instanceof EndPortalFrameBlock || b instanceof SpawnerBlock || b instanceof PointedDripstoneBlock) return LegacyMaterial1192.STONE;
        if (b instanceof PressurePlateBlock && b.defaultBlockState().getSoundType() == SoundType.STONE) return LegacyMaterial1192.STONE;
        if (b instanceof AbstractCauldronBlock || b instanceof BrewingStandBlock || b instanceof BellBlock || b instanceof CommandBlock || b instanceof StructureBlock
                || b instanceof JigsawBlock || b == Blocks.LAPIS_BLOCK || b == Blocks.ANCIENT_DEBRIS) {
            return LegacyMaterial1192.METAL;
        }
        if (b instanceof GrindstoneBlock || b == Blocks.LODESTONE) return LegacyMaterial1192.HEAVY_METAL;
        if (b instanceof net.minecraft.world.level.block.piston.PistonHeadBlock) return LegacyMaterial1192.PISTON;
        if (b instanceof ConduitBlock) return LegacyMaterial1192.GLASS;
        if (b instanceof CandleCakeBlock) return LegacyMaterial1192.CAKE;
        if (b instanceof InfestedBlock || b == Blocks.HONEYCOMB_BLOCK) return LegacyMaterial1192.CLAY;
        if (b instanceof DirtPathBlock || b == Blocks.PODZOL || b == Blocks.SOUL_SOIL || b == Blocks.MUDDY_MANGROVE_ROOTS) return LegacyMaterial1192.DIRT;
        if (b instanceof SoulSandBlock) return LegacyMaterial1192.SAND;
        if (b == Blocks.NETHER_WART_BLOCK || b == Blocks.WARPED_WART_BLOCK || b == Blocks.SHROOMLIGHT) return LegacyMaterial1192.GRASS;
        if (b instanceof AmethystClusterBlock) return LegacyMaterial1192.AMETHYST;
        if (b instanceof SculkVeinBlock) return LegacyMaterial1192.SCULK;
        if (b instanceof ButtonBlock || b instanceof RedstoneTorchBlock || b instanceof TripWireHookBlock || b instanceof EndRodBlock) return LegacyMaterial1192.DECORATION;
        if (b instanceof CoralPlantBlock || b instanceof CoralFanBlock || b instanceof CoralWallFanBlock || b instanceof SeaPickleBlock) return LegacyMaterial1192.WATER_PLANT;
        if (b instanceof DeadBushBlock) return LegacyMaterial1192.REPLACEABLE_PLANT;
        if (b instanceof RootsBlock || b instanceof NetherSproutsBlock) return LegacyMaterial1192.REPLACEABLE_FIREPROOF_PLANT;
        if (b instanceof ChorusPlantBlock || b instanceof ChorusFlowerBlock || b instanceof CocoaBlock || b instanceof SugarCaneBlock || b instanceof SporeBlossomBlock
                || b instanceof BigDripleafBlock || b instanceof BigDripleafStemBlock || b instanceof SmallDripleafBlock || b == Blocks.MOSS_CARPET
                || b instanceof GrowingPlantBlock && !(b instanceof KelpBlock || b instanceof KelpPlantBlock)) {
            return LegacyMaterial1192.PLANT;
        }
        return null;
    }

    private static LegacyMaterial1192 bySound(BlockState s) {
        SoundType sound = s.getSoundType();
        if (sound == SoundType.WOOD || sound == SoundType.BAMBOO_WOOD || sound == SoundType.CHERRY_WOOD) return LegacyMaterial1192.WOOD;
        if (sound == SoundType.STEM || sound == SoundType.NETHER_WOOD) return LegacyMaterial1192.NETHER_WOOD;
        if (sound == SoundType.WOOL) return LegacyMaterial1192.WOOL;
        MapColor color = s.getBlock().defaultMapColor();
        if (sound == SoundType.GLASS) return color == MapColor.ICE ? LegacyMaterial1192.ICE_SOLID : LegacyMaterial1192.GLASS;
        if (sound == SoundType.SAND || sound == SoundType.GRAVEL || sound == SoundType.SUSPICIOUS_SAND || sound == SoundType.SUSPICIOUS_GRAVEL) {
            // dirt, coarse dirt, farmland and clay sound like gravel since 1.13; their map colour tells them apart
            if (color == MapColor.DIRT) return LegacyMaterial1192.DIRT;
            if (color == MapColor.CLAY) return LegacyMaterial1192.CLAY;
            return LegacyMaterial1192.SAND;
        }
        if (sound == SoundType.GRASS) return s.canBeReplaced() ? LegacyMaterial1192.REPLACEABLE_PLANT : LegacyMaterial1192.GRASS;
        if (sound == SoundType.ROOTED_DIRT || sound == SoundType.MUD || sound == SoundType.PACKED_MUD) return LegacyMaterial1192.DIRT;
        if (sound == SoundType.SNOW) return LegacyMaterial1192.SNOW;
        if (sound == SoundType.SLIME_BLOCK || sound == SoundType.HONEY_BLOCK) return LegacyMaterial1192.CLAY;
        if (sound == SoundType.ANVIL) return LegacyMaterial1192.HEAVY_METAL;
        if (sound == SoundType.METAL || sound == SoundType.CHAIN || sound == SoundType.NETHERITE_BLOCK || sound == SoundType.COPPER
                || sound == SoundType.LANTERN) {
            return LegacyMaterial1192.METAL;
        }
        if (sound == SoundType.MOSS || sound == SoundType.MOSS_CARPET) return LegacyMaterial1192.MOSS;
        if (sound == SoundType.AMETHYST || sound == SoundType.AMETHYST_CLUSTER) return LegacyMaterial1192.AMETHYST;
        if (sound == SoundType.SCULK || sound == SoundType.SCULK_CATALYST || sound == SoundType.SCULK_SENSOR || sound == SoundType.SCULK_SHRIEKER) {
            return LegacyMaterial1192.SCULK;
        }
        if (sound == SoundType.FROGLIGHT) return LegacyMaterial1192.FROGLIGHT;
        if (sound == SoundType.FROGSPAWN) return LegacyMaterial1192.FROGSPAWN;
        if (sound == SoundType.CROP || sound == SoundType.SWEET_BERRY_BUSH || sound == SoundType.HARD_CROP || sound == SoundType.NETHER_SPROUTS
                || sound == SoundType.ROOTS || sound == SoundType.FUNGUS || sound == SoundType.SMALL_DRIPLEAF || sound == SoundType.CAVE_VINES) {
            return LegacyMaterial1192.PLANT;
        }
        if (s.canBeReplaced()) return LegacyMaterial1192.REPLACEABLE_PLANT;
        if (s.ignitedByLava()) return LegacyMaterial1192.WOOD;
        if (s.getPistonPushReaction() == PushReaction.DESTROY) return LegacyMaterial1192.DECORATION;
        return LegacyMaterial1192.STONE;
    }
}
