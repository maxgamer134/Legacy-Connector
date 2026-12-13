package org.kylepitcock.legacyconnector.compat.mods.ports;

import java.lang.reflect.Field;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityEnderman;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityTameable;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.potion.Potion;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.EntityDamageSourceIndirect;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.EnchantingTableBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.PotionBridge;

/** MOD-SPECIFIC: runtime side of the Shadow World fixes ({@code loader/.../compat/ports/ShadowWorldFixes}). */
public final class ShadowWorldHooks {
    /** The freeze potion's liquid colour, which the mod's renderer compares with the potion colour of a creature. */
    private static final int FREEZE_COLOR = 7842303;
    private static volatile EntityDataAccessor<List<ParticleOptions>> effectParticles;
    private static volatile boolean particlesLooked;
    /** The {@link PortFx} key of the mod's client effects. */
    static final String FX_KEY = "shadowworld";
    private static final String EFFECT_HANDLER = "jajo_11.ShadowWorld.Handlers.EffectHandler";
    private static volatile java.lang.reflect.Method spawnFx;
    private static volatile boolean spawnFxLooked;

    private ShadowWorldHooks() {}

    /** Desk: the 18-slot drawer drops too (breakBlock dropped everything else). */
    public static void dropDrawer(World world, int x, int y, int z, Object tile) {
        if (world == null || world.isRemote || !(tile instanceof IInventory inv)) return;
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack == null || ItemStack.mcc$get$stackSize(stack) <= 0) continue;
            inv.setInventorySlotContents(i, null);
            double dx = world.rand.nextFloat() * 0.7 + 0.15, dy = world.rand.nextFloat() * 0.7 + 0.15, dz = world.rand.nextFloat() * 0.7 + 0.15;
            EntityItem item = new EntityItem(world, x + dx, y + dy, z + dz, stack);
            EntityItem.mcc$set$delayBeforeCanPickup(item, 10);
            world.spawnEntityInWorld(item);
        }
    }

    /**
     * Gamandium rune: it takes up to 1 off the table's power, but never more than its share of the other shelves' power (a negative total
     * crashed the cost roll). Shelf rules are the table's own (BOOKSHELF_OFFSETS, a power transmitter in between).
     */
    public static float gamandiumBonus(World world, int x, int y, int z) {
        LevelAccessor level = world == null ? null : world.mcc$level();
        if (level == null) return 0.0F;
        BlockPos rune = new BlockPos(x, y, z);
        net.minecraft.world.level.block.Block runeBlock = level.getBlockState(rune).getBlock();
        for (BlockPos offset : EnchantingTableBlock.BOOKSHELF_OFFSETS) {
            BlockPos table = rune.subtract(offset);
            if (!(level.getBlockState(table).getBlock() instanceof EnchantingTableBlock) || !transmits(level, table, offset)) continue;
            float positive = 0.0F;
            int runes = 0;
            for (BlockPos other : EnchantingTableBlock.BOOKSHELF_OFFSETS) {
                if (!transmits(level, table, other)) continue;
                BlockPos at = table.offset(other);
                BlockState state = level.getBlockState(at);
                if (state.getBlock() == runeBlock) {
                    runes++;
                } else if (!state.isAir()) {
                    float bonus = state.getEnchantPowerBonus(level, at);
                    if (bonus > 0) positive += bonus;
                }
            }
            return runes == 0 ? -1.0F : -Math.min(1.0F, positive / runes);
        }
        return -1.0F;
    }

    private static boolean transmits(LevelAccessor level, BlockPos table, BlockPos offset) {
        return level.getBlockState(table.offset(offset.getX() / 2, offset.getY(), offset.getZ() / 2)).is(BlockTags.ENCHANTMENT_POWER_TRANSMITTER);
    }

    /** Shadow bush: the berry goes to the inventory on the server only (the client got a ghost berry). */
    public static boolean serverAdd(InventoryPlayer inventory, ItemStack stack, World world) {
        return world != null && !world.isRemote && inventory.addItemStackToInventory(stack);
    }

    /** Weather toggler: its message is sent once, from the server. */
    public static void serverChat(EntityPlayer player, IChatComponent message) {
        World world = player == null ? null : player.mcc$world();
        if (world != null && !world.isRemote) player.addChatMessage(message);
    }

    /** Eye: no drop when a creative player breaks it. */
    public static void eyeDrop(Block block, World world, int x, int y, int z, int meta, int fortune, EntityPlayer player) {
        if (player != null && PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities)) return;
        block.dropBlockAsItem(world, x, y, z, meta, fortune);
    }

    /** Travelling dwarf menus stay open only while the dwarf lives and is within 8 blocks. */
    public static boolean nearDwarf(Object dwarf, EntityPlayer player) {
        if (!(dwarf instanceof EntityLivingBase living) || player == null || !living.isEntityAlive()) return false;
        double dx = living.mcc$x() - player.mcc$x(), dy = living.mcc$y() - player.mcc$y(), dz = living.mcc$z() - player.mcc$z();
        return dx * dx + dy * dy + dz * dz < 64.0;
    }

    /** Twin Daggers: the recipe needs exactly one Soul Dagger (the original test was "none"). */
    public static boolean notExactlyOne(java.util.ArrayList<?> daggers) {
        return daggers.size() != 1;
    }

    /** Light in a Jar: the jar draws the Light textures that exist (Light1 to Light4), as the flying Light does. */
    public static int lightSkin(int color) {
        return color >= 2 && color <= 4 ? color : 1;
    }

    /** Light in a Jar: a freed Light gets a real skin (0 to 7); a jar set without an item held the eye colour. */
    public static int freedSkin(int skin) {
        return skin >= 0 && skin <= 7 ? skin : 0;
    }

    /** Falling Angel Portal: it lands only on a replaceable block; otherwise it drops as an item (it overwrote the block). */
    public static boolean placeOrDrop(World world, int x, int y, int z, Block block, int meta, int flags, Object falling) {
        Block there = world.getBlock(x, y, z);
        if (there == null || there.isReplaceable(world, x, y, z)) return world.setBlock(x, y, z, block, meta, flags);
        if (falling instanceof Entity e && !world.isRemote) e.entityDropItem(new ItemStack(block, 1, block.damageDropped(meta)), 0.0F);
        return false;
    }

    /** Blazure: it destroys only breakable blocks (bedrock, portal frames and command blocks have a negative hardness). */
    public static boolean blazureDestroys(Block block, Object world, int x, int y, int z, Entity entity) {
        return block.mcc$hardness() >= 0.0F && block.canEntityDestroy((legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess) world, x, y, z, entity);
    }

    /** Blazure: a picked-up item stays when only part of it fit. */
    public static void pickedUp(EntityItem item) {
        ItemStack stack = item.getEntityItem();
        if (stack != null && ItemStack.mcc$get$stackSize(stack) > 0) item.setEntityItemStack(stack);
        else item.setDead();
    }

    /** Blazure's summoned skeleton: its target is the Blazure's target when that is a living creature, else whoever hurt the Blazure. */
    public static EntityLivingBase livingTarget(Entity target, Object self) {
        if (target instanceof EntityLivingBase living) return living;
        return self instanceof EntityLivingBase blazure ? blazure.getAITarget() : null;
    }

    /** An int tag, or {@code fallback} when the tag lacks the key (a summoned entity). */
    public static int intOr(NBTTagCompound tag, String key, int fallback) {
        return tag != null && tag.hasKey(key) ? tag.getInteger(key) : fallback;
    }

    /** Crossbow bolt: an arrow hit caused by its shooter (it was DamageSource.generic: no retaliation, kill credit or drops). */
    public static DamageSource boltSource(Entity bolt, Entity shooter) {
        return new EntityDamageSourceIndirect("arrow", bolt, shooter == null ? bolt : shooter).setProjectile();
    }

    /** Crossbow bolt: a burning bolt sets its target alight, as EntityArrow does. */
    public static boolean boltHit(Entity target, DamageSource source, float damage, Object bolt) {
        if (bolt instanceof Entity b && b.isBurning() && !(target instanceof EntityEnderman)) target.setFire(5);
        return target.attackEntityFrom(source, damage);
    }

    /** Cookie Pet: the owner toggles sitting unless holding a Golden Cookie, which feeds the pet instead. */
    public static boolean ownerToggles(EntityTameable pet, EntityLivingBase player, Item goldenCookie) {
        if (!pet.func_152114_e(player)) return false;
        ItemStack held = player.getHeldItem();
        return held == null || goldenCookie == null || held.getItem() != goldenCookie;
    }

    /** Shadow Bucket: the filled bucket goes to the inventory or is dropped like a vanilla bucket (the fluid was lost). */
    public static boolean giveOrDrop(InventoryPlayer inventory, ItemStack filled) {
        if (!inventory.addItemStackToInventory(filled) && inventory.player != null) inventory.player.dropPlayerItemWithRandomChoice(filled, false);
        return true;
    }

    /** Shadow hoes: vanilla grass and dirt count as soil too. */
    public static Block matchSoil(Block shadowGrass, Block found) {
        return found == Blocks.grass || found == Blocks.dirt ? found : shadowGrass;
    }

    /** Shadow hoes: vanilla soil becomes farmland, Shadow soil Shadowfield. */
    public static Block tilledFor(Block shadowfield, Block found) {
        return found == Blocks.grass || found == Blocks.dirt ? Blocks.farmland : shadowfield;
    }

    /** Diary on death: it is kept in the inventory (for onPlayerClone) and taken out of the drops (each death duplicated it). */
    public static boolean keepDiary(InventoryPlayer inventory, ItemStack diary, Object drop) {
        if (diary == null) return false;
        boolean kept = inventory.addItemStackToInventory(diary.copy());
        if (kept && drop instanceof EntityItem item && item.mcc$entity() instanceof net.minecraft.world.entity.item.ItemEntity entity) {
            entity.setItem(net.minecraft.world.item.ItemStack.EMPTY);
        }
        return kept;
    }

    /**
     * Respawn over a quicksilver sea: the scan goes down through air and treats the quicksilver surface (air above) like air, so the
     * mod's quicksilver check below it runs; any other block ends the scan.
     */
    public static Block respawnScan(World world, int x, int y, int z, Block quicksilver) {
        Block block = world.getBlock(x, y, z);
        if (block == Blocks.air) return Blocks.air;
        if (block == quicksilver && world.isAirBlock(x, y + 1, z)) return Blocks.air;
        return block;
    }

    /** Shadow and Cookie saplings: the bone meal that grew the tree is used up (the event was never marked handled). */
    public static void allow(Object event) {
        if (event instanceof Event e) e.setResult(Event.Result.ALLOW);
    }

    /** Frozen creatures: the potion colour the ice check reads, from the creature's effects (freeze among others counts too). */
    public static int iceColor(Object living) {
        if (!(living instanceof Entity e) || !(e.mcc$entity() instanceof LivingEntity l)) return 0;
        Potion freeze = null;
        for (Potion p : Potion.potionTypes) {
            if (p != null && p.getLiquidColor() == FREEZE_COLOR) {
                freeze = p;
                break;
            }
        }
        if (freeze == null) return 0;
        Holder<MobEffect> effect = PotionBridge.effectOrNull(freeze.id);
        if (effect == null) return 0;
        if (l.hasEffect(effect)) return FREEZE_COLOR;
        EntityDataAccessor<List<ParticleOptions>> accessor = particlesAccessor();
        if (accessor == null) return 0;
        int rgb = effect.value().getColor() & 0xFFFFFF;
        for (ParticleOptions p : l.getEntityData().get(accessor)) {
            if (p instanceof ColorParticleOption c && rgbOf(c) == rgb) return FREEZE_COLOR;
        }
        return 0;
    }

    private static int rgbOf(ColorParticleOption c) {
        int r = Math.round(c.getRed() * 255.0F), g = Math.round(c.getGreen() * 255.0F), b = Math.round(c.getBlue() * 255.0F);
        return r << 16 | g << 8 | b;
    }

    @SuppressWarnings("unchecked")
    private static EntityDataAccessor<List<ParticleOptions>> particlesAccessor() {
        if (!particlesLooked) {
            try {
                Field f = LivingEntity.class.getDeclaredField("DATA_EFFECT_PARTICLES");
                f.setAccessible(true);
                effectParticles = (EntityDataAccessor<List<ParticleOptions>>) f.get(null);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                effectParticles = null;
            }
            particlesLooked = true;
        }
        return effectParticles;
    }

    /** Frozen creatures: half the ice box (its pixel size as the mod computes it) so the box is centred on the creature. */
    public static float iceHalf(float width) {
        return -((int) (width * 2.0F * 17.5F)) / 32.0F;
    }

    /**
     * Flying Pig under a rider: it flies forward only while the rider holds forward (1.7.10 added a constant push and took the absolute
     * input, so it always flew forward). With no forward input it keeps the level-flight vertical damping and sinks slowly; strafing is
     * left to the caller. Otherwise 1.7.10's formula: pitch sets the climb, the climb speed adds to the push. Returns the forward input.
     */
    public static float pigRidden(Object pig, EntityLivingBase rider) {
        if (!(pig instanceof Entity p) || rider == null) return 0.0F;
        double motionY = Entity.mcc$get$motionY(p);
        float forward = EntityLivingBase.mcc$get$moveForward(rider);
        if (!(forward > 0.0F)) {
            Entity.mcc$set$motionY(p, motionY * 0.5890000000043603 - 0.01F);
            return 0.0F;
        }
        float push = forward * 5.0F;
        float pitch = Entity.mcc$get$rotationPitch(rider);
        double climb = pitch > 20.0F || pitch < -20.0F ? pitch * -0.00154505806 * push : motionY * 0.5890000000043603;
        push = (float) (push + Math.abs(climb) * 100000.0);
        Entity.mcc$set$motionY(p, climb - 0.01F);
        return (float) (push + 0.52583);
    }

    /**
     * Chair: the box searched for the chair's seat entity. Clicking the back (a block with a zero box) searched an empty box, so it never
     * seated anyone; it gets the seat's cell. A click on the seat keeps the seat's own box.
     */
    public static AxisAlignedBB chairSeatBox(Block self, World world, int x, int y, int z) {
        AxisAlignedBB box = self.getCollisionBoundingBoxFromPool(world, x, y, z);
        if (box != null && box.maxX > box.minX && box.maxY > box.minY && box.maxZ > box.minZ) return box;
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1);
    }

    /**
     * The mod's own client particle ({@code EffectHandler.spawnParticle}) asked for by server code (the Shadow Wolf King's howl, a renamed
     * Soul): sent to the players nearby through {@link PortFx}. On the client it is spawned at once, as before. {@code context} is the
     * calling entity or world.
     */
    public static Object shadowFx(String name, double x, double y, double z, double vx, double vy, double vz, Object context) {
        World world = context instanceof World w ? w : context instanceof Entity e ? e.mcc$world() : null;
        if (world == null || name == null) return null;
        if (world.isRemote) {
            clientFx(name, x, y, z, vx, vy, vz);
        } else if (world.mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel level) {
            PortFx.send(level, FX_KEY, name, x, y, z, vx, vy, vz);
        }
        return null;
    }

    /** Client thread: the mod's EffectHandler spawns the particle (its own distance and particle-setting rules apply). */
    static void clientFx(String name, double x, double y, double z, double vx, double vy, double vz) {
        java.lang.reflect.Method m = effectHandler();
        if (m == null) return;
        try {
            m.invoke(null, name, x, y, z, vx, vy, vz);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error r) throw r;
            throw new IllegalStateException(e.getCause());
        }
    }

    private static java.lang.reflect.Method effectHandler() {
        if (!spawnFxLooked) {
            synchronized (ShadowWorldHooks.class) {
                if (!spawnFxLooked) {
                    for (ClassLoader loader : new ClassLoader[] {ShadowWorldHooks.class.getClassLoader(), Thread.currentThread().getContextClassLoader()}) {
                        if (loader == null) continue;
                        try {
                            Class<?> cls = Class.forName(EFFECT_HANDLER, true, loader);
                            for (java.lang.reflect.Method m : cls.getDeclaredMethods()) {
                                Class<?>[] p = m.getParameterTypes();
                                if (m.getName().equals("spawnParticle") && java.lang.reflect.Modifier.isStatic(m.getModifiers()) && p.length == 7
                                        && p[0] == String.class && p[1] == double.class && p[6] == double.class) {
                                    m.setAccessible(true);
                                    spawnFx = m;
                                }
                            }
                            if (spawnFx != null) break;
                        } catch (ClassNotFoundException | LinkageError e) {
                            // not on this loader
                        }
                    }
                    spawnFxLooked = true;
                }
            }
        }
        return spawnFx;
    }

    /**
     * Material tags: the ores, gems, the Gamandium ingot and the storage blocks go into the ore dictionary (1.7.10 never registered them),
     * which gives them their {@code c:} item and block tags. Called at the start of the mod's init, after preInit made them.
     */
    public static void ore(String name, Object content) {
        if (content instanceof Block b) OreDictionary.registerOre(name, b);
        else if (content instanceof Item i) OreDictionary.registerOre(name, i);
    }
}
