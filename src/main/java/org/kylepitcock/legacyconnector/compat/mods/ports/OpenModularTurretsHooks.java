package org.kylepitcock.legacyconnector.compat.mods.ports;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.cofh.api.energy.IEnergyHandler;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiTextField;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;

/** MOD-SPECIFIC: runtime side of the OpenModularTurrets fixes ({@code loader/.../compat/ports/OpenModularTurretsFixes}). */
public final class OpenModularTurretsHooks {
    private static final Map<Object, Volley> VOLLEYS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Set<Object> POTATO_SHOTS = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final ConcurrentHashMap<String, Method> STATICS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, Method> RENDER = new ConcurrentHashMap<>();

    private OpenModularTurretsHooks() {}

    /** The ammo a turret drew for one volley, fired in order. */
    private static final class Volley {
        final List<ItemStack> drawn = new ArrayList<>(4);
        int fired;
    }

    // ------------------------------------------------------------------ concealment

    /** TurretHead.concealmentChecks: the shared block bounds stay as they are (each head's box comes from {@link #headBounds}). */
    public static void dropSharedBounds(Object block, float x1, float y1, float z1, float x2, float y2, float z2) {}

    /** BlockAbstractTurretHead.setBlockBoundsBasedOnState: no box while this head is concealed, the head's usual box otherwise. */
    public static void headBounds(Object self, IBlockAccess world, int x, int y, int z) {
        Block block = (Block) self;
        if (concealed(world == null ? null : world.getTileEntity(x, y, z))) block.setBlockBounds(0, 0, 0, 0, 0, 0);
        else block.setBlockBounds(0.2F, 0.0F, 0.2F, 0.8F, 1.0F, 0.8F);
    }

    private static boolean concealed(Object tile) {
        if (tile == null) return false;
        try {
            return Reflect.field(tile.getClass(), "shouldConceal").getBoolean(tile);
        } catch (IllegalAccessException | IllegalStateException e) {
            return false;
        }
    }

    /** The grenade launcher's renderer: draws only while the head is not concealed, like every other head's renderer. */
    public static void renderUnlessConcealed(Object renderer, TileEntity tile, double x, double y, double z, float partial) {
        if (concealed(tile)) return;
        Method m = RENDER.computeIfAbsent(renderer.getClass(), cls -> {
            try {
                Method found = cls.getDeclaredMethod("omt$renderTileEntityAt", TileEntity.class, double.class, double.class, double.class, float.class);
                found.setAccessible(true);
                return found;
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException(e);
            }
        });
        invoke(m, renderer, tile, x, y, z, partial);
    }

    // ------------------------------------------------------------------ scattershot

    /** TurretHead.updateEntity, at requiresAmmo(): a new volley. */
    public static boolean beginVolley(boolean requiresAmmo, Object head) {
        VOLLEYS.remove(head);
        return requiresAmmo;
    }

    /** One ammo draw of the volley. */
    public static ItemStack drawn(ItemStack stack, Object head) {
        if (stack != null) VOLLEYS.computeIfAbsent(head, h -> new Volley()).drawn.add(stack);
        return stack;
    }

    /** The volley fires when anything was drawn (it gave up when only the last draw failed). */
    public static ItemStack anyDrawn(ItemStack last, Object head) {
        if (last != null) return last;
        Volley v = VOLLEYS.get(head);
        return v == null || v.drawn.isEmpty() ? null : v.drawn.get(0);
    }

    /** The fire loop's last index: one shot per item drawn (the upgrade count when nothing was drawn: turrets without ammo). */
    public static int volleyBound(int upgrades, Object head) {
        Volley v = VOLLEYS.get(head);
        return v == null || v.drawn.isEmpty() ? upgrades : v.drawn.size() - 1;
    }

    /** The ammo of the next shot of the volley. */
    public static ItemStack nextAmmo(ItemStack last, Object head) {
        Volley v = VOLLEYS.get(head);
        if (v == null || v.fired >= v.drawn.size()) return last;
        return v.drawn.get(v.fired++); // the volley stays until the next one: the loop's bound still reads it
    }

    // ------------------------------------------------------------------ hits, power, particles

    /** Rocket, general branch: players are handled by the player branch (which spares trusted players and the owner). */
    public static boolean rocketHit(Entity target, DamageSource source, float damage) {
        if (target instanceof EntityPlayer) return false;
        return target.attackEntityFrom(source, damage);
    }

    /** Redstone reactor: draws a redstone block from the base only when its 9x power fits. */
    public static ItemStack reactorFromBase(Object base, ItemStack wanted) {
        if (!reactorRoom(base)) return null;
        return (ItemStack) callStatic(base.getClass().getClassLoader(), "openmodularturrets.util.TurretHeadUtil", "useSpecificItemStackBlockFromBase",
                new Class<?>[] {turretBase(base), ItemStack.class}, base, wanted);
    }

    /** Redstone reactor: draws a redstone block from the inventory expanders only when its 9x power fits. */
    public static ItemStack reactorFromExpanders(World world, ItemStack wanted, Object base) {
        if (!reactorRoom(base)) return null;
        return (ItemStack) callStatic(base.getClass().getClassLoader(), "openmodularturrets.util.TurretHeadUtil", "getSpecificItemFromInvExpanders",
                new Class<?>[] {World.class, ItemStack.class, turretBase(base)}, world, wanted, base);
    }

