package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import net.minecraft.resources.Identifier;

/**
 * {@code SkinManager.SkinTextureCallback} of Minecraft 1.16 to 1.20.1 (1.20.2 replaced it with the {@code PlayerSkin} future): told the location of each
 * profile texture once it is registered. mc-classes.tsv renames the legacy interface to this one; {@link LegacySkins} calls it.
 */
public interface LegacySkinTextureCallback {
    void onSkinTextureAvailable(MinecraftProfileTexture.Type type, Identifier location, MinecraftProfileTexture texture);
}
