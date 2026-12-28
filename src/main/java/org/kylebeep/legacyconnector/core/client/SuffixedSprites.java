package org.kylebeep.legacyconnector.core.client;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceType;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * An atlas source for a legacy texture folder's files named {@code x_s.png} or {@code x_n.png} beside an {@code x.png}. Today those endings mark
 * the shine and bump maps of shader packs, and a shader mod takes such files out of the game's own folder sources. For an old mod they are
 * ordinary names (the charged variant of a tool, a north side), so its item would draw the missing texture. Only files of a mod's own jar are
 * added: a resource pack's maps stay out. Listed before the folder's own source, whose sprite of the same name replaces this one.
 */
public record SuffixedSprites(String folder) implements SpriteSource {
    public static final Identifier ID = Identifier.fromNamespaceAndPath("legacyconnector", "suffixed_sprites");
    private static final MapCodec<SuffixedSprites> CODEC = Codec.STRING.fieldOf("source").xmap(SuffixedSprites::new, SuffixedSprites::folder);
    private static final SpriteSourceType TYPE = new SpriteSourceType(CODEC);
    private static final String TEXTURES = "textures/", PNG = ".png";
    private static boolean listening;

    /** Announces the source (once, from each version's client install); the generated atlas file names it only after this ran ({@link #registered}). */
    public static synchronized void install(net.neoforged.bus.api.IEventBus modBus) {
        if (listening) return;
        listening = true;
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterSpriteSourceTypesEvent e) -> e.register(ID, TYPE));
    }

    public static boolean registered() {
        return listening;
    }

    /** The file {@code file} would be a map of ({@code textures/items/axe_s.png}: {@code textures/items/axe.png}), or null. */
    static Identifier plain(Identifier file) {
        String path = file.getPath();
        if (!path.endsWith("_s" + PNG) && !path.endsWith("_n" + PNG)) return null;
        return file.withPath(path.substring(0, path.length() - PNG.length() - 2) + PNG);
    }

    /** The topmost of a file's versions (lowest pack first) that a mod's jar holds, or null. */
    static Resource ofAMod(List<Resource> versions) {
        for (int i = versions.size() - 1; i >= 0; i--) {
            if (versions.get(i).sourcePackId().startsWith("mod/")) return versions.get(i);
        }
        return null;
    }

    @Override
    public void run(ResourceManager manager, Output output) {
        for (Identifier file : manager.listResources(TEXTURES + folder, id -> plain(id) != null).keySet()) {
            if (manager.getResource(plain(file)).isEmpty()) continue;
            Resource own = ofAMod(manager.getResourceStack(file));
            String path = file.getPath();
            if (own != null) output.add(file.withPath(path.substring(TEXTURES.length(), path.length() - PNG.length())), own);
        }
    }

    @Override
    public SpriteSourceType type() {
        return TYPE;
    }
}
