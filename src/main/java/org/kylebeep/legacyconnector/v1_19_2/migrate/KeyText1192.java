package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.KeybindContents;
import net.neoforged.fml.loading.FMLEnvironment;

/**
 * {@code Component.keybind(name)} of mods of 1.16.5 to 1.19.2: the text shows the key as {@link KeyNames1192} names it. It is saved and sent as the game's own
 * kind, so one that came from the server or a file shows today's name.
 */
public final class KeyText1192 extends KeybindContents {
    public KeyText1192(String name) {
        super(name);
    }

    public static MutableComponent keybind(String name) {
        return MutableComponent.create(new KeyText1192(name));
    }

    /** The key's old name, or null where no such key is known (a server, or before the keys are). */
    public Component old() {
        return FMLEnvironment.getDist() != null && FMLEnvironment.getDist().isClient() ? KeyNames1192.named(getName()) : null;
    }

    @Override
    public <T> Optional<T> visit(FormattedText.ContentConsumer<T> consumer) {
        Component old = old();
        return old == null ? super.visit(consumer) : old.visit(consumer);
    }

    @Override
    public <T> Optional<T> visit(FormattedText.StyledContentConsumer<T> consumer, Style style) {
        Component old = old();
        return old == null ? super.visit(consumer, style) : old.visit(consumer, style);
    }
}
