package org.kylebeep.legacyconnector.core.emulation;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.world.level.block.Block;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A one-time sweep over modern mods' ore textures ({@code assets/<mod>/textures/block/*ore*.png}, every resource pack in use) that repaints
 * the host rock they were drawn on, pixel by pixel where the texture still shows it:
 * <ul>
 * <li>in the old texture style ({@code textures.style}, by default while the Programmer Art pack is on), the modern stone becomes
 * Programmer Art's stone, so mods' ores match the old vanilla ores;</li>
 * <li>with legacy emulation's {@code noDeepslate}, the deepslate of ores that have no stone version (and now generate in stone) becomes
 * stone.</li>
 * </ul>
 * A texture counts as drawn on the rock when at least {@value #MIN_SHARE} of its opaque pixels equal the rock's pixel at the same place
 * (scaled for high-resolution textures). Animations keep their .mcmeta. The results go into the generated resource pack.
 */
public final class OreTextureSweep implements GeneratedPack.Contributor {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/OreTextures");
    private static final double MIN_SHARE = 0.3D;
    private static final int TOLERANCE = 10;

    public static void register() {
        GeneratedPack.addLateContributor(new OreTextureSweep());
    }

    @Override
    public void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.CLIENT_RESOURCES) return;
        boolean deepslate = LegacyEmulation.NO_DEEPSLATE;
        PackRepository repo;
        try {
            repo = Minecraft.getInstance().getResourcePackRepository();
        } catch (RuntimeException | LinkageError e) {
            return;
        }
        boolean programmerArt = org.kylebeep.legacyconnector.core.pack.TextureStyle.old();
        if (!deepslate && !programmerArt) return;
        try {
            BufferedImage stone = vanilla("stone");
            BufferedImage deep = vanilla("deepslate");
            BufferedImage target = programmerArt ? programmerArt(repo, "stone") : stone;
            if (stone == null || deep == null || target == null) return;
            java.util.List<PackResources> opened = new java.util.ArrayList<>();
            Map<String, IoSupplier<InputStream>[]> textures = oreTextures(repo, opened);
            int changed = 0;
            try {
            for (var e : textures.entrySet()) {
                String file = e.getKey();
                String name = file.substring(file.lastIndexOf('/') + 1, file.length() - 4).toLowerCase(Locale.ROOT);
                try {
                    BufferedImage img;
                    try (InputStream in = e.getValue()[0].get()) {
                        img = ImageIO.read(in);
                    }
                    if (img == null) continue;
                    boolean any = false;
                    if (deepslate && name.contains("deepslate") && hasNoStoneVersion(file)) any |= repaint(img, deep, target);
                    if (programmerArt && target != stone) any |= repaint(img, stone, target);
                    if (!any) continue;
                    byte[] png = png(img);
                    out.put(file, () -> png);
                    if (e.getValue()[1] != null) {
                        byte[] meta;
                        try (InputStream in = e.getValue()[1].get()) {
                            meta = in.readAllBytes();
                        }
                        out.put(file + ".mcmeta", () -> meta);
                    }
                    changed++;
                } catch (IOException | RuntimeException ex) {
                    // keep the mod's texture
                }
            }
            } finally {
                for (PackResources r : opened) {
                    try {
                        r.close();
                    } catch (RuntimeException ignored) {
                        // nothing to do
                    }
                }
            }
            if (changed > 0) LOG.info("Repainted the host rock of {} mod ore texture(s){}{}", changed,
                    programmerArt ? " (Programmer Art stone)" : "", deepslate ? " (deepslate-only ores on stone)" : "");
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Ore texture sweep skipped", e);
        }
    }

    /** {@code assets/ns/textures/block/x.png} of a block {@code ns:x} that is a deepslate ore without a stone-layer ore. */
    private static boolean hasNoStoneVersion(String file) {
        String[] parts = file.split("/");
        if (parts.length < 5) return false;
        String ns = parts[1];
        String path = file.substring(("assets/" + ns + "/textures/block/").length(), file.length() - 4);
        Identifier id = Identifier.tryBuild(ns, path);
        if (id == null) return false;
        var block = BuiltInRegistries.BLOCK.getOptional(id);
        if (block.isEmpty()) return false;
        Block b = block.get();
        return LegacyEmulation.stoneCounterpart(b) == null;
    }

    /** Replaces the pixels that show {@code from} (at the same place) by {@code to}, if enough of the texture shows it. */
    static boolean repaint(BufferedImage img, BufferedImage from, BufferedImage to) {
        int w = img.getWidth(), h = img.getHeight();
        int frame = w; // animation frames are square, stacked
        int opaque = 0, match = 0;
        boolean[] hit = new boolean[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = img.getRGB(x, y);
                if ((argb >>> 24) < 128) continue;
                opaque++;
                int ref = sample(from, x, y % frame, frame);
                if (close(argb, ref)) {
                    hit[y * w + x] = true;
                    match++;
                }
            }
        }
        if (opaque == 0 || match < opaque * MIN_SHARE) return false;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (hit[y * w + x]) img.setRGB(x, y, (img.getRGB(x, y) & 0xFF000000) | (sample(to, x, y % frame, frame) & 0xFFFFFF));
            }
        }
        return true;
    }

    private static int sample(BufferedImage ref, int x, int y, int size) {
        int rw = ref.getWidth();
        return ref.getRGB(x * rw / size, y * rw / size % ref.getHeight());
    }

    private static boolean close(int a, int b) {
        return Math.abs((a >> 16 & 255) - (b >> 16 & 255)) <= TOLERANCE && Math.abs((a >> 8 & 255) - (b >> 8 & 255)) <= TOLERANCE
                && Math.abs((a & 255) - (b & 255)) <= TOLERANCE;
    }

    /** The ore textures of every selected pack but the game's own, the last pack winning, with their .mcmeta. */
    @SuppressWarnings("unchecked")
    private static Map<String, IoSupplier<InputStream>[]> oreTextures(PackRepository repo, java.util.List<PackResources> opened) {
        Map<String, IoSupplier<InputStream>[]> out = new LinkedHashMap<>();
        for (Pack pack : repo.getSelectedPacks()) {
            String pid = pack.getId();
            if (pid.equals("vanilla") || pid.equals("programmer_art") || pid.startsWith("legacyconnector")) continue;
            PackResources res;
            try {
                res = pack.open();
                opened.add(res);
            } catch (RuntimeException e) {
                continue;
            }
            for (String ns : res.getNamespaces(PackType.CLIENT_RESOURCES)) {
                if (ns.equals("minecraft")) continue;
                Map<Identifier, IoSupplier<InputStream>> metas = new LinkedHashMap<>();
                res.listResources(PackType.CLIENT_RESOURCES, ns, "textures/block", (loc, supplier) -> {
                    String p = loc.getPath();
                    if (p.endsWith(".png.mcmeta")) {
                        metas.put(loc, supplier);
                        return;
                    }
                    if (!p.endsWith(".png")) return;
                    String name = p.substring(p.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
                    if (!name.contains("ore")) return;
                    out.put("assets/" + ns + "/" + p, new IoSupplier[] {supplier, null});
                });
                for (var m : metas.entrySet()) {
                    String png = "assets/" + ns + "/" + m.getKey().getPath().substring(0, m.getKey().getPath().length() - ".mcmeta".length());
                    var entry = out.get(png);
                    if (entry != null) entry[1] = m.getValue();
                }
            }
        }
        return out;
    }

    private static BufferedImage vanilla(String name) {
        try {
            var res = Minecraft.getInstance().getVanillaPackResources()
                    .getResource(PackType.CLIENT_RESOURCES, Identifier.withDefaultNamespace("textures/block/" + name + ".png"));
            if (res == null) return null;
            try (InputStream in = res.get()) {
                return ImageIO.read(in);
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static BufferedImage programmerArt(PackRepository repo, String name) {
        Pack pack = repo.getPack("programmer_art");
        if (pack == null) return null;
        try (PackResources res = pack.open()) {
            var r = res.getResource(PackType.CLIENT_RESOURCES, Identifier.withDefaultNamespace("textures/block/" + name + ".png"));
            if (r == null) return null;
            try (InputStream in = r.get()) {
                return ImageIO.read(in);
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static byte[] png(BufferedImage img) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(img, "png", bytes);
        return bytes.toByteArray();
    }
}
