package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.component.CustomData;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Helpers of 1.20.1 calls that 1.21.1 dropped or changed (ATM 9 gap round three, 2026-11-13): the Architectury 13 networking calls and fluid stacks.
 * Architectury is no compile dependency: its objects arrive as {@code Object}. The client helpers of the round are in {@link Round3ClientCompat}: a common
 * class must link on a dedicated server, where the client classes cannot load.
 */
public final class Round3Compat {
    private Round3Compat() {}

    // ----- Architectury 13

    /**
     * The buffer of an Architectury packet: 13 hands out and takes a {@code RegistryFriendlyByteBuf}; a 1.20.1 mod writes plain data into a
     * {@code FriendlyByteBuf}, whose bytes are moved into one.
     */
    public static RegistryFriendlyByteBuf registryBuffer(FriendlyByteBuf buf) {
        if (buf instanceof RegistryFriendlyByteBuf r) return r;
        RegistryFriendlyByteBuf out = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(Math.max(16, buf.readableBytes())), MigrateContext.registries());
        out.writeBytes(buf, buf.readerIndex(), buf.readableBytes());
        return out;
    }

    /** {@code FluidStack.setTag(tag)}: the NBT is the custom data component of the stack now. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void fluidSetTag(Object stack, CompoundTag tag) {
        try {
            if (tag == null || tag.isEmpty()) {
                Declared.publicMethod(stack.getClass(), "remove", net.minecraft.core.component.DataComponentType.class).invoke(stack, DataComponents.CUSTOM_DATA);
            } else {
                Declared.publicMethod(stack.getClass(), "set", net.minecraft.core.component.DataComponentType.class, Object.class).invoke(stack, DataComponents.CUSTOM_DATA, CustomData.of(tag.copy()));
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Architectury FluidStack components are not available", e);
        }
    }

    /** {@code FluidStack.write(CompoundTag)}: writes the stack into the tag and returns it (13 writes into a fresh tag and returns that). */
    public static CompoundTag fluidWrite(Object stack, CompoundTag into) {
        try {
            var m = Declared.publicMethod(stack.getClass(), "write", net.minecraft.core.HolderLookup.Provider.class, Tag.class);
            Tag written = (Tag) m.invoke(stack, MigrateContext.provider(), new CompoundTag());
            if (into == null) into = new CompoundTag();
            if (written instanceof CompoundTag c) into.merge(c);
            return into;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Architectury FluidStack.write is not available", e);
        }
    }
}
