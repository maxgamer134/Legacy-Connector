package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.io.IOException;
import java.util.function.Consumer;
import legacyconnector.v1_6_4.cpw.mods.fml.common.ICraftingHandler;
import legacyconnector.v1_6_4.cpw.mods.fml.common.IDispenserHandler;
import legacyconnector.v1_6_4.net.minecraft.src.BaseMod;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import org.kylebeep.legacyconnector.util.Declared;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The hooks of a {@code BaseMod} that ModLoader called from the patched game: an item picked up, taken from a crafting grid, taken from a furnace, thrown by
 * a dispenser. FML 1.3 and later registered the same four for every ModLoader mod.
 */
public final class ModLoaderCallbacks {
    private ModLoaderCallbacks() {}

    /** The hooks {@code mod} overrides, on the layer's events. */
    public static void register(BaseMod mod) {
        Class<?> type = mod.getClass();
        boolean crafting = overrides(type, "takenFromCrafting", EntityPlayer.class, ItemStack.class, IInventory.class);
        boolean furnace = overrides(type, "takenFromFurnace", EntityPlayer.class, ItemStack.class);
        if (crafting || furnace) {
            Crafting164.registerCraftingHandler(new ICraftingHandler() {
                @Override
                public void onCrafting(EntityPlayer player, ItemStack item, IInventory craftMatrix) {
                    if (crafting && runs(mod, player)) mod.takenFromCrafting(player, item, craftMatrix);
                }

                @Override
                public void onSmelting(EntityPlayer player, ItemStack item) {
                    if (furnace && runs(mod, player)) mod.takenFromFurnace(player, item);
                }
            });
        }
        if (overrides(type, "onItemPickup", EntityPlayer.class, ItemStack.class)) {
            boolean clientOnly = Mc125Host.singleWorld(mod) && ignoresArguments(type, "onItemPickup", EntityPlayer.class, ItemStack.class);
            Crafting164.registerPickupHandler((item, player) -> {
                if (clientOnly) onClient(player, p -> mod.onItemPickup(p, item.getEntityItem()));
                else mod.onItemPickup(player, item.getEntityItem());
            });
        }
        if (overrides(type, "dispenseEntity", legacyconnector.v1_7_10.net.minecraft.world.World.class, double.class, double.class, double.class, int.class, int.class,
                ItemStack.class)) {
            Dispense164.register((IDispenserHandler) (x, y, z, xVel, zVel, world, item, random, entX, entY, entZ) -> {
                // ModLoader handed out the one item it had taken from the slot; true: the mod has thrown it
                ItemStack one = item.copy();
                one.mcc$setCount(1);
                return mod.dispenseEntity(world, entX, entY, entZ, xVel, zVel, one) ? 1 : -1;
            });
        }
    }

    /** Taking a crafted stack runs on the client and on the server; a mod of the one-world versions hears of it once, from the server. */
    private static boolean runs(BaseMod mod, EntityPlayer player) {
        return !Mc125Host.singleWorld(mod) || player == null || player.mcc$entity == null || !player.mcc$entity.level().isClientSide();
    }

    static boolean overrides(Class<?> type, String name, Class<?>... params) {
        try {
            return Declared.publicMethod(type, name, params).getDeclaringClass() != BaseMod.class;
        } catch (NoSuchMethodException | LinkageError e) {
            return false;
        }
    }

    /**
     * Whether the callback never looks at its arguments. In the one world of 1.2.5's single player such a callback works on the game's own player (Inventory
     * Tweaks sorts what came in through {@code Minecraft.thePlayer}), so it belongs on the client; one that uses its player or stack belongs to the server's.
     */
    static boolean ignoresArguments(Class<?> type, String name, Class<?>... params) {
        try {
            var method = Declared.publicMethod(type, name, params);
            Class<?> owner = method.getDeclaringClass();
            try (var in = owner.getResourceAsStream("/" + owner.getName().replace('.', '/') + ".class")) {
                if (in == null) return false;
                var node = new ClassNode();
                new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                String desc = Type.getMethodDescriptor(method);
                for (var m : node.methods) {
                    if (!m.name.equals(name) || !m.desc.equals(desc) || (m.access & Opcodes.ACC_STATIC) != 0) continue;
                    int end = 1;
                    for (Type t : Type.getArgumentTypes(desc)) end += t.getSize();
                    for (var insn : m.instructions) {
                        int local = insn instanceof VarInsnNode v ? v.var : insn instanceof IincInsnNode i ? i.var : 0;
                        if (local > 0 && local < end) return false;
                    }
                    return true;
                }
            }
        } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError e) {
            // unknown: the server's player, as for any other mod
        }
        return false;
    }

    /** Runs {@code call} in the client game of the player who owns this integrated server; other players' pickups are nothing the client's mods saw. */
    private static void onClient(EntityPlayer player, Consumer<EntityPlayer> call) {
        if (!(player.mcc$entity instanceof ServerPlayer server) || server.server.isDedicatedServer()
                || !server.server.isSingleplayerOwner(server.getGameProfile())) return;
        ClientPickups.later(call);
    }

    /** Client-only part, in its own class so a server never loads the client types. */
    private static final class ClientPickups {
        /** Ticks until the picked-up stack has reached the client's inventory. */
        private static final int DELAY = 3;

        static void later(Consumer<EntityPlayer> call) {
            var game = net.minecraft.client.Minecraft.getInstance();
            game.execute(() -> {
                int[] left = {DELAY};
                var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
                bus.register(new Object() {
                    @net.neoforged.bus.api.SubscribeEvent
                    public void onTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post e) {
                        if (--left[0] > 0) return;
                        bus.unregister(this);
                        if (game.player != null
                                && org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(game.player) instanceof EntityPlayer own) {
                            Crafting164.guard("onItemPickup", () -> call.accept(own));
                        }
                    }
                });
            });
        }
    }
}
