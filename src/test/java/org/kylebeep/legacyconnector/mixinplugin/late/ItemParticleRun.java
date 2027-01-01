package org.kylebeep.legacyconnector.mixinplugin.late;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.connection.ConnectionType;

/** Makes crumbs of an empty and of a full stack, writes them as the game sends them and reads them back; one line each ({@link ItemParticleMixinTest}). */
final class ItemParticleRun {
    public static void main(String[] args) throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        // NeoForge marks the registries whose numbers the game sends when it starts
        var sync = net.neoforged.neoforge.registries.BaseMappedRegistry.class.getDeclaredField("sync");
        sync.setAccessible(true);
        sync.setBoolean(BuiltInRegistries.ITEM, true);
        sync.setBoolean(BuiltInRegistries.DATA_COMPONENT_TYPE, true);
        say("empty", ItemStack.EMPTY);
        say("apple", new ItemStack(Items.APPLE, 3));
        System.exit(0);
    }

    private static void say(String name, ItemStack stack) {
        String line;
        try {
            var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY), ConnectionType.NEOFORGE);
            var codec = ItemParticleOption.streamCodec(ParticleTypes.ITEM);
            codec.encode(buf, new ItemParticleOption(ParticleTypes.ITEM, stack));
            var bytes = new StringBuilder();
            for (int i = 0; i < buf.writerIndex(); i++) bytes.append(buf.getByte(i)).append(' ');
            ItemStack back = codec.decode(buf).getItem();
            line = ItemStack.matches(back, stack) + " left " + buf.readableBytes() + " bytes " + bytes.toString().trim();
        } catch (Throwable t) {
            line = t.toString();
        }
        System.out.println(name + " " + line);
    }
}
