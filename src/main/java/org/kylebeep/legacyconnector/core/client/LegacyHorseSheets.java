package org.kylebeep.legacyconnector.core.client;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;

/**
 * The horse skins of 1.6 to 1.12. The horse of those versions has another model (legs in three parts, a tail in three, a saddle of nine) on 128x128
 * sheets; the skins of 1.21.1 have the same file names but are 64x64 sheets of the new model, so the old model ({@code ModelHorse}, also under the
 * horses mods make) drew scraps of them. Each old sheet is put together from the new one: every face of an old box takes the picture of the face of
 * the new box that covers the same place of the animal. The old name keeps meaning the new file; legacy code is given the sheet by {@link #sheetOf}.
 */
public final class LegacyHorseSheets {
    private static final String FOLDER = "textures/entity/horse/";
    private static final String SHEETS = "textures/entity/legacy/horse/";
    static final List<String> NAMES = List.of("donkey", "mule", "horse_black", "horse_brown", "horse_chestnut", "horse_creamy", "horse_darkbrown",
            "horse_gray", "horse_white", "horse_skeleton", "horse_zombie", "horse_markings_blackdots", "horse_markings_white", "horse_markings_whitedots",
            "horse_markings_whitefield", "armor/horse_armor_iron", "armor/horse_armor_gold", "armor/horse_armor_diamond");

    private LegacyHorseSheets() {}

    /** The sheet for the game's horse skin of that path ({@code textures/entity/horse/...png}), or null when the path is none of them. */
    public static String sheetOf(String path) {
        if (!path.startsWith(FOLDER) || !path.endsWith(".png")) return null;
        String name = path.substring(FOLDER.length(), path.length() - 4);
        return NAMES.contains(name) ? SHEETS + name + ".png" : null;
    }

    static void contribute(Map<String, Supplier<byte[]>> out) {
        for (String name : NAMES) {
            out.putIfAbsent(LegacySplitSheets.file("entity/legacy/horse/" + name), () -> {
                byte[] png = png(FOLDER + name + ".png");
                if (png == null) throw new java.io.UncheckedIOException(new java.io.FileNotFoundException(FOLDER + name + ".png"));
                return png;
            });
        }
    }

