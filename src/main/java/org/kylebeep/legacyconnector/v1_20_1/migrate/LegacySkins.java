package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.hash.Hashing;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.SignatureState;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.mojang.authlib.minecraft.MinecraftProfileTextures;
import com.mojang.authlib.minecraft.MinecraftSessionService;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.yggdrasil.ProfileResult;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.HttpTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.resources.Identifier;

/**
 * The callback skin API of Minecraft 1.16 to 1.20.1 ({@code forward/1.20.1/mc-calls.tsv}): {@code SkinManager.registerSkins(profile, callback, secure)},
 * {@code registerTexture(texture, type, callback)} and the {@code skinsDirectory} field. 1.20.2 replaced them with the {@code PlayerSkin} future; these
 * do what 1.20.1 did, on the 1.21.1 skin cache: the same texture locations ({@code skins/<sha1 of the hash>}) and the same files, so a texture vanilla
 * already loaded is answered at once.
 */
public final class LegacySkins {
    private LegacySkins() {}

    /**
     * {@code skinManager.registerSkins(profile, callback, requireSecure)}: the profile's textures are looked up in the background (fetched from the session
     * service when the profile carries none); on the game thread the skin and the cape (1.20.1 reported no other) are registered and the callback is told
     * each location once its texture is there. With {@code requireSecure}, textures without a valid signature are ignored, as 1.20.1 did.
     */
    public static void registerSkins(SkinManager manager, GameProfile profile, LegacySkinTextureCallback callback, boolean requireSecure) {
        Minecraft mc = Minecraft.getInstance();
        CompletableFuture.supplyAsync(() -> textures(mc.getMinecraftSessionService(), profile, requireSecure), Util.backgroundExecutor())
                .thenAcceptAsync(textures -> {
                    if (textures.skin() != null) registerTexture(manager, textures.skin(), MinecraftProfileTexture.Type.SKIN, callback);
                    if (textures.cape() != null) registerTexture(manager, textures.cape(), MinecraftProfileTexture.Type.CAPE, callback);
                }, mc);
    }

    static MinecraftProfileTextures textures(MinecraftSessionService service, GameProfile profile, boolean requireSecure) {
        if (service == null || profile == null) return MinecraftProfileTextures.EMPTY;
        try {
            Property packed = service.getPackedTextures(profile);
            if (packed == null && profile.getId() != null) {
                ProfileResult result = service.fetchProfile(profile.getId(), requireSecure);
                if (result != null) packed = service.getPackedTextures(result.profile());
            }
            if (packed == null) return MinecraftProfileTextures.EMPTY;
            MinecraftProfileTextures textures = service.unpackTextures(packed);
            return requireSecure && textures.signatureState() != SignatureState.SIGNED ? MinecraftProfileTextures.EMPTY : textures;
        } catch (RuntimeException e) {
            return MinecraftProfileTextures.EMPTY;
        }
    }

    /**
     * {@code skinManager.registerTexture(texture, type, callback)}: answers the texture's location at once and registers a downloading texture there unless
     * one is; the callback runs when the download is done, or at once when the texture was already registered (1.20.1's contract).
     */
    public static Identifier registerTexture(SkinManager manager, MinecraftProfileTexture texture, MinecraftProfileTexture.Type type,
            LegacySkinTextureCallback callback) {
        Minecraft mc = Minecraft.getInstance();
        String name = Hashing.sha1().hashUnencodedChars(texture.getHash()).toString();
        Identifier location = location(type, name);
        if (mc.getTextureManager().getTexture(location, null) != null) {
            if (callback != null) callback.onSkinTextureAvailable(type, location, texture);
            return location;
        }
        File file = new File(new File(skinsDirectory(manager), name.length() > 2 ? name.substring(0, 2) : "xx"), name);
        Runnable done = callback == null ? null : () -> callback.onSkinTextureAvailable(type, location, texture);
        mc.getTextureManager().register(location, new HttpTexture(file, texture.getUrl(), DefaultPlayerSkin.getDefaultTexture(),
                type == MinecraftProfileTexture.Type.SKIN, done));
        return location;
    }

    /** The location 1.20.1 (and 1.21.1's texture cache) gives a profile texture: {@code skins/}, {@code capes/} or {@code elytra/} and the name. */
    static Identifier location(MinecraftProfileTexture.Type type, String name) {
        String folder = switch (type) {
            case SKIN -> "skins";
            case CAPE -> "capes";
            case ELYTRA -> "elytra";
        };
        return Identifier.withDefaultNamespace(folder + "/" + name);
    }

    private static volatile File skinsDirectory;

    /**
     * {@code skinManager.skinsDirectory}: the folder the downloaded profile textures are kept in (the assets folder's {@code skins}). 1.21.1 keeps it in
     * the skin manager's private texture cache; when that cannot be read, the game folder's {@code assets/skins}.
     */
    public static File skinsDirectory(SkinManager manager) {
        File dir = skinsDirectory;
        if (dir != null) return dir;
        try {
            Field caches = SkinManager.class.getDeclaredField("skinTextures");
            caches.setAccessible(true);
            Object cache = caches.get(manager != null ? manager : Minecraft.getInstance().getSkinManager());
            Field root = cache.getClass().getDeclaredField("root");
            root.setAccessible(true);
            dir = ((Path) root.get(cache)).toFile();
        } catch (ReflectiveOperationException | RuntimeException e) {
            dir = new File(new File(Minecraft.getInstance().gameDirectory, "assets"), "skins");
        }
        skinsDirectory = dir;
        return dir;
    }
}
