package org.kylebeep.legacyconnector.core.commands;

import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.Allocated;

/** Somebody with a name and a thing in the hand, for tests of what the game's commands say about it ({@code @s} of {@link #source}). */
public final class HoldingBob extends net.minecraft.world.entity.decoration.ArmorStand {
    private ItemStack held;

    private HoldingBob() {
        super(null, 0, 0, 0);
    }

    public static CommandSourceStack source(ItemStack held) throws ReflectiveOperationException {
        var bob = Allocated.of(HoldingBob.class);
        bob.held = held;
        return new CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, 4, "Bob", Component.literal("Bob"), null, bob);
    }

    @Override
    public ItemStack getMainHandItem() {
        return held;
    }

    @Override
    public Component getName() {
        return Component.literal("Bob");
    }
}