    private static boolean reactorRoom(Object base) {
        if (!(base instanceof IEnergyHandler energy)) return true;
        int gen = ((Number) callStatic(base.getClass().getClassLoader(), "openmodularturrets.handler.ConfigHandler", "getRedstoneReactorAddonGen",
                new Class<?>[0])).intValue();
        return gen * 9 <= energy.getMaxEnergyStored(ForgeDirection.UNKNOWN) - energy.getEnergyStored(ForgeDirection.UNKNOWN);
    }

    private static Class<?> turretBase(Object base) {
        for (Class<?> c = base.getClass(); c != null; c = c.getSuperclass()) {
            if (c.getName().equals("openmodularturrets.tileentity.turretbase.TurretBase")) return c;
        }
        throw new IllegalStateException("not a turret base: " + base.getClass().getName());
    }

    /** LaserRenderer: the dust at the bolt's world position (it was given the render offset from the camera). */
    public static void laserDust(World world, String name, double rx, double ry, double rz, double vx, double vy, double vz, Object bolt) {
        if (world == null || !(bolt instanceof Entity e)) return;
        world.spawnParticle(name, Entity.mcc$get$posX(e), Entity.mcc$get$posY(e), Entity.mcc$get$posZ(e), vx, vy, vz);
    }

    /** Teleporter turret: the portal burst the block's randomDisplayTick drew, sent from the server to the players around. */
    public static void teleportBurst(Object block, int flag, Object tile) {
        if (!(tile instanceof TileEntity te)) return;
        World world = te.getWorldObj();
        if (world == null || world.isRemote || !(world.mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel level)) return;
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.PORTAL, te.xCoord + 0.5, te.yCoord + 0.5, te.zCoord + 0.5, 26, 1.0, 1.0, 1.0, 0.1);
    }

    // ------------------------------------------------------------------ owner, tint, recipes, GUI

    /** /omtchangeowner: the owner is the player's UUID (when the server knows the name) and the name is kept as the owner name. */
    public static void changeOwner(Object base, String name) {
        String owner = name;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null && server.getProfileCache() != null) {
            var profile = server.getProfileCache().get(name);
            if (profile.isPresent()) owner = profile.get().getId().toString();
        }
        Reflect.call(base, "setOwner", String.class, owner);
        Reflect.call(base, "setOwnerName", String.class, name);
    }

    /** Camouflaged turret base: the camouflage block's colour (grass and leaves are tinted). */
    public static int camoTint(Object self, IBlockAccess world, int x, int y, int z) {
        TileEntity te = world == null ? null : world.getTileEntity(x, y, z);
        if (te == null) return 0xFFFFFF;
        Object camo;
        try {
            camo = Reflect.get(te, "camoStack");
        } catch (IllegalStateException e) {
            return 0xFFFFFF;
        }
        if (!(camo instanceof ItemStack stack) || stack.getItem() == null) return 0xFFFFFF;
        Block block = Block.getBlockFromItem(stack.getItem());
        if (block == null || block == self || !block.renderAsNormalBlock()) return 0xFFFFFF;
        return block.colorMultiplier(world, x, y, z);
    }

    /** RecipeHandler: the private computer-integration option of ConfigHandler. */
    public static boolean computerIntegration(Class<?> configHandler) {
        try {
            return Reflect.field(configHandler, "shouldDoComputerIntegration").getBoolean(null);
        } catch (IllegalAccessException | IllegalStateException e) {
            return false;
        }
    }

    /** ConfigureGui.keyTyped: Escape is not typed into the name field; it closes the screen. */
    public static boolean typingInto(GuiTextField field, int key) {
        return field.isFocused() && key != 1;
    }

    // ------------------------------------------------------------------ potato cannon

    public static void markPotato(Object shot) {
        if (shot != null) POTATO_SHOTS.add(shot);
    }

    /** DisposableTurretProjectile.onImpact: a potato cannon's shot uses the potato cannon's damage. */
    public static int shotDamage(int disposable, Object shot) {
        if (!POTATO_SHOTS.contains(shot)) return disposable;
        Object setting = callStatic(shot.getClass().getClassLoader(), "openmodularturrets.handler.ConfigHandler", "getPotatoCannonTurretSettings", new Class<?>[0]);
        if (setting == null) return disposable;
        try {
            Method m = setting.getClass().getMethod("getDamage");
            return ((Number) m.invoke(setting)).intValue();
        } catch (ReflectiveOperationException e) {
            return disposable;
        }
    }

    // ------------------------------------------------------------------ helpers

    private static Object callStatic(ClassLoader loader, String cls, String name, Class<?>[] params, Object... args) {
        Method m = STATICS.computeIfAbsent(cls + '#' + name + java.util.Arrays.toString(params), k -> {
            try {
                Method found = Class.forName(cls, false, loader).getDeclaredMethod(name, params);
                found.setAccessible(true);
                return found;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        return invoke(m, null, args);
    }

    private static Object invoke(Method m, Object self, Object... args) {
        try {
            return m.invoke(self, args);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error r) throw r;
            throw new IllegalStateException(e.getCause());
        }
    }
}
