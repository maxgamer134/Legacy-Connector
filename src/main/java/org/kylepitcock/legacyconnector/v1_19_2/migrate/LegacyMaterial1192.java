package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * Minecraft 1.19.2's {@code net.minecraft.world.level.material.Material} (removed in 1.20): stage C renames the class to this one
 * ({@code mc-classes.tsv}), so a legacy {@code Material.STONE} is {@code LegacyMaterial1192.STONE} and {@code new Material.Builder(...)} builds one of
 * these. A material is only a bundle of block behaviours now; {@link Materials1192#of(LegacyMaterial1192)} turns it into the 1.20 block properties
 * that carry those behaviours (map colour, push reaction, replaceable, liquid, ignited by lava, solid, note block instrument) and remembers it, so
 * {@code BlockState.getMaterial()} answers with the material the block was made from. The constants and their flags are the 1.19.2 ones.
 */
public final class LegacyMaterial1192 {
    public static final LegacyMaterial1192 AIR = new Builder(MapColor.NONE).noCollider().notSolidBlocking().nonSolid().replaceable().build("AIR");
    public static final LegacyMaterial1192 STRUCTURAL_AIR = new Builder(MapColor.NONE).noCollider().notSolidBlocking().nonSolid().replaceable().build("STRUCTURAL_AIR");
    public static final LegacyMaterial1192 PORTAL = new Builder(MapColor.NONE).noCollider().notSolidBlocking().nonSolid().notPushable().build("PORTAL");
    public static final LegacyMaterial1192 CLOTH_DECORATION = new Builder(MapColor.WOOL).noCollider().notSolidBlocking().nonSolid().flammable().build("CLOTH_DECORATION");
    public static final LegacyMaterial1192 PLANT = new Builder(MapColor.PLANT).noCollider().notSolidBlocking().nonSolid().destroyOnPush().build("PLANT");
    public static final LegacyMaterial1192 WATER_PLANT = new Builder(MapColor.WATER).noCollider().notSolidBlocking().nonSolid().destroyOnPush().build("WATER_PLANT");
    public static final LegacyMaterial1192 REPLACEABLE_PLANT = new Builder(MapColor.PLANT).noCollider().notSolidBlocking().nonSolid().destroyOnPush().replaceable().flammable()
            .build("REPLACEABLE_PLANT");
    public static final LegacyMaterial1192 REPLACEABLE_FIREPROOF_PLANT = new Builder(MapColor.PLANT).noCollider().notSolidBlocking().nonSolid().destroyOnPush().replaceable()
            .build("REPLACEABLE_FIREPROOF_PLANT");
    public static final LegacyMaterial1192 REPLACEABLE_WATER_PLANT = new Builder(MapColor.WATER).noCollider().notSolidBlocking().nonSolid().destroyOnPush().replaceable()
            .build("REPLACEABLE_WATER_PLANT");
    public static final LegacyMaterial1192 WATER = new Builder(MapColor.WATER).noCollider().notSolidBlocking().nonSolid().destroyOnPush().replaceable().liquid().build("WATER");
    public static final LegacyMaterial1192 BUBBLE_COLUMN = new Builder(MapColor.WATER).noCollider().notSolidBlocking().nonSolid().destroyOnPush().replaceable().liquid()
            .build("BUBBLE_COLUMN");
    public static final LegacyMaterial1192 LAVA = new Builder(MapColor.FIRE).noCollider().notSolidBlocking().nonSolid().destroyOnPush().replaceable().liquid().build("LAVA");
    public static final LegacyMaterial1192 TOP_SNOW = new Builder(MapColor.SNOW).noCollider().notSolidBlocking().nonSolid().destroyOnPush().replaceable().build("TOP_SNOW");
    public static final LegacyMaterial1192 FIRE = new Builder(MapColor.NONE).noCollider().notSolidBlocking().nonSolid().destroyOnPush().replaceable().build("FIRE");
    public static final LegacyMaterial1192 DECORATION = new Builder(MapColor.NONE).noCollider().notSolidBlocking().nonSolid().destroyOnPush().build("DECORATION");
    public static final LegacyMaterial1192 WEB = new Builder(MapColor.WOOL).noCollider().notSolidBlocking().destroyOnPush().build("WEB");
    public static final LegacyMaterial1192 SCULK = new Builder(MapColor.COLOR_BLACK).build("SCULK");
    public static final LegacyMaterial1192 BUILDABLE_GLASS = new Builder(MapColor.NONE).build("BUILDABLE_GLASS");
    public static final LegacyMaterial1192 CLAY = new Builder(MapColor.CLAY).build("CLAY");
    public static final LegacyMaterial1192 DIRT = new Builder(MapColor.DIRT).build("DIRT");
    public static final LegacyMaterial1192 GRASS = new Builder(MapColor.GRASS).build("GRASS");
    public static final LegacyMaterial1192 ICE_SOLID = new Builder(MapColor.ICE).build("ICE_SOLID");
    public static final LegacyMaterial1192 SAND = new Builder(MapColor.SAND).build("SAND");
    public static final LegacyMaterial1192 SPONGE = new Builder(MapColor.COLOR_YELLOW).build("SPONGE");
    public static final LegacyMaterial1192 SHULKER_SHELL = new Builder(MapColor.COLOR_PURPLE).build("SHULKER_SHELL");
    public static final LegacyMaterial1192 WOOD = new Builder(MapColor.WOOD).flammable().build("WOOD");
    public static final LegacyMaterial1192 NETHER_WOOD = new Builder(MapColor.WOOD).build("NETHER_WOOD");
    public static final LegacyMaterial1192 BAMBOO_SAPLING = new Builder(MapColor.WOOD).flammable().destroyOnPush().noCollider().build("BAMBOO_SAPLING");
    public static final LegacyMaterial1192 BAMBOO = new Builder(MapColor.WOOD).flammable().destroyOnPush().build("BAMBOO");
    public static final LegacyMaterial1192 WOOL = new Builder(MapColor.WOOL).flammable().build("WOOL");
    public static final LegacyMaterial1192 EXPLOSIVE = new Builder(MapColor.FIRE).flammable().notSolidBlocking().build("EXPLOSIVE");
    public static final LegacyMaterial1192 LEAVES = new Builder(MapColor.PLANT).flammable().notSolidBlocking().destroyOnPush().build("LEAVES");
    public static final LegacyMaterial1192 GLASS = new Builder(MapColor.NONE).notSolidBlocking().build("GLASS");
    public static final LegacyMaterial1192 ICE = new Builder(MapColor.ICE).notSolidBlocking().build("ICE");
    public static final LegacyMaterial1192 CACTUS = new Builder(MapColor.PLANT).notSolidBlocking().destroyOnPush().build("CACTUS");
    public static final LegacyMaterial1192 STONE = new Builder(MapColor.STONE).build("STONE");
    public static final LegacyMaterial1192 METAL = new Builder(MapColor.METAL).build("METAL");
    public static final LegacyMaterial1192 SNOW = new Builder(MapColor.SNOW).build("SNOW");
    public static final LegacyMaterial1192 HEAVY_METAL = new Builder(MapColor.METAL).notPushable().build("HEAVY_METAL");
    public static final LegacyMaterial1192 BARRIER = new Builder(MapColor.NONE).notPushable().build("BARRIER");
    public static final LegacyMaterial1192 PISTON = new Builder(MapColor.STONE).notPushable().build("PISTON");
    public static final LegacyMaterial1192 MOSS = new Builder(MapColor.PLANT).destroyOnPush().build("MOSS");
    /** 1.16's coral material (1.17 replaced it with MOSS, same properties). */
    public static final LegacyMaterial1192 CORAL = new Builder(MapColor.PLANT).destroyOnPush().build("CORAL");
    public static final LegacyMaterial1192 VEGETABLE = new Builder(MapColor.PLANT).destroyOnPush().build("VEGETABLE");
    public static final LegacyMaterial1192 EGG = new Builder(MapColor.PLANT).destroyOnPush().build("EGG");
    public static final LegacyMaterial1192 CAKE = new Builder(MapColor.NONE).destroyOnPush().build("CAKE");
    public static final LegacyMaterial1192 AMETHYST = new Builder(MapColor.COLOR_PURPLE).build("AMETHYST");
    public static final LegacyMaterial1192 POWDER_SNOW = new Builder(MapColor.SNOW).nonSolid().noCollider().build("POWDER_SNOW");
    public static final LegacyMaterial1192 FROGSPAWN = new Builder(MapColor.WATER).noCollider().notSolidBlocking().nonSolid().destroyOnPush().build("FROGSPAWN");
    public static final LegacyMaterial1192 FROGLIGHT = new Builder(MapColor.NONE).build("FROGLIGHT");

    private final MapColor color;
    private final PushReaction pushReaction;
    private final boolean blocksMotion;
    private final boolean flammable;
    private final boolean liquid;
    private final boolean solidBlocking;
    private final boolean replaceable;
    private final boolean solid;
    /** The constant's name for vanilla materials (logs, {@code toString}); null for a mod's own. */
    private final String name;

    /** The public 1.19.2 constructor (mods made their own materials with it). */
    public LegacyMaterial1192(MapColor color, boolean liquid, boolean solid, boolean blocksMotion, boolean solidBlocking, boolean flammable, boolean replaceable,
            PushReaction pushReaction) {
        this(color, liquid, solid, blocksMotion, solidBlocking, flammable, replaceable, pushReaction, null);
    }

    private LegacyMaterial1192(MapColor color, boolean liquid, boolean solid, boolean blocksMotion, boolean solidBlocking, boolean flammable, boolean replaceable,
            PushReaction pushReaction, String name) {
        this.color = color;
        this.liquid = liquid;
        this.solid = solid;
        this.blocksMotion = blocksMotion;
        this.solidBlocking = solidBlocking;
        this.flammable = flammable;
        this.replaceable = replaceable;
        this.pushReaction = pushReaction;
        this.name = name;
    }

    public boolean isLiquid() {
        return liquid;
    }

    public boolean isSolid() {
        return solid;
    }

    public boolean blocksMotion() {
        return blocksMotion;
    }

    public boolean isFlammable() {
        return flammable;
    }

    public boolean isReplaceable() {
        return replaceable;
    }

    public boolean isSolidBlocking() {
        return solidBlocking;
    }

    public PushReaction getPushReaction() {
        return pushReaction;
    }

    public MapColor getColor() {
        return color;
    }

    @Override
    public String toString() {
        return name != null ? "Material:" + name : super.toString();
    }

    /** {@code Material.Builder}; the methods 1.19.2 kept protected or package private are public, as Forge's access transformer had them. */
    public static class Builder {
        private PushReaction pushReaction = PushReaction.NORMAL;
        private boolean blocksMotion = true;
        private boolean flammable;
        private boolean liquid;
        private boolean replaceable;
        private boolean solid = true;
        private final MapColor color;
        private boolean solidBlocking = true;

        public Builder(MapColor color) {
            this.color = color;
        }

        public Builder liquid() {
            this.liquid = true;
            return this;
        }

        public Builder nonSolid() {
            this.solid = false;
            return this;
        }

        public Builder noCollider() {
            this.blocksMotion = false;
            return this;
        }

        public Builder notSolidBlocking() {
            this.solidBlocking = false;
            return this;
        }

        public Builder flammable() {
            this.flammable = true;
            return this;
        }

        public Builder replaceable() {
            this.replaceable = true;
            return this;
        }

        public Builder destroyOnPush() {
            this.pushReaction = PushReaction.DESTROY;
            return this;
        }

        public Builder notPushable() {
            this.pushReaction = PushReaction.BLOCK;
            return this;
        }

        public LegacyMaterial1192 build() {
            return build(null);
        }

        LegacyMaterial1192 build(String name) {
            return new LegacyMaterial1192(color, liquid, solid, blocksMotion, solidBlocking, flammable, replaceable, pushReaction, name);
        }
    }
}
