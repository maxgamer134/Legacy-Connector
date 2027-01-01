package org.kylebeep.legacyconnector.core.client;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.JukeboxSong;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Records1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.Records1710;

/**
 * What a client shows when a mod's disc begins to play. 1.7.10 and 1.12.2 ({@code RenderGlobal.playRecord}) asked the disc at that moment
 * ({@code getRecordNameLocal}); the song in the data pack has one text, made on the server when the game started.
 */
public final class DiscNames {
    private DiscNames() {}

    public static Component now(Component description, Holder<JukeboxSong> song) {
        var key = song.unwrapKey().orElse(null);
        if (key == null || !key.location().getNamespace().equals("legacyconnector")) return description;
        try {
            String name = Records1122.nameNow(key.location());
            if (name == null) name = Records1710.nameNow(key.location());
            return name == null ? description : Component.literal(name);
        } catch (RuntimeException | LinkageError e) {
            return description;
        }
    }
}
