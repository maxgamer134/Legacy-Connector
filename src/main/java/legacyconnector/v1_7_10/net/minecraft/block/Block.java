package legacyconnector.v1_7_10.net.minecraft.block;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.material.MapColor;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister;
import legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.util.RegistryNamespaced;
import legacyconnector.v1_7_10.net.minecraft.util.StatCollector;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;

/**
 * The 1.7.10 Block API. A legacy block object is pure logic: when it is registered, {@link BlockBridge} creates a
 * modern {@code LegacyBlockAdapter} (a real 1.21.1 block with a 0-15 {@code meta} property) that forwards every
 * gameplay callback back to this object using legacy coordinates, metadata and a legacy {@link World} view.
 * Vanilla blocks are represented by {@code VanillaBlock} subclasses that map metadata through the 1.13 flattening.
 */
public class Block {
    public static final RegistryNamespaced blockRegistry = BlockBridge.legacyRegistry();

    /** Forge: stable handle to this block. */
    public final legacyconnector.v1_7_10.cpw.mods.fml.common.registry.RegistryDelegate<Block> delegate =
            new legacyconnector.v1_7_10.cpw.mods.fml.common.registry.RegistryDelegate.Delegate<>(this, Block.class, blockRegistry);

    public static final SoundType soundTypeStone = new SoundType("stone", 1.0F, 1.0F);
    public static final SoundType soundTypeWood = new SoundType("wood", 1.0F, 1.0F);
    public static final SoundType soundTypeGravel = new SoundType("gravel", 1.0F, 1.0F);
    public static final SoundType soundTypeGrass = new SoundType("grass", 1.0F, 1.0F);
    public static final SoundType soundTypePiston = new SoundType("stone", 1.0F, 1.0F);
    public static final SoundType soundTypeMetal = new SoundType("stone", 1.0F, 1.5F);
    public static final SoundType soundTypeGlass = new SoundType("stone", 1.0F, 1.0F) {
        @Override
        public String getBreakSound() {
            return "dig.glass";
        }

        @Override
        public String getPlaceSound() {
            return "step.stone";
        }
    };
    public static final SoundType soundTypeCloth = new SoundType("cloth", 1.0F, 1.0F);
    public static final SoundType soundTypeSand = new SoundType("sand", 1.0F, 1.0F);
    public static final SoundType soundTypeSnow = new SoundType("snow", 1.0F, 1.0F);
    public static final SoundType soundTypeLadder = new SoundType("ladder", 1.0F, 1.0F) {
        @Override
        public String getBreakSound() {
            return "dig.wood";
        }
    };
    public static final SoundType soundTypeAnvil = new SoundType("anvil", 0.3F, 1.0F) {
        @Override
        public String getBreakSound() {
            return "dig.stone";
        }

        @Override
        public String getPlaceSound() {
            return "random.anvil_land";
        }
    };

    protected String textureName;
    protected boolean opaque;
    protected int lightOpacity;
    protected boolean canBlockGrass;
    protected int lightValue;
    protected boolean useNeighborBrightness;
    protected float blockHardness;
    protected float blockResistance;
    protected boolean blockConstructorCalled = true;
    protected boolean enableStats = true;
    protected boolean needsRandomTick;
    protected boolean isBlockContainer;
    protected double minX;
    protected double minY;
    protected double minZ;
    protected double maxX;
    protected double maxY;
    protected double maxZ;
    public SoundType stepSound;
    public float blockParticleGravity;
    protected final Material blockMaterial;
    public float slipperiness;
    private String unlocalizedName;
    /** Forge: whether this block provides a tile entity (mods reflect on it). */
    protected boolean isTileProvider = this instanceof ITileEntityProvider;
    protected IIcon blockIcon;
    /** Minecraft 1.4.7: the block's tile in its sprite sheet ({@code Block.blockIndexInTexture}); -1 for blocks that register icons (see SpriteSheets147). */
    public int blockIndexInTexture = -1;
    private String mcc$textureFile;
    private CreativeTabs displayOnCreativeTab;

    // Forge 1.7.10 harvest levels, indexed by metadata.
    private final String[] mcc$harvestTool = new String[16];
    private final int[] mcc$harvestLevel = {-1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1};

    /** Modern block registered for this legacy block; null until registration (or for unregistered blocks). */
    public net.minecraft.world.level.block.Block mcc$modern;
    /** Non-null for wrappers of vanilla (or modern-only) blocks. */
    public org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo mcc$vanilla;
    /** This mod's block runs in the vanilla one, which holds its own tile entity ({@code VanillaSwap1710}): what the old game's class did with the tile entity is done here. */
    public boolean mcc$ownTiles;

    /** Whether the game does today what this block's 1.7.10 class did: a vanilla block, or a mod's in its place that uses the game's tile entity. */
    protected final boolean mcc$games() {
        return mcc$vanilla != null && !mcc$ownTiles;
    }
    /** LC: the legacy id registered for this object, plus one (0: none yet); kept in step with the bridge's id table (lock-free idOf). */
    public volatile int mcc$registeredIdPlusOne;
    /** LC: a modern-only id, packed with the {@code IdCache} generation it was computed in (0: none). */
    public volatile long mcc$modernIdCache;

