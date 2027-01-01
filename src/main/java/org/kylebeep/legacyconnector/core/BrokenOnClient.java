package org.kylebeep.legacyconnector.core;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * An item that a legacy mod's code breaks on the client. Legacy versions damaged the held item on both sides, and each side did its part of
 * {@code renderBrokenItemStack}. Today the server tells every client that the item in a slot broke, and the client plays the sound and throws the particles
 * of what that slot still holds: nothing, when the legacy code has already emptied the hand there. So the client's player hears and sees it at once, and the
 * server's message about the same break is passed over, whatever the hand holds by then.
 */
public final class BrokenOnClient {
    /** The client's level: it keeps the breaks already shown, and knows the number of the player's action that is being carried out. */
    public interface OfLevel {
        BrokenOnClient legacyconnector$broken();

        int legacyconnector$action();
    }

    /** The hands whose break was shown, each with the number of the action that did it. */
    private final Map<EquipmentSlot, Integer> shown = new EnumMap<>(EquipmentSlot.class);

    void shown(EquipmentSlot slot, int action) {
        shown.put(slot, action);
    }

    /** The server says that the item in {@code slot} broke: whether that was shown already. Answers yes once. */
    boolean takes(EquipmentSlot slot) {
        return shown.remove(slot) != null;
    }

    /** The server has carried out the player's actions up to this number: what it has not called broken by now did not break there. */
    public void done(int action) {
        shown.values().removeIf(a -> a <= action);
    }

    /** Which hand of {@code by} holds this very stack; null: none. */
    public static EquipmentSlot hand(LivingEntity by, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        return by.getMainHandItem() == stack ? EquipmentSlot.MAINHAND : by.getOffhandItem() == stack ? EquipmentSlot.OFFHAND : null;
    }

    /** The stack in this hand breaks on the client: its own player hears it here, everybody else from the server. */
    public static void heard(LivingEntity by, EquipmentSlot hand) {
        if (hand == null || !(by instanceof Player player) || !player.isLocalPlayer()) return;
        player.playSound(SoundEvents.ITEM_BREAK, 0.8F, 0.8F + player.level().random.nextFloat() * 0.4F);
        if (player.level() instanceof OfLevel level) level.legacyconnector$broken().shown(hand, level.legacyconnector$action());
    }

    /** Whether the server's message (an entity event) to the client's player is about a break already shown. */
    public static boolean passesOver(Player player, byte event) {
        EquipmentSlot hand = event == 47 ? EquipmentSlot.MAINHAND : event == 48 ? EquipmentSlot.OFFHAND : null;
        return hand != null && player.level() instanceof OfLevel level && level.legacyconnector$broken().takes(hand);
    }

    /** The five particles of {@code renderBrokenItemStack} on a client. */
    public static void particles(LivingEntity by, ItemStack stack) {
        if (!by.level().isClientSide || stack == null || stack.isEmpty()) return;
        fly(by, (at, speed) -> by.level().addParticle(new ItemParticleOption(ParticleTypes.ITEM, stack), at.x, at.y, at.z, speed.x, speed.y + 0.05, speed.z));
    }

    /** The same from the server: Forge 1.12.2's sent them to everybody near, with a speed of none; up to 1.7.10 it sent nothing. */
    public static void send(LivingEntity by, ItemStack stack) {
        if (!(by.level() instanceof net.minecraft.server.level.ServerLevel level) || stack == null || stack.isEmpty()) return;
        var shown = new ItemParticleOption(ParticleTypes.ITEM, stack.copy()); // the stack is emptied before the packet is written
        fly(by, (at, speed) -> level.sendParticles(shown, at.x, at.y, at.z, 0, speed.x, speed.y + 0.05, speed.z, 0.0));
    }

    private static void fly(LivingEntity by, java.util.function.BiConsumer<Vec3, Vec3> each) {
        var random = by.getRandom();
        float pitch = -by.getXRot() * (float) (Math.PI / 180.0), yaw = -by.getYRot() * (float) (Math.PI / 180.0);
        for (int i = 0; i < 5; i++) {
            Vec3 speed = new Vec3((random.nextFloat() - 0.5) * 0.1, Math.random() * 0.1 + 0.1, 0.0).xRot(pitch).yRot(yaw);
            double down = -random.nextFloat() * 0.6 - 0.3;
            Vec3 at = new Vec3((random.nextFloat() - 0.5) * 0.3, down, 0.6).xRot(pitch).yRot(yaw).add(by.getX(), by.getEyeY(), by.getZ());
            each.accept(at, speed);
        }
    }
}