    /** The file legacy code reads under the path of a game's horse skin: the sheet as a PNG; null for every other path. */
    public static byte[] png(String path) {
        if (sheetOf(path) == null) return null;
        byte[] png = LegacyGuiIcons.texture(path.substring("textures/".length(), path.length() - 4));
        try {
            return png == null ? null : compose(png);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /**
     * A file of one pack by the location {@code TextureLocations.modern} gave: a horse sheet is put together from the pack's own skin.
     */
    public static IoSupplier<InputStream> inPack(PackResources pack, Identifier location) {
        if (!location.getPath().startsWith(SHEETS)) return pack.getResource(PackType.CLIENT_RESOURCES, location);
        var skin = pack.getResource(PackType.CLIENT_RESOURCES, location.withPath(FOLDER + location.getPath().substring(SHEETS.length())));
        if (skin == null) return null;
        return () -> {
            try (InputStream in = skin.get()) {
                return new ByteArrayInputStream(compose(in.readAllBytes()));
            }
        };
    }

    /** A file found under the name {@code ns:path}: one of the game's horse skins as the old sheet (one that is an old sheet stays), any other as it is. */
    public static byte[] oldSheet(String ns, String path, byte[] file) throws IOException {
        return ns.equals("minecraft") && sheetOf(path) != null ? compose(file) : file;
    }

    static byte[] compose(byte[] png) throws IOException {
        BufferedImage skin = ImageIO.read(new ByteArrayInputStream(png));
        if (skin == null || isOldSheet(skin)) return png;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(compose(skin), "png", bytes);
        return bytes.toByteArray();
    }

    /** A mod or an old resource pack may bring the old sheet under the game's name: its lower part is empty, where the new one has the horse's body. */
    private static boolean isOldSheet(BufferedImage image) {
        if (image.getWidth() < 128) return false;
        for (int y = image.getHeight() * 70 / 128; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) if (image.getRGB(x, y) >>> 24 != 0) return false;
        }
        return true;
    }

    /** The faces of a box, by the side of it they lie on (y goes down, the front is at the low z). */
    private enum Face { WEST, EAST, TOP, BOTTOM, FRONT, BACK }

    /** A box on a sheet: the corner of its unfolded picture and its size. */
    private record Box(int u, int v, int w, int h, int d) {}

    /** A place in a box, each coordinate from 0 to 1, on one of its faces. */
    private record Spot(Face face, double x, double y, double z) {}

    /** What the picture of an old box shows at a place of it, taken from the new skin; 0 is nothing. */
    private interface Source {
        int at(Skin skin, Spot spot);
    }

    /** The new skin, read in the pixels of a 64x64 sheet (a resource pack's may be larger). */
    private record Skin(BufferedImage image) {
        int at(double u, double v) {
            int x = (int) Math.floor(u * image.getWidth() / 64), y = (int) Math.floor(v * image.getHeight() / 64);
            return x < 0 || y < 0 || x >= image.getWidth() || y >= image.getHeight() ? 0 : image.getRGB(x, y);
        }

        int at(Box box, Spot p) {
            double x = inside(p.x), y = inside(p.y), z = inside(p.z);
            return switch (p.face) {
                case WEST -> at(box.u + (1 - z) * box.d, box.v + box.d + y * box.h);
                case EAST -> at(box.u + box.d + box.w + z * box.d, box.v + box.d + y * box.h);
                case TOP -> at(box.u + box.d + x * box.w, box.v + (1 - z) * box.d);
                case BOTTOM -> at(box.u + box.d + box.w + x * box.w, box.v + (1 - z) * box.d);
                case FRONT -> at(box.u + box.d + x * box.w, box.v + box.d + y * box.h);
                case BACK -> at(box.u + 2 * box.d + box.w + (1 - x) * box.w, box.v + box.d + y * box.h);
            };
        }

        private static double inside(double part) {
            return Math.max(0.0, Math.min(0.99999, part));
        }
    }

    /** The whole of a new box. */
    private static Source whole(Box box) {
        return part(box, 0, 1, 0, 1, 0, 1);
    }

    /**
     * The part of a new box between these shares of its width, height and depth; beyond its end its last row goes on. Where the box is cut across, the
     * cut has the colors of the side along it (the underside of a thigh is no hoof).
     */
    private static Source part(Box box, double x0, double x1, double y0, double y1, double z0, double z1) {
        return (skin, p) -> skin.at(box, new Spot(p.face == Face.TOP && y0 > 0 || p.face == Face.BOTTOM && y1 < 1 ? Face.WEST : p.face,
                x0 + p.x * (x1 - x0), y0 + p.y * (y1 - y0), z0 + p.z * (z1 - z0)));
    }

    /** The same on the other side of the animal. */
    private static Source mirrored(Source source) {
        return (skin, p) -> source.at(skin, new Spot(p.face == Face.WEST ? Face.EAST : p.face == Face.EAST ? Face.WEST : p.face, 1 - p.x, p.y, p.z));
    }

    /** The old tail's boxes lie along z where the new one hangs along y: a stretch of the new tail, turned. */
    private static Source tail(double from, double to) {
        Box box = new Box(42, 36, 3, 14, 4);
        return (skin, p) -> skin.at(box, new Spot(switch (p.face) {
            case TOP -> Face.BACK;
            case BOTTOM -> Face.FRONT;
            case FRONT -> Face.TOP;
            case BACK -> Face.BOTTOM;
            default -> p.face;
        }, p.x, from + p.z * (to - from), 1 - p.y));
    }

    /** A column of the new skin, the same all around the box. */
    private static Source column(int u, int v, int height) {
        return (skin, p) -> skin.at(u + 0.5, v + Skin.inside(p.y) * height);
    }

    /** The bridle, one old box around head and mouth: the strap around the mouth and the straps around the head are boxes of their own now. */
    private static int bridle(Skin skin, Spot p) {
        if (p.face == Face.FRONT || p.face == Face.BACK) return 0;
        double z = -7 + p.z * 12;
        if (z >= -4 && z < -2) return skin.at(new Box(19, 0, 4, 5, 2), new Spot(p.face, p.x, p.y, (z + 4) / 2));
        if (z >= -2 && z < 4) return skin.at(new Box(1, 1, 6, 5, 6), new Spot(p.face, p.x, p.y, (z + 2) / 6));
        return 0;
    }

    private record Piece(Box box, Source source) {}

    private static final Box LEG = new Box(48, 21, 4, 11, 4);
    private static final Box MOUTH = new Box(0, 25, 4, 5, 5);
    private static final Box SADDLE = new Box(26, 0, 10, 9, 9);
    private static final Source THIGH = part(LEG, 0, 1, 0, 6 / 11.0, 0, 1);
    private static final Source SHIN = part(LEG, 0, 1, 6 / 11.0, 8 / 11.0, 0, 1);
    private static final Source HOOF = part(LEG, 0, 1, 8 / 11.0, 1, 0, 1);

    /** The boxes of the old {@code ModelHorse} at their place on the 128x128 sheet, with where their picture is now. */
    private static final List<Piece> PIECES = List.of(
            new Piece(new Box(0, 34, 10, 10, 24), whole(new Box(0, 32, 10, 10, 22))),
            // tail: root, middle and tip
            new Piece(new Box(44, 0, 2, 2, 3), tail(0, 3 / 14.0)),
            new Piece(new Box(38, 7, 3, 4, 7), tail(2 / 14.0, 8 / 14.0)),
            new Piece(new Box(24, 3, 3, 4, 7), tail(7 / 14.0, 1)),
            // legs: hind left, hind right, front left, front right
            new Piece(new Box(78, 29, 4, 9, 5), mirrored(THIGH)), new Piece(new Box(78, 43, 3, 5, 3), mirrored(SHIN)), new Piece(new Box(78, 51, 4, 3, 4), mirrored(HOOF)),
            new Piece(new Box(96, 29, 4, 9, 5), THIGH), new Piece(new Box(96, 43, 3, 5, 3), SHIN), new Piece(new Box(96, 51, 4, 3, 4), HOOF),
            new Piece(new Box(44, 29, 3, 8, 4), mirrored(THIGH)), new Piece(new Box(44, 41, 3, 5, 3), mirrored(SHIN)), new Piece(new Box(44, 51, 4, 3, 4), mirrored(HOOF)),
            new Piece(new Box(60, 29, 3, 8, 4), THIGH), new Piece(new Box(60, 41, 3, 5, 3), SHIN), new Piece(new Box(60, 51, 4, 3, 4), HOOF),
            // head, the two jaws, the ears of a horse and of a donkey, neck and mane; the old neck reaches further up into the head
            new Piece(new Box(0, 0, 5, 5, 7), whole(new Box(0, 13, 6, 5, 7))),
            new Piece(new Box(24, 18, 4, 3, 6), part(MOUTH, 0, 1, 0, 0.6, 0, 1)),
            new Piece(new Box(24, 27, 4, 2, 5), part(MOUTH, 0, 1, 0.6, 1, 0, 1)),
            new Piece(new Box(0, 0, 2, 3, 1), whole(new Box(19, 16, 2, 3, 1))),
            new Piece(new Box(0, 12, 2, 7, 1), whole(new Box(0, 12, 2, 7, 1))),
            new Piece(new Box(0, 12, 4, 14, 8), part(new Box(0, 35, 4, 12, 7), 0, 1, -4.8 / 12, 9.2 / 12, 0, 1)),
            new Piece(new Box(58, 0, 2, 16, 4), whole(new Box(56, 36, 2, 16, 2))),
            // the chests of a donkey
            new Piece(new Box(0, 34, 8, 8, 3), whole(new Box(26, 21, 8, 8, 3))),
            new Piece(new Box(0, 47, 8, 8, 3), whole(new Box(26, 21, 8, 8, 3))),
            // the saddle, once a seat with a pommel and a cantle, two straps and two stirrups: one box now, with the last four painted on its sides
            new Piece(new Box(80, 0, 10, 1, 8), part(SADDLE, 0, 1, 0, 1 / 9.0, 0, 1)),
            new Piece(new Box(106, 9, 3, 1, 2), part(SADDLE, 0.35, 0.65, 0, 1 / 9.0, 0, 0.25)),
            new Piece(new Box(80, 9, 8, 1, 2), part(SADDLE, 0.1, 0.9, 0, 1 / 9.0, 0.75, 1)),
            new Piece(new Box(70, 0, 1, 6, 1), column(32, 11, 4)), new Piece(new Box(80, 0, 1, 6, 1), column(32, 11, 4)),
            new Piece(new Box(74, 0, 1, 2, 2), column(31, 15, 3)), new Piece(new Box(74, 4, 1, 2, 2), column(31, 15, 3)),
            // bridle, bit and reins
            new Piece(new Box(80, 12, 5, 5, 12), LegacyHorseSheets::bridle),
            new Piece(new Box(74, 13, 1, 2, 2), whole(new Box(29, 5, 1, 2, 2))),
            new Piece(new Box(44, 10, 0, 3, 16), whole(new Box(32, 2, 0, 3, 16))),
            new Piece(new Box(44, 5, 0, 3, 16), whole(new Box(32, 2, 0, 3, 16))));

    /** The old 128x128 sheet of a new skin; a skin of a finer resource pack gives a sheet as fine. */
    static BufferedImage compose(BufferedImage image) {
        Skin skin = new Skin(image);
        int s = Math.max(1, image.getWidth() / 64);
        BufferedImage out = new BufferedImage(128 * s, 128 * s, BufferedImage.TYPE_INT_ARGB);
        for (Piece piece : PIECES) {
            Box b = piece.box;
            for (Face face : Face.values()) {
                boolean side = face == Face.WEST || face == Face.EAST, flat = face == Face.TOP || face == Face.BOTTOM;
                int w = side ? b.d : b.w, h = flat ? b.d : b.h;
                int u = b.u + switch (face) {
                    case WEST -> 0;
                    case TOP, FRONT -> b.d;
                    case EAST, BOTTOM -> b.d + b.w;
                    case BACK -> 2 * b.d + b.w;
                };
                int v = flat ? b.v : b.v + b.d;
                for (int y = 0; y < h * s; y++) {
                    for (int x = 0; x < w * s; x++) {
                        double across = (x + 0.5) / (w * s), down = (y + 0.5) / (h * s);
                        Spot spot = switch (face) {
                            case WEST -> new Spot(face, 0, down, 1 - across);
                            case EAST -> new Spot(face, 1, down, across);
                            case TOP -> new Spot(face, across, 0, 1 - down);
                            case BOTTOM -> new Spot(face, across, 1, 1 - down);
                            case FRONT -> new Spot(face, across, down, 0);
                            case BACK -> new Spot(face, 1 - across, down, 1);
                        };
                        int argb = piece.source.at(skin, spot);
                        if (argb >>> 24 != 0) out.setRGB(u * s + x, v * s + y, argb);
                    }
                }
            }
        }
        return out;
    }
}