    /** Wrapper constructor for vanilla blocks; properties come from the modern default state. */
    public Block(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        this.mcc$vanilla = info;
        // what 1.7.10's own registration gave this block (material, sound, tab, ...); blocks 1.7.10 did not have derive them from the modern block
        // (a block without a number of 1.7.10 may still have the name of one: its stone_slab is the smooth stone slab of today, its stone_stairs the cobblestone stairs)
        this.mcc$row = info.legacyId() < 0 ? null : org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaObjects1710.block(info.legacyName());
        Material tableMaterial = mcc$row == null ? null : (Material) org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaObjects1710.constant(Material.class, mcc$row.material());
        this.blockMaterial = tableMaterial != null ? tableMaterial : BlockBridge.vanillaMaterial(info);
        this.stepSound = soundTypeStone;
        this.blockParticleGravity = 1.0F;
        this.slipperiness = 0.6F;
        this.unlocalizedName = org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaNames.unlocalized(true, info.legacyName());
        // without a namespace, as 1.7.10 set it: mods read the field and build names of their own with it ("deepslate_" + the ore's)
        this.textureName = org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaObjects1710.texture(info.legacyName());
        BlockBridge.initVanilla(this, info);
        this.blockIndexInTexture = mcc$vanillaTerrainIndex(info.legacyName(), this.textureName);
        this.mcc$rowBounds("bounds");
        this.opaque = mcc$row != null ? mcc$row.flag("full", mcc$row.opaqueCube()) : this.isOpaqueCube();
        this.canBlockGrass = !blockMaterial.getCanBlockGrass();
        if (mcc$row != null) {
            this.enableStats = mcc$row.flag("stats", true);
            this.blockHardness = mcc$row.hardness();
            this.blockResistance = mcc$row.resistance();
            this.lightValue = mcc$row.light();
            this.lightOpacity = mcc$row.opacity();
            this.slipperiness = mcc$row.slipperiness();
            this.useNeighborBrightness = mcc$row.neighborBrightness();
            this.needsRandomTick = mcc$row.randomTicks();
            if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaObjects1710.constant(Block.class, mcc$row.sound()) instanceof SoundType st) this.stepSound = st;
            if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaObjects1710.constant(CreativeTabs.class, mcc$row.tab()) instanceof CreativeTabs tab) this.displayOnCreativeTab = tab;
        } else if (info.modern() instanceof net.minecraft.world.level.block.Block later) {
            this.mcc$laterTraits(later.defaultBlockState());
        }
    }

    /** A block that came after 1.7.10: how it sounds and how slippery it is, which stone's values answered before. */
    private void mcc$laterTraits(net.minecraft.world.level.block.state.BlockState state) {
        this.stepSound = switch (org.kylebeep.legacyconnector.core.NewerSounds.of(state)) {
            case WOOD -> soundTypeWood;
            case GRAVEL -> soundTypeGravel;
            case GRASS -> soundTypeGrass;
            case METAL -> soundTypeMetal;
            case GLASS -> soundTypeGlass;
            case CLOTH -> soundTypeCloth;
            case SAND -> soundTypeSand;
            case SNOW -> soundTypeSnow;
            case LADDER -> soundTypeLadder;
            case ANVIL -> soundTypeAnvil;
            case STONE, SLIME -> soundTypeStone;
        };
        this.slipperiness = state.getBlock().getFriction();
    }

    /** 1.7.10's values for a vanilla block (VanillaObjects1710), or null. */
    private org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaObjects1710.BlockRow mcc$row;
    /** The bounds 1.7.10 gave the vanilla block without a world (under {@code key}, else those it was made with); a whole block where it set none. */
    private void mcc$rowBounds(String key) {
        float[] b = mcc$row == null ? null : mcc$row.box(key);
        if (b == null && mcc$row != null) b = mcc$row.box("bounds");
        if (b == null) this.setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        else this.setBlockBounds(b[0], b[1], b[2], b[3], b[4], b[5]);
    }

    /** A yes/no answer of 1.7.10's vanilla block without a world, or null where this is none of them. */
    private Boolean mcc$rowFlag(String key, boolean usual) {
        return mcc$row != null && mcc$vanillaShell() ? mcc$row.flag(key, usual) : null;
    }

    /** The stand-in for a block 1.7.10 did not have: its values come from the modern block. */
    public boolean mcc$modernOnly() {
        return mcc$vanilla != null && mcc$row == null;
    }

    /** The vanilla block's row for what a mod's subclass of its class inherits of its drops, once it took that block's place; null otherwise. */
    private org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaObjects1710.BlockRow mcc$inheritedDrops;

    /** This mod's block takes the place of {@code vanilla}: as a subclass of its class it inherits what that class said of its drops. */
    public void mcc$inheritDrops(Block vanilla) {
        Class<?> type = vanilla.getClass();
        if (type != Block.class && type.isInstance(this)) mcc$inheritedDrops = vanilla.mcc$row != null ? vanilla.mcc$row : vanilla.mcc$inheritedDrops;
    }

    private org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaObjects1710.BlockRow mcc$dropRow() {
        return mcc$inheritedDrops != null ? mcc$inheritedDrops : mcc$row != null && mcc$vanillaShell() ? mcc$row : null;
    }

    /**
     * 1.4.7 mods read {@code Block.blockIndexInTexture} of vanilla blocks as a field (a tank draws the liquid a stack holds from the tile of its block in
     * {@code /terrain.png}; water read -1 and drew stone): the tile of the block's name where the sheet has one, else -1 (blocks with per-side tiles).
     */
    private static int mcc$vanillaTerrainIndex(String legacyName, String textureName) {
        if (legacyName == null) return -1;
        String name = legacyName.startsWith("minecraft:") ? legacyName.substring(10) : legacyName;
        switch (name) {
            case "water", "flowing_water" -> name = "water_still";
            case "lava", "flowing_lava" -> name = "lava_still";
            default -> {
            }
        }
        try {
            return org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.terrainIndexOf(name, textureName);
        } catch (RuntimeException | LinkageError e) {
            return -1;
        }
    }

    /** Lets the bridge copy modern properties into the protected legacy fields of a vanilla wrapper. */
    public void mcc$setVanillaProperties(float hardness, float resistance, int light, int opacity, boolean randomTicks) {
        this.blockHardness = hardness;
        this.blockResistance = resistance * 5.0F;
        this.lightValue = light;
        this.lightOpacity = opacity;
        this.needsRandomTick = randomTicks;
        mcc$tellNumbers();
    }

    /** Told when a setter changed a number that 1.6.4 and older kept in an array by block id; null until a mod asks for such an array ({@code v1_6_4 BlockTables}). */
    public static volatile java.util.function.Consumer<Block> mcc$numbersChanged;
    /** The light value the thread that asks sees; null until a mod of those versions sets one while it draws. */
    public static volatile java.util.function.ToIntFunction<Block> mcc$drawnLight;

    private void mcc$tellNumbers() {
        java.util.function.Consumer<Block> told = mcc$numbersChanged;
        if (told != null) told.accept(this);
    }

    // The fields themselves, for those arrays: no override of a mod is asked.
    public final int mcc$lightOpacity() {
        return this.lightOpacity;
    }

    public final void mcc$lightOpacity(int opacity) {
        this.lightOpacity = opacity;
    }

    public final int mcc$lightValue() {
        return this.lightValue;
    }

    public final void mcc$lightValue(int light) {
        this.lightValue = light;
    }

    public final void mcc$opaque(boolean opaque) {
        this.opaque = opaque;
    }

    public final void mcc$canBlockGrass(boolean can) {
        this.canBlockGrass = can;
    }

    public final void mcc$useNeighborBrightness(boolean use) {
        this.useNeighborBrightness = use;
    }

    protected Block(Material material) {
        if (material == null) material = Material.rock; // synthesized subclasses may pass none
        this.mcc$vanilla = null;
        this.stepSound = soundTypeStone;
        this.blockParticleGravity = 1.0F;
        this.slipperiness = 0.6F;
        this.blockMaterial = material;
        this.setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        this.opaque = this.isOpaqueCube();
        this.lightOpacity = this.isOpaqueCube() ? 255 : 0;
        this.canBlockGrass = !material.getCanBlockGrass();
    }

    // ------------------------------------------------------------------ static lookups

    /** Forge: whether the Ender Dragon's body may destroy this block (obsidian, end stone and bedrock resist it). */
    public boolean canDragonDestroy(World world, int x, int y, int z) {
        return this != legacyconnector.v1_7_10.net.minecraft.init.Blocks.obsidian && this != legacyconnector.v1_7_10.net.minecraft.init.Blocks.end_stone
                && this != legacyconnector.v1_7_10.net.minecraft.init.Blocks.bedrock;
    }

    public static int getIdFromBlock(Block block) {
        return org.kylebeep.legacyconnector.v1_7_10.bridge.LevelEvents1710.asked(block, BlockBridge.idOf(block));
    }

    public static Block getBlockById(int id) {
        Block b = BlockBridge.byId(id);
        // the game's registry answered air for a number nothing has (a saved number of a mod that is gone)
        return b != null ? b : legacyconnector.v1_7_10.net.minecraft.init.Blocks.air;
    }

    public static Block getBlockFromItem(Item item) {
        return BlockBridge.fromItem(item);
    }

    public static Block getBlockFromName(String name) {
        Block found = BlockBridge.byName(name);
        if (found == null) {
            try {
                found = BlockBridge.byId(Integer.parseInt(name)); // 1.7.10 also takes a number written as text (configs, commands)
                if (found == null) found = legacyconnector.v1_7_10.net.minecraft.init.Blocks.air; // and answers air for one nobody has
            } catch (NumberFormatException e) {
                // a name
            }
        }
        if (found == null) org.kylebeep.legacyconnector.core.degraded.Ledgers.missName("block", String.valueOf(name));
        return found;
    }

    public static boolean isEqualTo(Block a, Block b) {
        return a != null && b != null && (a == b || a.isAssociatedBlock(b));
    }

    public static void registerBlocks() {
        // vanilla registration happens in the modern game
    }

    // ------------------------------------------------------------------ builder-style setters

    /**
     * What {@code ask} answers while an unnamed block goes by {@code name}; null when it has a name. Mods register the block inside their
     * {@code setBlockName}, before the name is stored.
     */
    public final <T> T mcc$unnamedAs(String name, java.util.function.Supplier<T> ask) {
        if (this.unlocalizedName != null) return null;
        this.unlocalizedName = name;
        try {
            return ask.get();
        } finally {
            this.unlocalizedName = null;
        }
    }

    public Block setBlockName(String name) {
        this.unlocalizedName = name;
        return this;
    }

    public Block setBlockTextureName(String name) {
        this.textureName = name;
        return this;
    }

    public Block setHardness(float hardness) {
        this.blockHardness = hardness;
        if (this.blockResistance < hardness * 5.0F) this.blockResistance = hardness * 5.0F;
        return this;
    }

    public Block setResistance(float resistance) {
        this.blockResistance = resistance * 3.0F;
        return this;
    }

    public Block setBlockUnbreakable() {
        setHardness(-1.0F);
        return this;
    }

    public Block setStepSound(SoundType sound) {
        this.stepSound = sound;
        return this;
    }

    public Block setLightOpacity(int opacity) {
        this.lightOpacity = opacity;
        mcc$tellNumbers();
        return this;
    }

    public Block setLightLevel(float level) {
        this.lightValue = (int) (15.0F * level);
        mcc$tellNumbers();
        return this;
    }

    public Block setTickRandomly(boolean ticks) {
        this.needsRandomTick = ticks;
        return this;
    }

    public Block setCreativeTab(CreativeTabs tab) {
        this.displayOnCreativeTab = tab;
        return this;
    }

    public Block disableStats() {
        this.enableStats = false;
        return this;
    }

    public final void setBlockBounds(float x1, float y1, float z1, float x2, float y2, float z2) {
        this.minX = x1;
        this.minY = y1;
        this.minZ = z1;
        this.maxX = x2;
        this.maxY = y2;
        this.maxZ = z2;
    }

    public void setHarvestLevel(String toolClass, int level) {
        for (int m = 0; m < 16; m++) setHarvestLevel(toolClass, level, m);
    }

    public void setHarvestLevel(String toolClass, int level, int metadata) {
        if (metadata < 0 || metadata > 15) return;
        mcc$harvestTool[metadata] = toolClass;
        mcc$harvestLevel[metadata] = level;
        mcc$dull.remove(toolClass + metadata);
        legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.mcc$blockHarvest(this, metadata, toolClass, level);
    }

    /** The tool classes (with the metadata) that dig this block no faster than the hand, though its harvest level names them ({@link #mcc$notEffective}). */
    private final java.util.Set<String> mcc$dull = java.util.concurrent.ConcurrentHashMap.newKeySet(0);

    /** Forge up to 1.6.4's {@code MinecraftForge.removeBlockEffectiveness(block, metadata, toolClass)}. */
    public void mcc$notEffective(String toolClass, int metadata) {
        mcc$dull.add(toolClass + metadata);
        org.kylebeep.legacyconnector.v1_6_4.bridge.OldToolTables.notEffective(this, metadata, toolClass);
    }

    public boolean mcc$isDull(String toolClass, int metadata) {
        return !mcc$dull.isEmpty() && mcc$dull.contains(toolClass + metadata);
    }

    public String getHarvestTool(int metadata) {
        String set = mcc$harvestTool[metadata & 15];
        return set != null || mcc$vanilla == null ? set : mcc$vanillaTool();
    }

    public int getHarvestLevel(int metadata) {
        int set = mcc$harvestLevel[metadata & 15];
        if (set >= 0 || mcc$vanilla == null || mcc$harvestTool[metadata & 15] != null) return set;
        return mcc$vanillaTool() == null ? set : mcc$vanillaLevel();
    }

    /**
     * Forge 1.7.10 gave the vanilla blocks its tools mine a harvest tool and level (ForgeHooks.initTools: VanillaTools1710) and left the rest, which
     * legacy tools then judged by material lists. A modern vanilla block's mineable and needs-tool tags say the same for every block
     * (stone bricks, end stone, quartz ...), so a legacy tool that asks the block gets an answer. Never for mods' own blocks (their tool is what they set).
     */
    private String mcc$vanillaTool() {
        String named = org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaTools1710.tool(mcc$vanilla.legacyName());
        if (named != null) return named;
        try {
            var modern = org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.modernBlock(this);
            if (modern == null) return null;
            var state = modern.defaultBlockState();
            if (state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE)) return "pickaxe";
            if (state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_AXE)) return "axe";
            if (state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_SHOVEL)) return "shovel";
        } catch (RuntimeException | LinkageError e) {
            // tags not bound yet (mods loading): no answer
        }
        return null;
    }

    private int mcc$vanillaLevel() {
        int named = org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaTools1710.level(mcc$vanilla.legacyName());
        if (named >= 0) return named;
        try {
            var modern = org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.modernBlock(this);
            if (modern == null) return -1;
            var state = modern.defaultBlockState();
            if (state.is(net.minecraft.tags.BlockTags.NEEDS_DIAMOND_TOOL)) return 3;
            if (state.is(net.minecraft.tags.BlockTags.NEEDS_IRON_TOOL)) return 2;
            if (state.is(net.minecraft.tags.BlockTags.NEEDS_STONE_TOOL)) return 1;
            return 0;
        } catch (RuntimeException | LinkageError e) {
            return -1;
        }
    }

    public boolean isToolEffective(String type, int metadata) {
        // Forge left these three to the pickaxe itself, which asks for their level
        if ("pickaxe".equals(type) && (this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.redstone_ore
                || this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.lit_redstone_ore || this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.obsidian)) return false;
        return type != null && !mcc$isDull(type, metadata) && type.equals(getHarvestTool(metadata));
    }

    // ------------------------------------------------------------------ getters

    public String getUnlocalizedName() {
        return "tile." + this.unlocalizedName;
    }

    public String getLocalizedName() {
        // vanilla wrappers are named like the modern block they stand for ("tile.stone.name" has no modern lang entry; ChromatiCraft's
        // hidden ores show Blocks.stone.getLocalizedName())
        if (mcc$vanilla != null) {
            try {
                net.minecraft.world.level.block.Block modern = BlockBridge.modernBlock(this);
                if (modern != net.minecraft.world.level.block.Blocks.AIR) return modern.getName().getString();
            } catch (RuntimeException | LinkageError ignored) {
                // not bridged yet: the legacy key below
            }
        }
        return StatCollector.translateToLocal(getUnlocalizedName() + ".name");
    }

    public String getTextureName() {
        if (this.textureName != null) return this.textureName;
        String classOwn = mcc$vanilla != null || textureName != null ? null : org.kylebeep.legacyconnector.v1_7_10.Assets1710.classTexture152(this);
        return classOwn != null ? classOwn : mcc$ownTextureName();
    }

    /** The texture named after the block itself. */
    private String mcc$ownTextureName() {
        if (this.textureName != null) return this.textureName;
        String own = mcc$vanilla != null ? null : org.kylebeep.legacyconnector.v1_7_10.Assets1710.defaultIcon152(this, this.unlocalizedName, true);
        return own != null ? own : "MISSING_ICON_BLOCK_" + getIdFromBlock(this) + "_" + this.unlocalizedName;
    }

    public String getItemIconName() {
        return null;
    }

    public Material getMaterial() {
        return this.blockMaterial;
    }

    public MapColor getMapColor(int meta) {
        if (mcc$row != null && mcc$vanillaShell()) return MapColor.mapColorArray[mcc$row.mapColor()[mcc$row.at(meta)]];
        return blockMaterial.getMaterialMapColor();
    }

    public float getBlockHardness(World world, int x, int y, int z) {
        return HARDNESS_BY_META.get(getClass()) ? getHardness(world.getBlockMetadata(x, y, z)) : this.blockHardness;
    }

    /** Whether a class overrides {@link #getHardness} (Forge 3.x's per-metadata hardness, Minecraft 1.2.x): only then the metadata is looked up. */
    private static final ClassValue<Boolean> HARDNESS_BY_META = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return Declared.publicOwner(type, "getHardness", int.class) != Block.class;
            } catch (ReflectiveOperationException e) {
                return false;
            }
        }
    };

    /** Forge 3.x (Minecraft 1.2.x): the hardness of a block by metadata; mods override it, the game's {@link #getBlockHardness} asks it. */
    public float getHardness(int metadata) {
        return this.blockHardness;
    }

    /** What setResistance left (three times its argument). */
    public final float mcc$resistance() {
        return this.blockResistance;
    }

    public float getExplosionResistance(Entity entity) {
        return this.blockResistance / 5.0F;
    }

    public float getExplosionResistance(Entity entity, World world, int x, int y, int z, double ex, double ey, double ez) {
        // Forge 1.x to 3.x's interface for blocks that decide by the place or the exploder
        if (this instanceof legacyconnector.v1_6_4.net.minecraft.src.forge.ISpecialResistance special) return special.getSpecialExplosionResistance(world, x, y, z, ex, ey, ez, entity);
        return getExplosionResistance(entity);
    }

    public boolean getTickRandomly() {
        return this.needsRandomTick;
    }

    public boolean getEnableStats() {
        return this.enableStats;
    }

    public int getLightOpacity() {
        return this.lightOpacity;
    }

    public int getLightOpacity(IBlockAccess world, int x, int y, int z) {
        return getLightOpacity();
    }

    public int getLightValue() {
        java.util.function.ToIntFunction<Block> drawn = mcc$drawnLight;
        return drawn == null ? this.lightValue : drawn.applyAsInt(this);
    }

    /**
     * Forge: the light of the block at the position, which is asked when it is another one. The game asks a block about its own state only, often
     * through a view that is no world (the light engine's threads), so only a world is read.
     */
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        if (world instanceof World w) {
            Block there = w.getBlock(x, y, z);
            if (there != null && there != this) return there.getLightValue(world, x, y, z);
        }
        return getLightValue();
    }

    public boolean getCanBlockGrass() {
        return this.canBlockGrass;
    }

    public boolean getUseNeighborBrightness() {
        return this.useNeighborBrightness;
    }

    public CreativeTabs getCreativeTabToDisplayOn() {
        return this.displayOnCreativeTab;
    }

    public boolean isOpaqueCube() {
        if (mcc$row != null && mcc$vanillaShell()) return mcc$row.opaqueCube();
        if (mcc$plainVanilla()) return mcc$modernSolid(true);
        return org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaBlockConstants.get(getClass(), "func_149662_c", 1) != 0;
    }

    public boolean renderAsNormalBlock() {
        if (mcc$row != null && mcc$vanillaShell()) return mcc$row.normalBlock();
        if (mcc$plainVanilla()) return mcc$modernSolid(true);
        return org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaBlockConstants.get(getClass(), "func_149686_d", 1) != 0;
    }

    /**
     * The modern state a vanilla block wrapped as a plain Block stands for: its modern block (also set for a modern-only block, which has
     * no legacy id: copper ore and deepslate read as air here and were no solid cube, so Railcraft's tunnel bore laid no track on them),
     * else the state of its legacy id.
     */
    private net.minecraft.world.level.block.state.BlockState mcc$plainVanillaState() {
        if (mcc$modern != null) return mcc$modern.defaultBlockState();
        if (mcc$vanilla.modern() instanceof net.minecraft.world.level.block.Block b) return b.defaultBlockState();
        return org.kylebeep.legacyconnector.core.flatten.VanillaFlattening.state(mcc$vanilla.legacyId(), 0);
    }

    /** A vanilla block wrapped as a plain Block: the constant table only knows Block's own defaults for it. */
    private boolean mcc$plainVanilla() {
        return mcc$vanilla != null && getClass() == Block.class;
    }

    /**
     * Any vanilla wrapper, of whichever 1.7.10 class (fire is a BlockFire, a flower a BlockFlower), as opposed to a mod's block, a mod's
     * subclass of a vanilla class or a mod block that took over a vanilla slot.
     */
    private boolean mcc$vanillaShell() {
        return mcc$vanilla != null && getClass().getName().startsWith("legacyconnector.v1_7_10.net.minecraft.");
    }

    /**
     * A vanilla block wrapped as a plain Block (air, water, torches, rails, crops...: 87 of them) has no constant: whether it is
     * a solid opaque cube comes from the modern block (air read as opaque, so mods saw no room above anything).
     */
    private boolean mcc$modernSolid(boolean fallback) {
        if (mcc$vanilla == null) return fallback;
        try {
            var state = mcc$plainVanillaState();
            if (state == null) return fallback;
            return state.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO);
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    public boolean isNormalCube() {
        return this.blockMaterial.isOpaque() && this.renderAsNormalBlock() && !this.canProvidePower();
    }

    public boolean isBlockNormalCube() {
        return this.blockMaterial.blocksMovement() && this.renderAsNormalBlock();
    }

    /** Forge's, by position: no call of the plain one, so a mod that overrides that has said nothing here. */
    public boolean isNormalCube(IBlockAccess world, int x, int y, int z) {
        return this.blockMaterial.isOpaque() && this.renderAsNormalBlock() && !this.canProvidePower();
    }

    public boolean isFullBlock() {
        return this.opaque;
    }

    /** What furnaces, dispensers and chests turn away from: 1.7.10 read the opaque field ({@code func_149730_j}), which a mod may set; the game's blocks answer live. */
    public final boolean mcc$turnsFronts() {
        return mcc$vanilla != null ? isOpaqueCube() : isFullBlock();
    }

    public boolean isCollidable() {
        return true;
    }

    public boolean hasTileEntity() {
        return hasTileEntity(0);
    }

    /** Forge asks by metadata; the form without it asks this one, so a block that answers only this one has its tile entity either way. */
    public boolean hasTileEntity(int metadata) {
        // Forge: isTileProvider, set from "this instanceof ITileEntityProvider"; BlockContainer also sets isBlockContainer.
        // a plain wrapper of a modern block that has a block entity (another mod's machine, the enchanting table) is a tile provider too:
        // legacy code that pushes energy or items into its neighbours asks the block before it asks the world for the tile entity
        return this.isBlockContainer || this instanceof ITileEntityProvider || mcc$modernEntityBlock();
    }

    private Boolean mcc$entityBlock;

    /** A wrapper of a vanilla or modern-only block whose modern block has a block entity. */
    private boolean mcc$modernEntityBlock() {
        if (mcc$vanilla == null) return false;
        if (mcc$entityBlock == null) {
            Object modern = mcc$vanilla.modern() != null ? mcc$vanilla.modern() : BlockBridge.modernBlock(this);
            if (modern instanceof net.minecraft.world.level.block.Block b) modern = b;
            else if (modern instanceof net.minecraft.world.level.block.state.BlockState st) modern = st.getBlock();
            // the bed has a block entity only since 1.12 (its colour): in 1.7.10 it had none
            mcc$entityBlock = modern instanceof net.minecraft.world.level.block.EntityBlock && !(modern instanceof net.minecraft.world.level.block.BedBlock);
        }
        return mcc$entityBlock;
    }

    /**
     * Forge's {@code Block.getTileEntity(metadata)} of 1.2.5: a new tile entity for a block that stands nowhere. RedPower's moving frame asks the block it
     * carries for one on the client; with none the frame, and everything drawn from its tile entity, was invisible while it moved (#312).
     */
    public TileEntity getTileEntity(int metadata) {
        if (!hasTileEntity(metadata)) return null;
        try {
            return createTileEntity(null, metadata);
        } catch (RuntimeException e) {
            return null; // a factory of a later version that reads its world
        }
    }

    public TileEntity createTileEntity(World world, int metadata) {
        TileEntity made = mcc$factoryTile(world, metadata);
        // a block of the game's, or of a modern mod, holds its own block entity; who asks the block for a tile entity (to know how to draw or carry it) gets one all the same
        return made != null || !mcc$games() || !hasTileEntity(metadata) ? made : org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge.answer(this);
    }

    /** {@link #createTileEntity} for the layer itself: null where the block entity is the game's, and the answer above would only stand in for it. */
    public final TileEntity mcc$ownTile(World world, int metadata) {
        TileEntity made = createTileEntity(world, metadata);
        return made != null && made.mcc$answer ? null : made;
    }

    private TileEntity mcc$factoryTile(World world, int metadata) {
        if (!(this instanceof ITileEntityProvider provider)) return null;
        try {
            // Forge 1.x to 3.x asked the block by metadata; a block with such a method may refuse the plain factory (UnsupportedOperationException)
            if (this instanceof BlockContainer container && GET_BLOCK_ENTITY.get(getClass())) return container.getBlockEntity(metadata);
            TileEntity made = provider.createNewTileEntity(world, metadata);
            // 1.2.5: a block that overrides getBlockEntity(metadata) (RedPower's BlockExtended picks the tile class by metadata) has a no-argument factory
            // that answers null; the loader's bridge turns that factory into createNewTileEntity(World, int), which then hides the metadata entity
            if (made == null && this instanceof BlockContainer container) made = container.getBlockEntity(metadata);
            return made;
        } catch (AbstractMethodError e) {
            // a 1.6.4 provider implements createNewTileEntity(World), which has no meta argument
            TileEntity legacy = mcc$createNewTileEntity1(this, world);
            if (legacy == null) throw e;
            return legacy;
        }
    }

    /** Whether a mod's block declares Forge 3's {@code getBlockEntity(int)} itself. */
    private static final ClassValue<Boolean> GET_BLOCK_ENTITY = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != BlockContainer.class && c != Object.class; c = c.getSuperclass()) {
                if (org.kylebeep.legacyconnector.util.OwnMethods.own(c, "getBlockEntity", int.class) != null) return true;
            }
            return false;
        }
    };

    private static final ClassValue<java.lang.invoke.MethodHandle> CREATE_NEW_TILE_ENTITY_1 = new ClassValue<>() {
        @Override
        protected java.lang.invoke.MethodHandle computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                java.lang.invoke.MethodHandle m = org.kylebeep.legacyconnector.util.OwnMethods.own(c, "createNewTileEntity", World.class);
                if (m != null) return m;
            }
            return null;
        }
    };

    /** The 1.6.4 {@code createNewTileEntity(World)} of a block that declares it, or null when it has none (or returns none). */
    public static TileEntity mcc$createNewTileEntity1(Block block, World world) {
        java.lang.invoke.MethodHandle m = CREATE_NEW_TILE_ENTITY_1.get(block.getClass());
        if (m == null) return null;
        return (TileEntity) org.kylebeep.legacyconnector.util.OwnMethods.invoke(m, block, world);
    }

    public int getRenderType() {
        if (mcc$row != null && mcc$vanillaShell()) return mcc$row.renderType();
        return org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaBlockConstants.get(getClass(), "func_149645_b", 0);
    }

    public int getRenderBlockPass() {
        if (mcc$row != null && mcc$vanillaShell()) return mcc$row.renderPass();
        return org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaBlockConstants.get(getClass(), "func_149701_w", 0);
    }

    /** Forge: whether the block is drawn in world render pass 0 (cut out) or 1 (translucent); some draw in both. */
    public boolean canRenderInPass(int pass) {
        return pass == getRenderBlockPass();
    }

    public int getMobilityFlag() {
        if (mcc$vanillaShell()) {
            // a vanilla block (a door, ice...) moves as its modern block: 0 pushed, 1 broken by a piston, 2 immovable
            try {
                var state = mcc$modern != null ? mcc$modern.defaultBlockState()
                        : org.kylebeep.legacyconnector.core.flatten.VanillaFlattening.state(mcc$vanilla.legacyId(), 0);
                if (state != null) {
                    switch (state.getPistonPushReaction()) {
                        case DESTROY: return 1;
                        case BLOCK: return 2;
                        default: return 0;
                    }
                }
            } catch (RuntimeException ignored) {
                // not bridged yet: the material's answer
            }
        }
        return this.blockMaterial.getMaterialMobility();
    }

    public int tickRate(World world) {
        if (mcc$row != null && mcc$vanillaShell() && mcc$row.more().get("tick") != null) return Integer.parseInt(mcc$row.more().get("tick"));
        return tickRate();
    }

    /** The 1.4.7 form (no world): ticks between scheduled updates; the world-less default every vanilla block answers (10). */
    public int tickRate() {
        return 10;
    }

    public boolean isAssociatedBlock(Block other) {
        return this == other;
    }

    public boolean isAir(IBlockAccess world, int x, int y, int z) {
        return getMaterial() == Material.air;
    }

    public boolean isReplaceable(IBlockAccess world, int x, int y, int z) {
        return blockMaterial.isReplaceable();
    }

    public boolean isSideSolid(IBlockAccess world, int x, int y, int z, ForgeDirection side) {
        int meta = world.getBlockMetadata(x, y, z);
        if (this instanceof BlockSlab) return (meta & 8) == 8 && side == ForgeDirection.UP || isFullBlock();
        if (this instanceof BlockFarmland) return side != ForgeDirection.DOWN && side != ForgeDirection.UP;
        if (this instanceof BlockStairs) return (meta & 3) + side.ordinal() == 5 || side == ForgeDirection.UP && (meta & 4) != 0;
        if (this instanceof BlockSnow) return (meta & 7) == 7;
        if (this instanceof BlockHopper && side == ForgeDirection.UP) return true;
        if (this instanceof BlockCompressedPowered) return true;
        return isNormalCube(world, x, y, z);
    }

    /** Forge's answer for a block of the game that 1.7.10 had (glass, ice and pistons have no solid side, a slab or a stair no solid underside); null for any other. */
    public static Boolean mcc$gameSideSolid(Block block, IBlockAccess world, int x, int y, int z, ForgeDirection side) {
        return block != null && block.mcc$row != null && block.mcc$vanillaShell() ? block.isSideSolid(world, x, y, z, side) : null;
    }

    public boolean isWood(IBlockAccess world, int x, int y, int z) {
        return mcc$shellTagged(world, x, y, z, net.minecraft.tags.BlockTags.LOGS); // the logs that came after 1.7.10
    }

    /** Whether this wraps a block of the game (none of 1.7.10's own classes for it) that has the tag at the position. */
    private boolean mcc$shellTagged(IBlockAccess world, int x, int y, int z, net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> tag) {
        var state = mcc$shellState(world, x, y, z);
        return state != null && state.is(tag);
    }

    // ---- Forge hooks 1.7.10 mods override or call (defaults as Forge had them)

    /** Wrench/rotation: rotates this block about {@code axis}; false when it cannot. */
    public boolean rotateBlock(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, ForgeDirection axis) {
        // Forge's default rotated the game's own blocks (RotationHelper); a mod's block that does not override this does not rotate
        return mcc$vanilla != null && BlockBridge.rotateVanilla(this, world, x, y, z, axis);
    }

    public ForgeDirection[] getValidRotations(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return legacyconnector.v1_7_10.net.minecraftforge.common.util.RotationHelper.getValidVanillaBlockRotations(this);
    }

    /** Forge: dyes the block, true when it changed. Wool does ({@code BlockColored}); mods override it. */
    public boolean recolourBlock(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, ForgeDirection side, int colour) {
        return false;
    }

    /** Whether ray traces may hit this block for this metadata ({@code boolean}: the player is holding the block's item). */
    public boolean canCollideCheck(int meta, boolean includeLiquid) {
        if (blockMaterial == Material.air && mcc$vanillaShell()) return false; // 1.7.10's BlockAir: ray traces never hit air
        return isCollidable();
    }

    public void beginLeavesDecay(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
    }

    public float getAmbientOcclusionLightValue() {
        if (mcc$row != null && mcc$vanillaShell() && mcc$row.more().get("shade") != null) return Float.parseFloat(mcc$row.more().get("shade"));
        return isBlockNormalCube() ? 0.2F : 1.0F;
    }

    public legacyconnector.v1_7_10.net.minecraft.item.ItemStack getPickBlock(legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition target,
            legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        // Forge 1.7.10: the block's getItem (sugar cane gives the reeds item, crops their seeds, a cauldron its item) with the
        // damage the item's own block reports. Thaumcraft's Thaumometer scans blocks through this and keys aspects by the result.
        // Water and lava: a modern fluid is one block with no item, but the world reads every source as the flowing block (1.7.10 had
        // the still block there, and mods register aspects, fluids and names against that one): answer the still block's item.
        Block still = this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.flowing_water ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.water
                : this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.flowing_lava ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.lava : null;
        if (still != null) {
            Item stillItem = Item.getItemFromBlock(still);
            return stillItem == null ? null : new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(stillItem, 1, 0);
        }
        Item item = getItem(world, x, y, z);
        if (item == null) return null;
        Block block = item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock && !isFlowerPot() ? Block.getBlockFromItem(item) : this;
        if (block == null) block = this;
        return new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, block.getDamageValue(world, x, y, z));
    }

    public legacyconnector.v1_7_10.net.minecraft.item.ItemStack getPickBlock(legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition target,
            legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        return getPickBlock(target, world, x, y, z);
    }

    public boolean isFireSource(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, ForgeDirection side) {
        return isFireSource(world, x, y, z, world.getBlockMetadata(x, y, z), side);
    }

    /**
     * Forge 1.6.4 / 1.5.2 shape of {@link #isFireSource(World, int, int, int, ForgeDirection)}, with the metadata: 1.6.4 mods override this one and the
     * engine reaches it from the 1.7.10 shaped method above; the default is the vanilla rule.
     */
    public boolean isFireSource(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int metadata, ForgeDirection side) {
        if (side != ForgeDirection.UP) return false;
        if (this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.netherrack) return true;
        return this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.bedrock && world != null && world.mcc$levelObject() != null
                && world.mcc$levelObject().dimension() == net.minecraft.world.level.Level.END;
    }

    public boolean isFertile(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.farmland && world.getBlockMetadata(x, y, z) > 0;
    }

    /** Whether the block wants scheduled/random updates registered; 1.7.10 answered yes for every block. */
    public boolean requiresUpdates() {
        return true;
    }

    /** 1.7.10's misnamed query: true when entities can walk through (an open door, a fence gate, water but not lava). */
    public boolean getBlocksMovement(IBlockAccess world, int x, int y, int z) {
        var state = mcc$shellState(world, x, y, z);
        if (state != null) return state.isPathfindable(net.minecraft.world.level.pathfinder.PathComputationType.LAND);
        Boolean walk = mcc$rowFlag("walk", !getMaterial().blocksMovement());
        return walk != null ? walk : !getMaterial().blocksMovement();
    }

    /** Forge 1.7.10: the wither and the dragon may not break the blocks the game protects from them (the modern immunity tags). */
    public boolean canEntityDestroy(IBlockAccess world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        var modern = entity == null ? null : entity.mcc$entity;
        if (entity != null && entity.mcc$hosted()) {
            return org.kylebeep.legacyconnector.v1_7_10.entity.BossBlocks1710.takes(entity, this, world, x, y, z);
        }
        boolean wither = modern instanceof net.minecraft.world.entity.boss.wither.WitherBoss;
        boolean dragon = modern instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon;
        if ((!wither && !dragon) || world == null) return true;
        net.minecraft.world.level.block.state.BlockState state;
        try {
            state = world.mcc$modernState(x, y, z);
        } catch (RuntimeException e) {
            return true;
        }
        if (state == null) return true;
        return !state.is(wither ? net.minecraft.tags.BlockTags.WITHER_IMMUNE : net.minecraft.tags.BlockTags.DRAGON_IMMUNE);
    }

    public void velocityToAddToEntity(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, legacyconnector.v1_7_10.net.minecraft.util.Vec3 velocity) {
    }

    public boolean isBed(IBlockAccess world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase player) {
        return this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.bed;
    }

    /** Forge: as Forge had it, true for the half with the head bit (8) set. */
    public boolean isBedFoot(IBlockAccess world, int x, int y, int z) {
        return BlockBed.isBlockHeadOfBed(world.getBlockMetadata(x, y, z));
    }

    public int getBedDirection(IBlockAccess world, int x, int y, int z) {
        return BlockDirectional.getDirection(world.getBlockMetadata(x, y, z));
    }

    public legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates getBedSpawnPosition(IBlockAccess world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        return world instanceof World w ? BlockBed.getSafeExitLocation(w, x, y, z, 0) : null;
    }

    /** Forge: marks the bed occupied (metadata bit 4) or free. */
    public void setBedOccupied(IBlockAccess world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player,
            boolean occupied) {
        if (world instanceof World w) BlockBed.setBedOccupied(w, x, y, z, occupied);
    }

    public boolean isBurning(IBlockAccess world, int x, int y, int z) {
        return false;
    }

    public boolean shouldCheckWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        return isNormalCube();
    }

    public boolean getWeakChanges(IBlockAccess world, int x, int y, int z) {
        return false;
    }

    public boolean addDestroyEffects(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int meta,
            legacyconnector.v1_7_10.net.minecraft.client.particle.EffectRenderer effects) {
        return addBlockDestroyEffects(world, x, y, z, meta, effects);
    }

    /** Forge 1.6.4's name of {@link #addDestroyEffects}: 1.6.4 blocks override this one, and the game's call reaches it. */
    public boolean addBlockDestroyEffects(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int meta,
            legacyconnector.v1_7_10.net.minecraft.client.particle.EffectRenderer effects) {
        return false;
    }

    public boolean isLeaves(IBlockAccess world, int x, int y, int z) {
        return getMaterial() == Material.leaves;
    }

    /**
     * Legacy {@code Block.blockFlammability[id]} / {@code Block.blockFireSpreadSpeed[id]} tables of 1.6.4 mods (they write the arrays instead of calling
     * {@code Blocks.fire.setFireInfo}): set by the forward layer when a mod first reads them, consulted by the default of the methods below.
     */
    public static volatile java.util.function.ToIntFunction<Block> mcc$legacyFlammability;
    public static volatile java.util.function.ToIntFunction<Block> mcc$legacyFireSpread;

    /**
     * Calls of the Forge 1.7.10 fire methods below that are inside a call of their 1.6.4 metadata shape on this thread. A 1.7.10 mod can declare a
     * method of that shape for its own use and call the 1.7.10 one from it (Natura's planks: {@code getFlammability(world, x, y, z, meta, face)}
     * asks {@code getFlammability(world, x, y, z, face)}); 1.7.10 Forge never called it, but here it overrides the 1.6.4 shape the defaults below
     * ask, and the two called each other until the stack overflowed (fire next to Natura planks crashed the server). Re-entered from there, the
     * 1.7.10 method of the same block answers what 1.7.10 Forge did: the fire table (other blocks asked meanwhile answer as usual).
     */
    private static final ThreadLocal<Block> MCC_FIRE_BLOCK = new ThreadLocal<>();

    public boolean isFlammable(IBlockAccess world, int x, int y, int z, ForgeDirection face) {
        Block outer = MCC_FIRE_BLOCK.get();
        if (outer == this) return legacyconnector.v1_7_10.net.minecraft.init.Blocks.fire.getFlammability(this) > 0;
        MCC_FIRE_BLOCK.set(this);
        try {
            return isFlammable(world, x, y, z, world.getBlockMetadata(x, y, z), face);
        } finally {
            MCC_FIRE_BLOCK.set(outer);
        }
    }

    /** Forge 1.6.4 shape with the metadata (1.6.4 mods override this one); the default asks {@link #getFlammability(IBlockAccess, int, int, int, ForgeDirection)}. */
    public boolean isFlammable(IBlockAccess world, int x, int y, int z, int metadata, ForgeDirection face) {
        return getFlammability(world, x, y, z, face) > 0;
    }

    public int getFlammability(IBlockAccess world, int x, int y, int z, ForgeDirection face) {
        Block outer = MCC_FIRE_BLOCK.get();
        if (outer == this) return legacyconnector.v1_7_10.net.minecraft.init.Blocks.fire.getFlammability(this);
        MCC_FIRE_BLOCK.set(this);
        try {
            return getFlammability(world, x, y, z, world.getBlockMetadata(x, y, z), face);
        } finally {
            MCC_FIRE_BLOCK.set(outer);
        }
    }

    /** Forge 1.6.4 shape with the metadata; the default asks the Forge 3.x shape (an int side), which 1.2.x mods override. */
    public int getFlammability(IBlockAccess world, int x, int y, int z, int metadata, ForgeDirection face) {
        return getFlammability(world, x, y, z, metadata, face == null ? -1 : face.ordinal());
    }

    /** Forge 3.x shape ({@code getFlammability(world, x, y, z, metadata, side)}): the legacy table entry of the block, else the vanilla fire table. */
    public int getFlammability(IBlockAccess world, int x, int y, int z, int metadata, int side) {
        java.util.function.ToIntFunction<Block> legacy = mcc$legacyFlammability;
        int v = legacy == null ? 0 : legacy.applyAsInt(this);
        return v > 0 ? v : legacyconnector.v1_7_10.net.minecraft.init.Blocks.fire.getFlammability(this);
    }

    public int getFireSpreadSpeed(IBlockAccess world, int x, int y, int z, ForgeDirection face) {
        Block outer = MCC_FIRE_BLOCK.get();
        if (outer == this) return legacyconnector.v1_7_10.net.minecraft.init.Blocks.fire.getEncouragement(this);
        MCC_FIRE_BLOCK.set(this);
        try {
            if (world instanceof legacyconnector.v1_7_10.net.minecraft.world.World w) return getFireSpreadSpeed(w, x, y, z, w.getBlockMetadata(x, y, z), face);
            return getFireSpreadSpeed(null, x, y, z, 0, face);
        } finally {
            MCC_FIRE_BLOCK.set(outer);
        }
    }

    /** Forge 1.6.4 shape (a {@code World} and the metadata; 1.6.4 mods override this one); the default is the legacy table entry of the block, else the vanilla fire table. */
    public int getFireSpreadSpeed(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int metadata, ForgeDirection face) {
        java.util.function.ToIntFunction<Block> legacy = mcc$legacyFireSpread;
        int v = legacy == null ? 0 : legacy.applyAsInt(this);
        return v > 0 ? v : legacyconnector.v1_7_10.net.minecraft.init.Blocks.fire.getEncouragement(this);
    }

    public final double getBlockBoundsMinX() {
        return minX;
    }

    public final double getBlockBoundsMaxX() {
        return maxX;
    }

    public final double getBlockBoundsMinY() {
        return minY;
    }

    public final double getBlockBoundsMaxY() {
        return maxY;
    }

    public final double getBlockBoundsMinZ() {
        return minZ;
    }

    public final double getBlockBoundsMaxZ() {
        return maxZ;
    }

    // ------------------------------------------------------------------ rendering (client)

    public IIcon getIcon(int side, int meta) {
        if (blockIndexInTexture >= 0 && mcc$vanilla == null) return org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.mcc$icon(this, blockIndexInTexture);
        if (this.blockIcon == null || this.blockIcon == mcc$autoIcon) {
            if (mcc$vanilla != null) return mcc$vanillaBlockIcon(side, meta);
        }
        return this.blockIcon;
    }

    /** {@link #mcc$before17}'s answer: 0 not asked yet, 1 no, 2 yes. Every thread finds the same one. */
    private byte mcc$era;

    /**
     * Whether a mod for 1.6.4 or older made this block. 1.7 gave several of the game's classes kinds, icons and drops of their own (red sand, nine flowers, two
     * more woods); a block of such a mod inherits what the class had in its time. Asked for every face of a chunk: the answer is kept.
     */
    protected final boolean mcc$before17() {
        byte era = mcc$era;
        if (era == 0) mcc$era = era = (byte) (mcc$vanilla == null && legacyconnector.v1_6_4.net.minecraft.util.Ids.madeBefore17(this) ? 2 : 1);
        return era == 2;
    }

    /**
     * Minecraft 1.4.7: the tile {@code offset} past the block's own index on its sprite sheet, for a mod block built with a tile index; null for every
     * other block. The getIcon overrides of the vanilla classes such mods extend answer it first: their 1.7.10 icons (BlockFlower's dandelion) are not
     * what the 1.4.7 class drew (its own tile, #357).
     */
    protected final IIcon mcc$sheetTile(int offset) {
        if (blockIndexInTexture < 0 || mcc$vanilla != null) return null;
        return org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.mcc$icon(this, blockIndexInTexture + offset);
    }

    /**
     * The icon of a vanilla block for a 1.4.7 caller. Its furnaces, the lit one too, answered the unlit front for side 3 whatever the metadata
     * (BlockFurnace had only the method that takes a side); from 1.5 on the front is the side equal to the metadata.
     */
    public final IIcon mcc$icon147(int side, int meta) {
        boolean furnace = this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.furnace || this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.lit_furnace;
        return furnace ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.furnace.getIcon(side, 3) : getIcon(side, meta);
    }

    /** Minecraft 1.4.7: the sprite sheet index of a side for a metadata value. */
    public int getBlockTextureFromSideAndMetadata(int side, int meta) {
        if (blockIndexInTexture < 0 && mcc$vanilla != null) {
            // a vanilla block: its tile of /terrain.png (RedPower's covers draw the material's texture from that sheet)
            try {
                IIcon icon = mcc$icon147(side, meta);
                int index = org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.terrainIndexOf(icon == null ? null : icon.getIconName());
                if (index >= 0) return index;
                if (icon != null) return org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.indexOf(icon, true);
            } catch (RuntimeException | LinkageError e) {
                // no tile
            }
        }
        return blockIndexInTexture;
    }

    /** Forge 1.4.7: whether the block draws the default sprite sheet's texture (RedPower's covers read it). */
    public boolean isDefaultTexture = true;

    /** Minecraft 1.4.7: the light level (0 to 1) the block shows at the position. */
    public float getBlockBrightness(IBlockAccess world, int x, int y, int z) {
        int packed = getMixedBrightnessForBlock(world, x, y, z);
        return Math.max((packed >> 4) & 15, (packed >> 20) & 15) / 15.0F;
    }

    /** Forge 1.4.7's per-block sprite sheet ({@code ITextureProvider}); {@code /terrain.png} unless set. */
    public Block setTextureFile(String file) {
        this.mcc$textureFile = file;
        return this;
    }

    /** The sheet {@link #setTextureFile} set (or an override returning one), null for a block that never named one (every 1.5.2+ and 1.7.10 block). */
    public final boolean mcc$hasTextureFile() {
        return mcc$textureFile != null;
    }

    public String getTextureFile() {
        return mcc$textureFile != null ? mcc$textureFile : "/terrain.png";
    }

    /**
     * The icon registerBlockIcons left in {@code blockIcon}: model generation falls back to it when a mod's getIcon returns
     * null for every metadata (ChromatiCraft's TESR machines keep their faces in a per-tile table that is empty for them and
     * register only "chromaticraft:transparent" here, for particles).
     */
    public final IIcon mcc$blockIcon() {
        return this.blockIcon;
    }

    /** The first icons registerBlockIcons registered, whichever way it keeps them (Binnie's machines hand them to their own tables): the last resort of model generation. */
    public java.util.List<IIcon> mcc$registeredIcons = java.util.List.of();

    /** The icon {@link #mcc$fillVanillaIcon} put in {@code blockIcon}; {@link #getIcon(int, int)} still answers per face and metadata. */
    private IIcon mcc$autoIcon;

    /**
     * A vanilla wrapper's {@code blockIcon} as 1.7.10's registerBlockIcons left it (its side texture): coremods read the field
     * directly (LOTR's patch gives BlockStone a getIcon that returns it), so it must not stay null. Runs before mods register icons.
     */
    public final void mcc$fillVanillaIcon() {
        if (mcc$vanilla == null) return;
        // the class's other icon fields (Blocks.grass.field_149993_M, the snowy side a mod's snowy grass draws)
        org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaIconFields.fill(this, mcc$vanilla.legacyName(), Block::mcc$vanillaIcon);
        if (this.blockIcon != null) return;
        IIcon icon = getIcon(2, 0); // the wrapper's own vanilla rule (anvil_base, endframe_side...)
        if (icon == null) icon = mcc$vanillaBlockIcon(2, 0);
        this.blockIcon = this.mcc$autoIcon = icon;
    }

    /** {@code blockIcon} unless it is only the one {@link #mcc$fillVanillaIcon} filled in: null means "use the vanilla rule". */
    protected final IIcon mcc$ownIcon() {
        return this.blockIcon == mcc$autoIcon ? null : this.blockIcon;
    }

    /** The icon of a vanilla block's face under its 1.7.10 name (see {@code VanillaIcons}). */
    protected final IIcon mcc$vanillaBlockIcon(int side, int meta) {
        if (mcc$vanilla != null && net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            // a modern mod's block: no 1.7.10 name stands for its texture, the sprite of its own model does
            String sprite = org.kylebeep.legacyconnector.v1_7_10.client.VanillaModelIcons.modBlockSprite(
                    org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern(this, meta), side);
            if (sprite != null) return legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite.makeAtlasSprite(sprite);
        }
        return mcc$vanillaIcon(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaIcons.name(this, mcc$vanilla != null ? mcc$vanilla.legacyName() : textureName, side, meta));
    }

    private static final legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap VANILLA_ICONS =
            new legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap(0, "textures/blocks");

    /**
     * After the icon stitch, for a mod block that took over a vanilla slot ({@code Blocks.leaves} and the like): the icon fields of the
     * vanilla class that the mod left empty get vanilla's icons, since other mods read them from the slot. Filled fields are kept.
     */
    public void mcc$fillMissingVanillaIcons() {
    }

    /** Vanilla icons by 1.7.10 name for an icon array a mod left empty (or short, or holding nulls); the array as it was otherwise. */
    protected static IIcon[] mcc$fillIcons(IIcon[] icons, String... names) {
        boolean complete = icons != null && icons.length >= names.length;
        if (complete) for (int i = 0; i < names.length; i++) complete &= icons[i] != null;
        if (complete) return icons;
        IIcon[] out = new IIcon[names.length];
        for (int i = 0; i < names.length; i++) out[i] = icons != null && i < icons.length && icons[i] != null ? icons[i] : mcc$vanillaIcon(names[i]);
        return out;
    }

    /** The icon of a vanilla texture under its 1.7.10 name (mods ask vanilla blocks for their icons). */
    protected static IIcon mcc$vanillaIcon(String name) {
        if (name == null) return null;
        IIcon icon = VANILLA_ICONS.registerIcon("minecraft:" + name);
        if (icon instanceof legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite sprite) sprite.mcc$legacyName = name;
        return icon;
    }

    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        return getIcon(side, world.getBlockMetadata(x, y, z));
    }

    /** The icon the block's item draws with (glass panes override it); the side's icon by default. */
    public IIcon getItemIcon(int side, int meta) {
        return getIcon(side, meta);
    }

    public final IIcon getBlockTextureFromSide(int side) {
        return getIcon(side, 0);
    }

    public void registerBlockIcons(IIconRegister register) {
        // (a 1.5.2 block of a class with fixed textures still had this one after its own name; a mod may override getTextureName)
        boolean fixed = mcc$vanilla == null && textureName == null && org.kylebeep.legacyconnector.v1_7_10.Assets1710.classTexture152(this) != null;
        this.blockIcon = register.registerIcon(fixed ? mcc$ownTextureName() : getTextureName());
    }

    /** 1.7.10: a side shows unless it is flush with the block's cell and the neighbour (at x, y, z) is an opaque cube. */
    public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
        boolean shown;
        if (side == 0 && minY > 0.0D || side == 1 && maxY < 1.0D || side == 2 && minZ > 0.0D || side == 3 && maxZ < 1.0D
                || side == 4 && minX > 0.0D || side == 5 && maxX < 1.0D) {
            shown = true;
        } else {
            Block neighbour = world.getBlock(x, y, z);
            shown = neighbour == null || !neighbour.isOpaqueCube();
        }
        var hooks = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.SIDE_RENDERED;
        return hooks.active() && hooks.modify(0, shown, this, world, x, y, z, side) instanceof Boolean b ? b : shown;
    }

    public int getBlockColor() {
        return 16777215;
    }

    public int getRenderColor(int meta) {
        return 16777215;
    }

    public int colorMultiplier(IBlockAccess world, int x, int y, int z) {
        return 16777215;
    }

    public void setBlockBoundsForItemRender() {
        if (mcc$row != null && mcc$vanillaShell()) mcc$rowBounds("item");
    }

    public void getSubBlocks(Item item, CreativeTabs tab, List list) {
        java.util.ArrayList<ItemStack> items = new java.util.ArrayList<>();
        addCreativeItems(items);
        if (items.isEmpty()) items.add(new ItemStack(item, 1, 0));
        list.addAll(items);
    }

    /** 1.4.7: the stacks the block shows in the creative inventory (a block with subtypes overrides this; the default is the block itself). */
    public void addCreativeItems(java.util.ArrayList itemList) {
    }

    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superToVanilla(this, "randomDisplayTick")) return; // a mod's block running in a vanilla one passed the call on
        var level = mcc$gameLevel(world, x, y, z);
        if (level != null) org.kylebeep.legacyconnector.core.GameBlockCalls.animate(level, new net.minecraft.core.BlockPos(x, y, z));
    }

    // ------------------------------------------------------------------ gameplay callbacks (called by the adapter)

    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.awaitsSuper(this, "onBlockActivated")) return org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superAnswer(this, "onBlockActivated");
        // a machine or robot of a mod clicks a block of the game: its door, repeater, chest or furnace answers
        var level = mcc$gameLevel(world, x, y, z);
        if (level == null || player == null) return false;
        var hit = new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(x + hitX, y + hitY, z + hitZ),
                net.minecraft.core.Direction.from3DDataValue(side), new net.minecraft.core.BlockPos(x, y, z), false);
        boolean[] used = {false};
        org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.plain(this, "onBlockActivated",
                () -> used[0] = org.kylebeep.legacyconnector.core.GameBlockCalls.use(level, hit.getBlockPos(), player.mcc$player(), hit));
        return used[0];
    }

    /**
     * The level in which this block of the game stands at the place, for a hook a mod calls itself: the wrapper has no code for it, the block in the world does it.
     * Also for a mod's block that took the game's place and passed such a call on to {@code super}; the call into the world is then made
     * {@link org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710#plain plain}, so that it does not come back to the mod's code.
     * Null for a block of a mod's own, another block there, and where the level may not be touched (a chunk being generated).
     */
    protected final net.minecraft.world.level.Level mcc$gameLevel(World world, int x, int y, int z) {
        if (world == null || mcc$vanilla == null) return null;
        var level = world.mcc$liveLevel();
        return org.kylebeep.legacyconnector.core.GameBlockCalls.reachable(level) && world.getBlock(x, y, z) == this ? level : null;
    }

    public void onBlockClicked(World world, int x, int y, int z, EntityPlayer player) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superToVanilla(this, "onBlockClicked")) return; // a mod's block running in a vanilla one passed the call on
        var level = mcc$gameLevel(world, x, y, z);
        if (level != null && player != null) org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.plain(this, "onBlockClicked",
                () -> org.kylebeep.legacyconnector.core.GameBlockCalls.attack(level, new net.minecraft.core.BlockPos(x, y, z), player.mcc$player()));
    }

    /** Called now and then while it rains on the block (cauldrons fill up). */
    public void fillWithRain(World world, int x, int y, int z) {
    }

    public void onBlockAdded(World world, int x, int y, int z) {
        org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superToVanilla(this, "onBlockAdded"); // a mod's block running in a vanilla one passed the call on
    }

    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superToVanilla(this, "breakBlock")) return;
        // a block of the game drops what it holds when it goes: a mod that calls this and then removes the block must find its contents still there
        if (mcc$vanilla == null && hasTileEntity(meta) && !(this instanceof BlockContainer)) world.removeTileEntity(x, y, z);
    }

    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superToVanilla(this, "onNeighborBlockChange")) return; // a mod's block running in a vanilla one passed the call on
        // a mod tells a block of the game itself (RedPower's wires and gates do, and never ask the world to): the game's block looks around, as it did there
        if (mcc$vanilla != null && world != null) world.mcc$tellGame(x, y, z, this, neighbor);
    }

    public void onNeighborChange(IBlockAccess world, int x, int y, int z, int tileX, int tileY, int tileZ) {
    }

    /**
     * 1.7.10 had one update for scheduled and random ticks. For a vanilla block it runs the modern block's random tick (crop
     * and sapling growth, which growth lamps and accelerators call it for) or, for blocks without one, its scheduled tick. Called by a coremod hook
     * that stands in for a scheduled tick ({@link #mcc$SCHEDULED} set), it runs the scheduled tick.
     */
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superToVanilla(this, "updateTick")) return;
        if (mcc$vanilla == null || world == null || !(world.mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel level)) return;
        var pos = new net.minecraft.core.BlockPos(x, y, z);
        var state = level.getBlockState(pos);
        if (state.getBlock() != org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.modernBlock(this)) return;
        boolean randomly = !Boolean.TRUE.equals(mcc$SCHEDULED.get()) && state.isRandomlyTicking();
        // vanilla's own tick: from a mod's block that took the vanilla one's place this is the super call of its updateTick, which must not come back to it
        org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.plain(this, "updateTick", () -> {
            if (randomly) state.randomTick(level, pos, level.random);
            else state.tick(level, pos, level.random);
        });
    }

    /** Set while a coremod hook stands in for a vanilla block's scheduled tick: {@link #updateTick} then runs the modern scheduled tick. */
    public static final ThreadLocal<Boolean> mcc$SCHEDULED = new ThreadLocal<>();

    public int onBlockPlaced(World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ, int meta) {
        return meta;
    }

    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superToVanilla(this, "onBlockPlacedBy"); // a mod's block running in a vanilla one passed the call on
    }

    public void onPostBlockPlaced(World world, int x, int y, int z, int meta) {
    }

    /**
     * Minecraft 1.2.5's {@code updateMetadataOnPlaced(world, x, y, z, side)}: called right after the block was set, with the side the item was used
     * on (1.4.7 moved this into {@code onBlockPlaced}'s metadata). The loader names a mod's override {@code mcc125$updateMetadataOnPlaced}.
     */
    public void mcc125$updateMetadataOnPlaced(World world, int x, int y, int z, int side) {
    }

    /** Minecraft 1.3's form of it, which is also told where on that side the click was. */
    public void mcc125$updateMetadataOnPlaced(World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
        mcc125$updateMetadataOnPlaced(world, x, y, z, side);
    }

    public void onBlockHarvested(World world, int x, int y, int z, int meta, EntityPlayer player) {
    }

    public void onBlockDestroyedByPlayer(World world, int x, int y, int z, int meta) {
    }

    public void onBlockPreDestroy(World world, int x, int y, int z, int meta) {
    }

    /** Forge: how the block is removed when a player breaks it (return false to keep it). */
    public boolean removedByPlayer(World world, EntityPlayer player, int x, int y, int z) {
        // a swapped vanilla block's super call
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.awaitsSuper(this, "removedByPlayer")) return org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superAnswer(this, "removedByPlayer");
        return world.setBlockToAir(x, y, z);
    }

    public boolean removedByPlayer(World world, EntityPlayer player, int x, int y, int z, boolean willHarvest) {
        return removedByPlayer(world, player, x, y, z);
    }

    /** Vanilla: adds the collision boxes that intersect {@code mask} (blocks with several boxes override this). */
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list, Entity entity) {
        var shape = mcc$shellShape(world, x, y, z, true);
        if (shape != null) {
            // a vanilla block of several boxes (fences, stairs, cauldrons, the end portal frame with its eye): each box of the modern shape
            for (var b : shape.toAabbs()) {
                AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x + b.minX, y + b.minY, z + b.minZ, x + b.maxX, y + b.maxY, z + b.maxZ);
                if (mask.intersectsWith(box)) list.add(box);
            }
            return;
        }
        AxisAlignedBB box = getCollisionBoundingBoxFromPool(world, x, y, z);
        if (box != null && mask.intersectsWith(box)) list.add(box);
    }

    /** Forge: whether entities can climb this block. */
    public boolean isLadder(IBlockAccess world, int x, int y, int z, EntityLivingBase entity) {
        return mcc$shellTagged(world, x, y, z, net.minecraft.tags.BlockTags.CLIMBABLE);
    }

    /** Forge: whether the plant can grow on this block from the given side (the default rules of 1.7.10 Forge). */
    public boolean canSustainPlant(IBlockAccess world, int x, int y, int z, ForgeDirection direction,
            legacyconnector.v1_7_10.net.minecraftforge.common.IPlantable plantable) {
        Block plant = plantable.getPlant(world, x, y + direction.offsetY, z);
        legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType type = plantable.getPlantType(world, x, y + direction.offsetY, z);
        if (plant == legacyconnector.v1_7_10.net.minecraft.init.Blocks.cactus && this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.cactus) return true;
        if (plant == legacyconnector.v1_7_10.net.minecraft.init.Blocks.reeds && this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.reeds) return true;
        if (plantable instanceof BlockBush bush && bush.canPlaceBlockOn(this)) return true;
        if (type == null) return false;
        // an added constant: a switch map made before it was added is too short for it
        if (type.ordinal() > legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType.Crop.ordinal()) return false;
        switch (type) {
            case Desert:
                return this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.sand;
            case Nether:
                return this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.soul_sand;
            case Crop:
                return this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.farmland;
            case Cave:
                return isSideSolid(world, x, y, z, ForgeDirection.UP);
            case Plains:
                return this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.grass || this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.dirt
                        || this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.farmland;
            case Water:
                return world.getBlock(x, y, z).getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.water
                        && world.getBlockMetadata(x, y, z) == 0;
            case Beach: {
                boolean isBeach = this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.grass || this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.dirt
                        || this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.sand;
                boolean hasWater = world.getBlock(x - 1, y, z).getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.water
                        || world.getBlock(x + 1, y, z).getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.water
                        || world.getBlock(x, y, z - 1).getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.water
                        || world.getBlock(x, y, z + 1).getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.water;
                return isBeach && hasWater;
            }
            default:
                return false;
        }
    }

    /** Forge: whether a creature type can spawn on this block. */
    public boolean canCreatureSpawn(legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType type, IBlockAccess world, int x, int y, int z) {
        return isSideSolid(world, x, y, z, ForgeDirection.UP);
    }

    /** Forge: the block is destroyed by an explosion. */
    public void onBlockExploded(World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.world.Explosion explosion) {
        world.setBlockToAir(x, y, z);
        onBlockDestroyedByExplosion(world, x, y, z, explosion);
    }

    /** The 1.4.7 form (no explosion argument). A mod's own is reached through the 1.7.10 form, which the loader gives its class (forward/1.4.7/bridge-methods.tsv). */
    public void onBlockDestroyedByExplosion(World world, int x, int y, int z) {
        onBlockDestroyedByExplosion(world, x, y, z, null);
    }

    /** 1.4.7 Forge: ore generation may replace this block (what 1.7.10 asks per target block through {@link #isReplaceableOreGen}). */
    public boolean isGenMineableReplaceable(World world, int x, int y, int z) {
        return isReplaceableOreGen(world, x, y, z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone);
    }

    /** 1.4.7: the translated name of the block, from its unlocalized name. */
    public String translateBlockName() {
        return getLocalizedName();
    }

    public void onBlockDestroyedByExplosion(World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.world.Explosion explosion) {
    }

    public boolean canDropFromExplosion(legacyconnector.v1_7_10.net.minecraft.world.Explosion explosion) {
        return true;
    }

    /** Forge: how much this block adds to an enchanting table's power (bookshelves: 1). */
    public float getEnchantPowerBonus(World world, int x, int y, int z) {
        return this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.bookshelf
                || mcc$shellTagged(world, x, y, z, net.minecraft.tags.BlockTags.ENCHANTMENT_POWER_PROVIDER) ? 1.0F : 0.0F;
    }

    /** Forge: whether the block can be part of a beacon pyramid (vanilla: emerald, gold, diamond and iron blocks). */
    public boolean isBeaconBase(IBlockAccess world, int x, int y, int z, int beaconX, int beaconY, int beaconZ) {
        return this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.emerald_block || this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.gold_block
                || this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.diamond_block || this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.iron_block
                || mcc$shellTagged(world, x, y, z, net.minecraft.tags.BlockTags.BEACON_BASE_BLOCKS);
    }

    public boolean isFoliage(IBlockAccess world, int x, int y, int z) {
        return false;
    }

    public boolean canBeReplacedByLeaves(IBlockAccess world, int x, int y, int z) {
        // 1.7.10: not a full block, a value each block stores when it is made; leaves are opaque at that moment, so leaves never replace other leaves
        if (mcc$vanilla == null) return !isFullBlock();
        return this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.air
                || getMaterial() != legacyconnector.v1_7_10.net.minecraft.block.material.Material.leaves && !isOpaqueCube();
    }

    public boolean canSustainLeaves(IBlockAccess world, int x, int y, int z) {
        return mcc$shellTagged(world, x, y, z, net.minecraft.tags.BlockTags.LOGS);
    }

    /** Vanilla: whether the block at the position (a neighbour, as liquids ask) is of a solid material. */
    public boolean isBlockSolid(IBlockAccess world, int x, int y, int z, int side) {
        Block block = world == null ? null : world.getBlock(x, y, z);
        return (block != null ? block : this).getMaterial().isSolid();
    }

    public int getMixedBrightnessForBlock(IBlockAccess world, int x, int y, int z) {
        Block there = world.getBlock(x, y, z); // of the block that is there, as in 1.7.10
        int light = world.getLightBrightnessForSkyBlocks(x, y, z, there.getLightValue(world, x, y, z));
        if (light != 0 || !(there instanceof BlockSlab)) return light;
        // a slab in the dark: what is below it
        return world.getLightBrightnessForSkyBlocks(x, y - 1, z, world.getBlock(x, y - 1, z).getLightValue(world, x, y - 1, z));
    }

    public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int meta) {
        // coremod hooks of 1.7.10's base harvestBlock (CoremodSitesWorld.HARVEST_START/END); a block's own harvest that calls this one reaches them here
        org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.harvest(false, this, world, player, x, y, z, meta);
        mcc$countHarvest(player, meta);
        if (!mcc$harvestSilk(world, player, x, y, z, meta)) mcc$harvestDrops(world, player, x, y, z, meta);
        org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.harvest(true, this, world, player, x, y, z, meta);
    }

    /** The first lines of 1.7.10's {@code harvestBlock}: the block counts as mined (this version counts per modern block), and the work makes hungry (0.025). */
    protected final void mcc$countHarvest(EntityPlayer player, int meta) {
        if (player == null) return;
        if (player.mcc$player() != null) player.mcc$player().awardStat(net.minecraft.stats.Stats.BLOCK_MINED.get(BlockBridge.toModern(this, meta).getBlock()));
        player.addExhaustion(0.025F);
    }

    /** The Silk Touch half of 1.7.10's {@code harvestBlock}: with the enchantment in hand the block itself drops ({@code createStackedBlock}); whether it did. */
    protected final boolean mcc$harvestSilk(World world, EntityPlayer player, int x, int y, int z, int meta) {
        if (!legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentHelper.getSilkTouchModifier(player)) return false;
        ArrayList<ItemStack> items = null;
        if (mcc$vanilla != null) {
            // a block of the game: its loot table knows what Silk Touch gives
            if (player.mcc$entity instanceof net.minecraft.world.entity.player.Player modern) {
                items = mcc$modernDrops(world, x, y, z, meta, modern.getMainHandItem(), false);
            }
        }
        if (items == null) {
            if (!canSilkHarvest(world, player, x, y, z, meta)) return false;
            items = new ArrayList<>();
            ItemStack block = createStackedBlock(meta);
            if (block != null) items.add(block);
        }
        legacyconnector.v1_7_10.net.minecraftforge.event.ForgeEventFactory.fireBlockHarvesting(items, world, this, x, y, z, meta, 0, 1.0F, true, player);
        for (ItemStack stack : items) dropBlockAsItem(world, x, y, z, stack);
        return true;
    }

    /** The other half: the block's drops at the player's Fortune, with {@link #harvesters} set for the block's own code. */
    protected final void mcc$harvestDrops(World world, EntityPlayer player, int x, int y, int z, int meta) {
        harvesters.set(player);
        try {
            dropBlockAsItem(world, x, y, z, meta, legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentHelper.getFortuneModifier(player));
        } finally {
            harvesters.set(null);
        }
    }

    /** The player the drops being asked for are broken by (null: none), for the host's own way of asking. */
    public final void mcc$harvester(EntityPlayer player) {
        harvesters.set(player);
    }

    /**
     * Forge: whether the player gets the block's drops with what is in hand. Machines that break blocks (a block breaker's stand-in player) ask it before they call
     * {@link #harvestBlock}, and a block that overrides it asks its {@code super}.
     */
    public boolean canHarvestBlock(EntityPlayer player, int meta) {
        return legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.canHarvestBlock(this, player, meta);
    }

    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superToVanilla(this, "onEntityCollidedWithBlock")) return; // a mod's block running in a vanilla one passed the call on
        var level = mcc$gameLevel(world, x, y, z); // a mod's arrow tells the block it stuck in: a pressure plate, a tripwire
        if (level != null && entity != null) org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.plain(this, "onEntityCollidedWithBlock",
                () -> org.kylebeep.legacyconnector.core.GameBlockCalls.touch(level, new net.minecraft.core.BlockPos(x, y, z), entity.mcc$entity));
    }

    public void onEntityWalking(World world, int x, int y, int z, Entity entity) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superToVanilla(this, "onEntityWalking")) return; // a mod's block running in a vanilla one passed the call on
        var level = mcc$gameLevel(world, x, y, z); // a mod's cover on redstone ore lets it glow
        if (level != null && entity != null) org.kylebeep.legacyconnector.core.GameBlockCalls.step(level, new net.minecraft.core.BlockPos(x, y, z), entity.mcc$entity);
    }

    public void onFallenUpon(World world, int x, int y, int z, Entity entity, float fallDistance) {
        org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superToVanilla(this, "onFallenUpon"); // a mod's block running in a vanilla one passed the call on
    }

    public boolean onBlockEventReceived(World world, int x, int y, int z, int id, int param) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.awaitsSuper(this, "onBlockEventReceived")) return org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superAnswer(this, "onBlockEventReceived");
        var level = mcc$gameLevel(world, x, y, z); // a mod moves the game's piston itself
        if (level == null) return false;
        boolean[] took = {false};
        org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.plain(this, "onBlockEventReceived",
                () -> took[0] = org.kylebeep.legacyconnector.core.GameBlockCalls.event(level, new net.minecraft.core.BlockPos(x, y, z), id, param));
        return took[0];
    }

    /** All that 1.7.10's own Block.canPlaceBlockAt asked; for the classes that have their old rule here and need no answer of the modern block. */
    protected final boolean mcc$spotFree(World world, int x, int y, int z) {
        return world.getBlock(x, y, z).isReplaceable(world, x, y, z);
    }

    /**
     * Whether this is the game's own plant and the game lets it stand where it does. An old mod may tick such a plant itself (a growth accelerator), and the old
     * code then drops it from every ground the old game did not know; what a player planted on one of those stays, as it does at the game's own updates.
     */
    public final boolean mcc$standsToday(World world, int x, int y, int z) {
        if (world == null || !mcc$vanillaShell() || world.getBlock(x, y, z) != this) return false;
        var state = mcc$shellState(world, x, y, z);
        return state != null && org.kylebeep.legacyconnector.core.worldgen.StandsToday.at(world.mcc$blockGetter(), state, new net.minecraft.core.BlockPos(x, y, z));
    }

    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        if (!mcc$spotFree(world, x, y, z)) return false;
        // a vanilla block whose class does not answer itself (a door, a crop, redstone wire...): whether its modern block survives there
        Boolean survives = mcc$shellSurvives(world, x, y, z);
        return survives == null || survives;
    }

    /** Whether this vanilla shell's modern block (its default state) can stand at the position; null when not a shell or not readable. */
    private Boolean mcc$shellSurvives(World world, int x, int y, int z) {
        if (world == null || !mcc$vanillaShell() || mcc$shellState(world, x, y, z) == null) return null;
        try {
            var state = mcc$modern != null ? mcc$modern.defaultBlockState()
                    : org.kylebeep.legacyconnector.core.flatten.VanillaFlattening.state(mcc$vanilla.legacyId(), 0);
            if (state == null || !(world.mcc$blockGetter() instanceof net.minecraft.world.level.LevelReader reader)) return null;
            return state.canSurvive(reader, new net.minecraft.core.BlockPos(x, y, z));
        } catch (RuntimeException e) {
            return null;
        }
    }

    public boolean canPlaceBlockOnSide(World world, int x, int y, int z, int side) {
        return canPlaceBlockAt(world, x, y, z);
    }

    public boolean canBlockStay(World world, int x, int y, int z) {
        // 1.7.10's own answer is yes; the blocks with a rule (plants, cake, carpet, repeaters...) have it in their class
        if (mcc$vanilla == null || mcc$vanilla.legacyId() >= 0) return true;
        // a block the old game did not have: the modern block at the position, as it stands there
        var state = mcc$shellState(world, x, y, z);
        if (state != null && world.mcc$blockGetter() instanceof net.minecraft.world.level.LevelReader reader) {
            try {
                return state.canSurvive(reader, new net.minecraft.core.BlockPos(x, y, z));
            } catch (RuntimeException ignored) {
                return true;
            }
        }
        return true;
    }

    public boolean canProvidePower() {
        // a vanilla block (redstone block, observer, trapped chest...) whose class does not answer itself is a power source as its modern block says;
        // wires of legacy mods (RedLogic) only connect to blocks that answer true
        Boolean power = mcc$rowFlag("power", false);
        if (power != null) return power;
        if (mcc$vanillaShell()) {
            try {
                var state = mcc$plainVanillaState();
                return state != null && state.isSignalSource();
            } catch (RuntimeException ignored) {
                // not bridged yet: no power source
            }
        }
        return false;
    }

    public int isProvidingWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        if (mcc$vanilla == null || world == null) return 0;
        return mcc$modBlockAt(world, x, y, z) ? mcc$ownSignal(side, false) : world.mcc$weakSignal(x, y, z, side);
    }

    public int isProvidingStrongPower(IBlockAccess world, int x, int y, int z, int side) {
        if (mcc$vanilla == null || world == null) return 0;
        return mcc$modBlockAt(world, x, y, z) ? mcc$ownSignal(side, true) : world.isBlockProvidingPowerTo(x, y, z, side);
    }

    /**
     * Whether the position holds a mod's block, not a vanilla one. A mod block that copies another block (a multiblock part showing
     * the block it replaced) asks that vanilla block for its power at its own position; reading the world there would ask the mod
     * block again, without end.
     */
    private boolean mcc$modBlockAt(IBlockAccess world, int x, int y, int z) {
        Block at = world.getBlock(x, y, z);
        return at != null && at != this && at.mcc$vanilla == null;
    }

    /** The power this vanilla block gives by itself, whatever stands at the position: 1.7.10's own method of the block class. */
    private int mcc$ownSignal(int side, boolean strong) {
        try {
            var state = mcc$plainVanillaState();
            if (state == null) return 0;
            var dir = net.minecraft.core.Direction.from3DDataValue(side);
            var empty = net.minecraft.world.level.EmptyBlockGetter.INSTANCE;
            return strong ? state.getDirectSignal(empty, net.minecraft.core.BlockPos.ZERO, dir) : state.getSignal(empty, net.minecraft.core.BlockPos.ZERO, dir);
        } catch (RuntimeException ignored) {
            return 0;
        }
    }

    public boolean canConnectRedstone(IBlockAccess world, int x, int y, int z, int side) {
        return canProvidePower() && side != -1;
    }

    public boolean hasComparatorInputOverride() {
        Boolean comparator = mcc$rowFlag("comparator", false);
        if (comparator != null) return comparator;
        if (mcc$vanillaShell()) {
            try {
                var state = mcc$modern != null ? mcc$modern.defaultBlockState()
                        : org.kylebeep.legacyconnector.core.flatten.VanillaFlattening.state(mcc$vanilla.legacyId(), 0);
                return state != null && state.hasAnalogOutputSignal();
            } catch (RuntimeException ignored) {
                // not bridged yet
            }
        }
        return false;
    }

    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        var state = mcc$shellState(world, x, y, z);
        if (state != null && state.hasAnalogOutputSignal() && world.mcc$blockGetter() instanceof net.minecraft.world.level.Level level) {
            try {
                return state.getAnalogOutputSignal(level, new net.minecraft.core.BlockPos(x, y, z));
            } catch (RuntimeException ignored) {
                return 0;
            }
        }
        return 0;
    }

    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        // a vanilla block whose class does not answer itself (a door, cake, cocoa, a fence...): its bounds are the modern outline at the
        // position, as 1.7.10's own class set them; legacy ray traces and selection boxes read them
        if (mcc$row != null && mcc$vanillaShell() && mcc$row.flag("fixed", false)) return; // those never change theirs (a sapling, a mushroom, carrots)
        var shape = mcc$shellShape(world, x, y, z, false);
        if (shape != null && !shape.isEmpty()) {
            var b = shape.bounds();
            setBlockBounds((float) b.minX, (float) b.minY, (float) b.minZ, (float) b.maxX, (float) b.maxY, (float) b.maxZ);
        }
    }

    /**
     * The modern block state at the position when this is a vanilla shell and the position is loaded and holds this block; this block's default state
     * when it holds another; else null.
     */
    private net.minecraft.world.level.block.state.BlockState mcc$shellState(IBlockAccess world, int x, int y, int z) {
        if (world == null || !mcc$vanillaShell()) return null;
        try {
            var state = world.mcc$modernState(x, y, z);
            // a mod's own view of the world (the block a RedPower frame carries) has no modern state: its block and metadata say which one it shows,
            // else a button asked there for its box kept the full cube
            if (state == null && !(world instanceof World) && world.getBlock(x, y, z) == this) {
                return org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern(this, world.getBlockMetadata(x, y, z));
            }
            // 1.7.10's classes answered for themselves wherever they were asked: a mod asking stone's box for an empty cell it is about to fill
            // (a placement check) got the cube, not the air's nothing. A cell that holds another block answers with this block's own default state.
            if (state != null && org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyBlock(state) != this) state = mcc$plainVanillaState();
            return state;
        } catch (RuntimeException | AbstractMethodError e) {
            return null;
        }
    }

    /** The modern collision (or outline) shape at the position, for a vanilla shell; null where it cannot be read. */
    private net.minecraft.world.phys.shapes.VoxelShape mcc$shellShape(IBlockAccess world, int x, int y, int z, boolean collision) {
        var state = mcc$shellState(world, x, y, z);
        if (state == null) return null;
        try {
            var getter = world.mcc$blockGetter();
            if (getter == null) getter = net.minecraft.world.level.EmptyBlockGetter.INSTANCE;
            var pos = new net.minecraft.core.BlockPos(x, y, z);
            return collision ? state.getCollisionShape(getter, pos) : state.getShape(getter, pos);
        } catch (RuntimeException e) {
            return null;
        }
    }

    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        // a vanilla block (air, torches, flowers, rails, water, fire...) whose class does not answer itself: its box is the modern block's
        // collision shape at the position, as 1.7.10's own classes answered (air and liquids: none, MFR's weather collector found the sky
        // blocked by a full box of air; fire: none, it was a full cube to legacy entities and mods' movement code)
        var shape = mcc$shellShape(world, x, y, z, true);
        if (shape != null) {
            if (shape.isEmpty()) return null;
            var box = shape.bounds();
            return AxisAlignedBB.getBoundingBox(x + box.minX, y + box.minY, z + box.minZ, x + box.maxX, y + box.maxY, z + box.maxZ);
        }
        if (mcc$row != null && mcc$vanillaShell()) {
            if ("-".equals(mcc$row.more().get("solid"))) return null;
            float[] b = mcc$row.box("solid");
            if (b != null) return AxisAlignedBB.getBoundingBox(x + b[0], y + b[1], z + b[2], x + b[3], y + b[4], z + b[5]);
        }
        return AxisAlignedBB.getBoundingBox(x + minX, y + minY, z + minZ, x + maxX, y + maxY, z + maxZ);
    }

    /** Ray against the block's bounds; the hit is in world coordinates, null when the ray misses. */
    public legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition collisionRayTrace(World world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraft.util.Vec3 start, legacyconnector.v1_7_10.net.minecraft.util.Vec3 end) {
        setBlockBoundsBasedOnState(world, x, y, z);
        // The legacy algorithm (AxisAlignedBB.calculateIntercept): unlike the modern AABB.clip it also hits from a start ON a face or inside
        // the box. Mods that walk a ray cell by cell start each step on the previous cell's boundary (BucketCraft's own ray trace).
        var hit = legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.getBoundingBox(minX, minY, minZ, maxX, maxY, maxZ)
                .calculateIntercept(start.addVector(-x, -y, -z), end.addVector(-x, -y, -z));
        if (hit == null) return null;
        return new legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition(x, y, z, hit.sideHit, hit.hitVec.addVector(x, y, z));
    }

    public boolean canPlaceTorchOnTop(World world, int x, int y, int z) {
        if (isSideSolid(world, x, y, z, ForgeDirection.UP)) return true;
        for (Class<?> c = getClass(); c != null; c = c.getSuperclass()) if (c.getSimpleName().equals("BlockFence")) return true;
        return this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.glass || this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.cobblestone_wall;
    }

    public boolean canReplace(World world, int x, int y, int z, int side, ItemStack stack) {
        return canPlaceBlockOnSide(world, x, y, z, side); // 1.7.10: Block.canReplace delegates to canPlaceBlockOnSide
    }

    /** Forge: called after a plant (a tree) grew on this block: grass and farmland turn to dirt, a mod's soil overrides this. */
    public void onPlantGrow(World world, int x, int y, int z, int sourceX, int sourceY, int sourceZ) {
        if (this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.grass || this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.farmland) {
            world.setBlock(x, y, z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.dirt, 0, 2);
        }
    }

    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
    }

    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        var shape = mcc$shellShape(world, x, y, z, false);
        if (shape != null && !shape.isEmpty()) {
            var b = shape.bounds();
            return AxisAlignedBB.getBoundingBox(x + b.minX, y + b.minY, z + b.minZ, x + b.maxX, y + b.maxY, z + b.maxZ);
        }
        return AxisAlignedBB.getBoundingBox(x + minX, y + minY, z + minZ, x + maxX, y + maxY, z + maxZ);
    }

    public float getPlayerRelativeBlockHardness(EntityPlayer player, World world, int x, int y, int z) {
        return legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.blockStrength(this, player, world, x, y, z); // a tool that does not fit is slower
    }

    // ------------------------------------------------------------------ drops

    public int quantityDropped(Random random) {
        var row = mcc$dropRow();
        if (row != null) return row.quantityDropped();
        return 1;
    }

    public int quantityDroppedWithBonus(int fortune, Random random) {
        return quantityDropped(random);
    }

    public int quantityDropped(int meta, int fortune, Random random) {
        return quantityDroppedWithBonus(fortune, random);
    }

    public Item getItemDropped(int meta, Random random, int fortune) {
        var row = mcc$dropRow();
        if (row != null) {
            // 1.7.10's dropped item ("=" the block's own item, "-" none)
            String d = row.itemDropped()[row.at(meta)];
            if (d.equals("-")) return null;
            if (!d.equals("=")) return Item.itemRegistry.getObject(d) instanceof Item i ? i : null;
        }
        return Item.getItemFromBlock(this);
    }

    public int damageDropped(int meta) {
        var row = mcc$dropRow();
        if (row != null) return row.damageDropped()[row.at(meta)];
        return 0;
    }

    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
        ArrayList<ItemStack> ret = mcc$modernDrops(world, x, y, z, metadata, fortune, true);
        if (ret != null) return ret;
        ret = new ArrayList<>();
        int count = quantityDropped(metadata, fortune, world.rand);
        for (int i = 0; i < count; i++) {
            Item item = getItemDropped(metadata, world.rand, fortune);
            if (item != null) ret.add(new ItemStack(item, 1, damageDropped(metadata)));
        }
        return ret;
    }

    /**
     * What a vanilla block drops today, or null for a mod's block and where the live level may not be asked. {@code asBefore}: iron and gold ore as the
     * ore block a legacy mod compares its drops with, not the raw metal ({@code OldOreDrops}).
     */
    private ArrayList<ItemStack> mcc$modernDrops(World world, int x, int y, int z, int metadata, int fortune, boolean asBefore) {
        if (mcc$vanilla == null || world == null) return null;
        var tool = net.minecraft.world.item.ItemStack.EMPTY;
        if (fortune > 0 && world.mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel level) {
            // the loot table reads Fortune from the tool; the legacy caller passes the level alone
            try {
                tool = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_PICKAXE);
                tool.enchant(level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                        .getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.FORTUNE), fortune);
            } catch (RuntimeException | LinkageError e) {
                return null; // fall back to the shell's own answer
            }
        }
        return mcc$modernDrops(world, x, y, z, metadata, tool, asBefore);
    }

    /** What the modern block drops for that tool; null for a block of a mod or without a live level. */
    private ArrayList<ItemStack> mcc$modernDrops(World world, int x, int y, int z, int metadata, net.minecraft.world.item.ItemStack tool, boolean asBefore) {
        // a mod's block in a vanilla one's place that says itself what it drops
        if (mcc$vanilla != null && !mcc$vanillaShell() && org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.ownDrops(this)) return null;
        // the live level only: while a chunk generates (a legacy generator's flowing liquid breaking a block) the real level must not be
        // touched from the generation thread (it deadlocked: The Lion King's liquid generator), and the shell's own answer serves there
        if (mcc$vanilla != null && world != null && world.mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            // The shim's vanilla blocks are shells without 1.7.10's drop logic (stone gave cobblestone for every variant, an ore its own block
            // like silk touch): what a mod asks of a vanilla block (a quarry's mined blocks) is the modern block's loot table.
            try {
                ArrayList<ItemStack> ret = new ArrayList<>();
                var pos = new net.minecraft.core.BlockPos(x, y, z);
                var state = org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern(this, metadata);
                var current = serverLevel.getBlockState(pos);
                var gone = org.kylebeep.legacyconnector.core.TakenAway.at(serverLevel, pos);
                if (current.getBlock() == state.getBlock() || mcc$showsAs(current, metadata)) state = current;
                else if (gone != null && mcc$showsAs(gone, metadata)) state = gone; // taken away first, asked afterwards
                for (var drop : net.minecraft.world.level.block.Block.getDrops(state, serverLevel, pos, serverLevel.getBlockEntity(pos), null, tool)) {
                    var before = asBefore ? org.kylebeep.legacyconnector.core.OldOreDrops.asBefore(state, drop) : null;
                    ItemStack legacy = ItemStack.mcc$wrap(before != null ? before : drop);
                    // an empty loot roll wraps to null; legacy callers iterate the list without checks (IC2's explosions)
                    if (legacy != null && legacy.getItem() != null) {
                        legacy.mcc$shownAsOre = before != null;
                        ret.add(legacy);
                    }
                }
                return ret;
            } catch (RuntimeException | LinkageError e) {
                return null; // fall back to the shell's own answer
            }
        }
        return null;
    }

    /** Whether legacy code sees that modern block as this one with that metadata: a deepslate ore reads as the ore, and drops what itself drops (#328). */
    final boolean mcc$showsAs(net.minecraft.world.level.block.state.BlockState there, int metadata) {
        return org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyBlock(there) == this
                && org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyMeta(there) == metadata;
    }

    public final void dropBlockAsItem(World world, int x, int y, int z, int meta, int fortune) {
        dropBlockAsItemWithChance(world, x, y, z, meta, 1.0F, fortune);
    }

    public void dropBlockAsItemWithChance(World world, int x, int y, int z, int meta, float chance, int fortune) {
        if (world.isRemote || World.mcc$get$restoringBlockSnapshots(world)) return;
        // the drops event sees iron and gold ore as the ore, as it does when a player breaks it; what is still that is spawned as raw metal
        ArrayList<ItemStack> drops = mcc$modernDrops(world, x, y, z, meta, fortune, true);
        if (drops == null) drops = mcc$dropsAt(this, world, x, y, z, meta, fortune);
        if (drops == null) return;
        // listed for the game, whose own drops event the listeners hear afterwards
        if (!mcc$isListed(this)) chance = legacyconnector.v1_7_10.net.minecraftforge.event.ForgeEventFactory.fireBlockHarvesting(drops, world, this, x, y, z, meta,
                fortune, chance, false, harvesters.get());
        for (ItemStack stack : drops) {
            if (world.rand.nextFloat() <= chance) dropBlockAsItem(world, x, y, z, stack);
        }
    }

    /**
     * {@code block.getDrops} as a mod's machine asks it (the loader puts this in place of the call, {@code StackCopies}): where the deepslate variant of a
     * mod's ore stands, the ore among the drops is the variant's item. The block's own getDrops builds it from the block it knows, which is the stone ore
     * (#328: a mining machine filled its chest with stone ores).
     */
    public static ArrayList<ItemStack> mcc$dropsAt(Block block, World world, int x, int y, int z, int meta, int fortune) {
        return org.kylebeep.legacyconnector.v1_7_10.bridge.TwinOreItems1710.dropsAt(block.getDrops(world, x, y, z, meta, fortune), world, x, y, z);
    }

    /** The block whose drops the game is asking for a list of, and the list. */
    private record Listing(Block block, java.util.List<ItemStack> drops) {}

    private static final ThreadLocal<Listing> mcc$LISTING = new ThreadLocal<>();

    private java.util.List<ItemStack> mcc$listed() {
        Listing asked = mcc$LISTING.get();
        return asked != null && asked.block == this ? asked.drops : null;
    }

    /** Whether the game is asking this block for the list of its drops, and posts the event for them itself. */
    public static boolean mcc$isListed(Block block) {
        return block != null && block.mcc$listed() != null;
    }

    /**
     * What the block's own {@link #dropBlockAsItemWithChance} drops, as a list: 1.7.10 broke, blew up and lost every block through it, the game now asks
     * for the stacks. What the block's code puts into the world some other way is there already.
     */
    public final java.util.List<ItemStack> mcc$listDrops(World world, int x, int y, int z, int meta, float chance, int fortune) {
        Listing outer = mcc$LISTING.get();
        java.util.List<ItemStack> out = new ArrayList<>();
        mcc$LISTING.set(new Listing(this, out));
        try {
            dropBlockAsItemWithChance(world, x, y, z, meta, chance, fortune);
        } finally {
            if (outer == null) mcc$LISTING.remove();
            else mcc$LISTING.set(outer);
        }
        return out;
    }

    /** Forge: while capturing (see {@link #captureDrops}), drops are collected instead of spawned. */
    protected ThreadLocal<Boolean> captureDrops = ThreadLocal.withInitial(() -> Boolean.FALSE);
    protected ThreadLocal<java.util.List<ItemStack>> capturedDrops = ThreadLocal.withInitial(java.util.ArrayList::new);

    /** Forge: start capturing drops (returns null), or stop and return what was captured. */
    protected java.util.List<ItemStack> captureDrops(boolean start) {
        if (start) {
            captureDrops.set(Boolean.TRUE);
            capturedDrops.get().clear();
            return null;
        }
        captureDrops.set(Boolean.FALSE);
        // Transfer ownership to the caller. A registered block outlives the captured stacks.
        var drops = capturedDrops.get();
        capturedDrops.remove();
        return drops;
    }

    protected void dropBlockAsItem(World world, int x, int y, int z, ItemStack stack) {
        if (world.isRemote || World.mcc$get$restoringBlockSnapshots(world) || stack == null || stack.mcc$count() <= 0) return;
        // 1.7.10 checked doTileDrops here, so mods' own drops (custom explosions, harvest code) obey the rule
        if (world.mcc$levelObject() instanceof net.minecraft.world.level.Level level
                && !level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOBLOCKDROPS)) return;
        if (captureDrops.get()) {
            capturedDrops.get().add(stack);
            return;
        }
        var listed = mcc$listed();
        if (listed != null) {
            listed.add(stack);
            return;
        }
        if (stack.mcc$shownAsOre) stack = ItemStack.mcc$wrap(ItemStack.mcc$dropped(stack));
        float f = 0.7F;
        double dx = world.rand.nextFloat() * f + (1.0F - f) * 0.5D;
        double dy = world.rand.nextFloat() * f + (1.0F - f) * 0.5D;
        double dz = world.rand.nextFloat() * f + (1.0F - f) * 0.5D;
        EntityItem item = new EntityItem(world, x + dx, y + dy, z + dz, stack);
        EntityItem.mcc$set$delayBeforeCanPickup(item, 10);
        world.spawnEntityInWorld(item);
    }

    public void dropXpOnBlockBreak(World world, int x, int y, int z, int amount) {
        world.mcc$dropXp(x, y, z, amount);
    }

    public int getExpDrop(IBlockAccess world, int metadata, int fortune) {
        // a block of the game or of a modern mod that 1.7.10 had no class for (its old ores and the spawner answer in theirs); no position is given
        if (world != null && mcc$plainVanilla() && mcc$vanilla.modern() instanceof net.minecraft.world.level.block.Block newer) {
            return org.kylebeep.legacyconnector.core.NewerExp.of(newer, null, world.mcc$blockGetter(), net.minecraft.core.BlockPos.ZERO);
        }
        return 0;
    }

    /** The metadata {@link #canSilkHarvest()} is asked about, while the long form asks it. */
    private final ThreadLocal<Integer> silk_check_meta = new ThreadLocal<>();

    public boolean canSilkHarvest() {
        Integer meta = silk_check_meta.get();
        return this.renderAsNormalBlock() && !this.hasTileEntity(meta == null ? 0 : meta);
    }

    /** A block that answers {@link #canSilkHarvest()} itself also decides for its tile entity. */
    public boolean canSilkHarvest(World world, EntityPlayer player, int x, int y, int z, int metadata) {
        // a block's own canSilkHarvest() decides alone, tile entity or not
        silk_check_meta.set(metadata);
        try {
            return canSilkHarvest();
        } finally {
            silk_check_meta.remove();
        }
    }

    /** Forge: the player harvesting the block, set around getDrops/harvestBlock. */
    protected ThreadLocal<legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer> harvesters = new ThreadLocal<>();

    protected ItemStack createStackedBlock(int meta) {
        Item item = Item.getItemFromBlock(this);
        if (item == null && mcc$vanilla != null) {
            // the lit forms of the game give the unlit block (BlockRedstoneOre and BlockRedstoneLight)
            if (this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.lit_redstone_ore) return new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.redstone_ore);
            if (this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.lit_redstone_lamp) return new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.redstone_lamp);
        }
        return item == null ? null : new ItemStack(item, 1, item.getHasSubtypes() ? meta : 0);
    }

    public Item getItem(World world, int x, int y, int z) {
        String own = world == null && mcc$row != null && mcc$vanillaShell() ? mcc$row.more().getOrDefault("pick", "=") : null;
        if (own != null) return own.equals("-") ? null : own.equals("=") ? Item.getItemFromBlock(this) : Item.itemRegistry.getObject(own) instanceof Item i ? i : null;
        if (mcc$vanilla != null) {
            ItemStack pick = mcc$vanillaPick(world, x, y, z);
            return pick == null ? null : pick.getItem();
        }
        return Item.getItemFromBlock(this);
    }

    /** 1.5.2 {@code idPicked(world, x, y, z)}: the numeric id of the item middle-click picks. */
    public int idPicked(World world, int x, int y, int z) {
        Item item = getItem(world, x, y, z);
        return item == null ? 0 : Item.getIdFromItem(item);
    }

    public int getDamageValue(World world, int x, int y, int z) {
        if (mcc$vanilla != null) {
            ItemStack pick = mcc$vanillaPick(world, x, y, z);
            if (pick != null) return pick.getItemDamage();
        }
        return damageDropped(world.getBlockMetadata(x, y, z));
    }

    /**
     * Pick stack of a vanilla (or modern-only) block at a position: the modern block's own pick item seen as a legacy stack. A
     * plain vanilla wrapper does not know 1.7.10's per-block item and damage (birch leaves are leaves:2, sugar cane is the reeds
     * item, a flattened wool colour its damage); the modern pick item maps back to exactly that legacy item and damage.
     */
    private ItemStack mcc$vanillaPick(World world, int x, int y, int z) {
        // the level itself only where it may be read: a generator asks for its region, and other threads for the state alone
        net.minecraft.world.level.LevelReader level = world == null ? null : world.mcc$level();
        if (level instanceof net.minecraft.server.level.ServerLevel s && !s.getServer().isSameThread()) level = null;
        var pos = new net.minecraft.core.BlockPos(x, y, z);
        net.minecraft.world.level.block.state.BlockState state = null;
        try {
            if (world != null && world.mcc$level() != null) state = world.mcc$standing(x, y, z);
        } catch (RuntimeException e) {
            state = null;
        }
        int meta = world == null ? 0 : world.getBlockMetadata(x, y, z);
        if (state == null || BlockBridge.legacyBlock(state) != this) {
            state = BlockBridge.toModern(this, meta);
            level = null;
        }
        return mcc$legacyKeyed(BlockBridge.legacyPick(state, level, pos), meta);
    }

    /**
     * A pick that is an item 1.7.10 never had (the all-bark logs, meta 12-15: modern "oak wood") is not what 1.7.10 picked or dropped: the
     * block's plain variant, which is the same item as the metadata without its orientation bits (log:meta&3).
     */
    private ItemStack mcc$legacyKeyed(ItemStack pick, int meta) {
        if (mcc$vanilla == null || mcc$vanilla.legacyId() < 0) return pick;
        if (pick != null && (pick.getItem() == null || pick.getItem().mcc$vanilla == null || pick.getItem().mcc$vanilla.legacyId() >= 0)) return pick;
        for (int mask : new int[] {3, 7}) {
            if ((meta & mask) == meta) continue;
            ItemStack plain = BlockBridge.legacyPick(BlockBridge.toModern(this, meta & mask), null, new net.minecraft.core.BlockPos(0, 0, 0));
            if (plain != null && plain.getItem() != null && (plain.getItem().mcc$vanilla == null || plain.getItem().mcc$vanilla.legacyId() >= 0)) return plain;
        }
        return pick;
    }

    public float mcc$hardness() {
        return blockHardness;
    }

    public ItemStack mcc$createStackedBlock(int meta) {
        return createStackedBlock(meta);
    }

    @Override
    public String toString() {
        return "LegacyBlock{" + unlocalizedName + "}";
    }

    // ------------------------------------------------------------------ sounds

    public static class SoundType {
        public final String soundName;
        public final float volume;
        public final float frequency;

        public SoundType(String name, float volume, float frequency) {
            this.soundName = name;
            this.volume = volume;
            this.frequency = frequency;
        }

        public float getVolume() {
            return volume;
        }

        public float getPitch() {
            return frequency;
        }

        public String getBreakSound() {
            return "dig." + soundName;
        }

        public String getStepResourcePath() {
            return "step." + soundName;
        }

        public String getPlaceSound() {
            return getBreakSound();
        }
    }

    /**
     * Forge: may ore generation targeting {@code target} replace this block? Generation that targets stone also
     * replaces the modern stone variants (granite, deepslate, tuff, ...) that took its place underground.
     */
    public boolean isReplaceableOreGen(World world, int x, int y, int z, Block target) {
        if (this == target) return true;
        if (target == legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone && mcc$modern != null) {
            var state = mcc$modern.defaultBlockState();
            return state.is(net.minecraft.tags.BlockTags.STONE_ORE_REPLACEABLES) || state.is(net.minecraft.tags.BlockTags.DEEPSLATE_ORE_REPLACEABLES);
        }
        return false;
    }

    public boolean addHitEffects(legacyconnector.v1_7_10.net.minecraft.world.World world, legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition target,
            legacyconnector.v1_7_10.net.minecraft.client.particle.EffectRenderer effects) {
        return addBlockHitEffects(world, target, effects);
    }

    /** Forge 1.6.4's name of {@link #addHitEffects}: 1.6.4 blocks override this one, and the game's call reaches it. */
    public boolean addBlockHitEffects(legacyconnector.v1_7_10.net.minecraft.world.World world, legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition target,
            legacyconnector.v1_7_10.net.minecraft.client.particle.EffectRenderer effects) {
        return false;
    }

    public boolean isFlowerPot() {
        return false;
    }

    // Members125 batch 1

    /** 1.2.5 {@code Block.getMiningTime()} (Feather name; the hardness of the block, what {@code getHardness} returned). */
    public float mcc125$getMiningTime() {
        return this.blockHardness;
    }

    /** 1.2.5 {@code Block.getBlockTexture(world, x, y, z, side)}: the sprite index of a side at a position (default: the side's texture for the block's metadata). */
    public int getBlockTexture(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int side) {
        return getBlockTextureFromSideAndMetadata(side, world.getBlockMetadata(x, y, z));
    }

    // Members125 round 2

    /**
     * Forge 3.x {@code Block.blockStrength(player, metadata)}: how much of the block the player breaks per tick (the 1.2.x digging formula: hardness by metadata, 1/100 without the
     * right tool, else the tool speed over 30). The game's own {@link #getPlayerRelativeBlockHardness} asks {@link #getBlockHardness}, which asks the mod's {@link #getHardness}.
     */
    public float blockStrength(EntityPlayer player, int metadata) {
        float hardness = getHardness(metadata);
        if (hardness < 0.0F) return 0.0F;
        if (!canHarvestBlock(player, metadata)) return 1.0F / hardness / 100.0F;
        return player.mcc$breakSpeed(this, metadata) / hardness / 30.0F;
    }

    /** Forge 3.x {@code Block.blockStrength(world, player, x, y, z)}: the same by the block's metadata and hardness at a position. */
    public float blockStrength(World world, EntityPlayer player, int x, int y, int z) {
        int metadata = world.getBlockMetadata(x, y, z);
        float hardness = getBlockHardness(world, x, y, z);
        if (hardness < 0.0F) return 0.0F;
        if (!canHarvestBlock(player, metadata)) return 1.0F / hardness / 100.0F;
        return player.mcc$breakSpeed(this, metadata) / hardness / 30.0F;
    }

    /**
     * 1.2.x {@code Block.requiresSelfNotify[blockId]}: blocks that wanted their neighbours told when only their metadata changed. Since 1.3 every metadata change with the notify flag does
     * that, so the table only has to exist for the mods that set it (nothing reads it).
     */
    public static boolean[] requiresSelfNotify = new boolean[4096];
}
