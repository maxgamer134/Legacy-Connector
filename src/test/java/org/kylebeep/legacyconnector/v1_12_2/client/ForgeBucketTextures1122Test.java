package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelDynBucket;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * The pictures Forge 1.12.2's own bucket files name (blockstates/dynbucket.json, models/item/bucket.json and bucket_milk.json) and that mods' blockstates
 * name too. A name without a picture is the missing sprite: the fluid then fills the whole square instead of the bucket's opening.
 */
class ForgeBucketTextures1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Everything the layer adds to the generated pack for sprites. */
    private static Map<String, Supplier<byte[]>> pack() {
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        Sprites1122.contribute(out);
        return out;
    }

    /** What the block atlas is told about single sprites: the sprite's name to the picture it is read from. */
    private static Map<String, String> atlasSprites() {
        var atlas = JsonParser.parseString(new String(pack().get("assets/minecraft/atlases/blocks.json").get(), StandardCharsets.UTF_8)).getAsJsonObject();
        Map<String, String> sprites = new HashMap<>();
        for (var s : atlas.getAsJsonArray("sources")) {
            var source = s.getAsJsonObject();
            if (!source.has("resource")) continue;
            String resource = source.get("resource").getAsString();
            sprites.put(source.has("sprite") ? source.get("sprite").getAsString() : resource, resource);
        }
        return sprites;
    }

    private static BufferedImage image(Map<String, Supplier<byte[]>> pack, String path) throws IOException {
        var file = pack.get(path);
        return file == null ? null : ImageIO.read(new ByteArrayInputStream(file.get()));
    }

    private static final String FLUID = "assets/forge/textures/items/bucket_fluid.png", OPENING = "assets/legacyconnector/textures/item/bucket_opening.png";

    /** The rows that hold anything, each with its number. */
    private static String shape(BufferedImage image) {
        StringBuilder out = new StringBuilder();
        for (int y = 0; y < image.getHeight(); y++) {
            StringBuilder line = new StringBuilder();
            for (int x = 0; x < image.getWidth(); x++) line.append(image.getRGB(x, y) >>> 24 != 0 ? '#' : '.');
            if (line.indexOf("#") >= 0) out.append(y).append(' ').append(line).append('\n');
        }
        return out.toString();
    }

    @Test
    void everyPictureForgesBucketFilesNameIsThere() throws IOException {
        var atlas = atlasSprites();
        var pack = pack();
        for (String name : List.of("bucket_base", "bucket_fluid", "bucket_cover", "vanilla_bucket_cover_mask")) {
            String sprite = Sprites1122.modernName("forge:items/" + name).toString();
            BufferedImage image = image(pack, "assets/forge/textures/items/" + name + ".png");
            assertTrue(atlas.containsKey(sprite) || image != null, "no picture for forge:items/" + name);
            if (image != null) assertEquals("16x16", image.getWidth() + "x" + image.getHeight(), name);
        }
        // Forge filled its base from the game's empty bucket
        assertEquals("minecraft:item/bucket", atlas.get("forge:items/bucket_base"));
    }

    /** Worked out from the game's own two bucket pictures; a mod's bucket has 1.12.2's opening, a row under today's. */
    @Test
    void theFluidShowsOnlyInTheBucketsOpening() throws IOException {
        var pack = pack();
        assertEquals("2 .....######.....\n3 ...##########...\n4 ...##########...\n5 .....######.....\n", shape(image(pack, OPENING)));
        assertEquals("3 .....######.....\n4 ...##########...\n5 ...##########...\n6 .....######.....\n", shape(image(pack, FLUID)));
    }

    /** A picture with a rim of one colour and, at these rows, an inside of another. */
    private static byte[] bucket(int size, int inside, int from, int to) throws IOException {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) for (int x = 1; x < size - 1; x++) image.setRGB(x, y, y >= from && y < to && x > 3 && x < size - 4 ? inside : 0xFF808080);
        var out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    private static Map<String, Supplier<byte[]>> withPack(Map<String, byte[]> chosen) throws IOException {
        Map<String, byte[]> game = Map.of("textures/item/bucket.png", bucket(16, 0xFF202020, 2, 5), "textures/item/water_bucket.png", bucket(16, 0xFF0000FF, 2, 5));
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        BucketPictures.contribute(out, game::get, chosen::get);
        return out;
    }

    @Test
    void theOpeningFollowsAResourcePackAndAModsOwnBucketDoesNot() throws IOException {
        var plain = withPack(Map.of());
        var pack = withPack(Map.of("textures/item/bucket.png", bucket(32, 0xFF202020, 10, 12), "textures/item/water_bucket.png", bucket(32, 0xFF0000FF, 10, 12)));
        String row = "....########################....\n";
        assertEquals("10 " + row + "11 " + row, shape(image(pack, OPENING)));
        assertEquals(shape(image(plain, FLUID)), shape(image(pack, FLUID)));
    }

    /** A pack with only one of the two, in other colours: nearly all of the bucket differs, which is no opening. */
    @Test
    void halfAPairFromAPackLeavesTheGamesOpening() throws IOException {
        String own = shape(image(withPack(Map.of()), OPENING));
        assertEquals(own, shape(image(withPack(Map.of("textures/item/water_bucket.png", bucket(32, 0xFF0000FF, 2, 5))), OPENING)), "another size");
        BufferedImage red = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) red.setRGB(x, y, 0xFFFF0000);
        var out = new ByteArrayOutputStream();
        ImageIO.write(red, "png", out);
        assertEquals(own, shape(image(withPack(Map.of("textures/item/water_bucket.png", out.toByteArray())), OPENING)), "other colours");
        assertEquals(own, shape(image(withPack(Map.of("textures/item/water_bucket.png", new byte[] {1, 2})), OPENING)), "a damaged file");
        assertEquals(own, shape(image(withPack(Map.of("textures/item/water_bucket.png", tooLarge())), OPENING)), "a damaged size");
    }

    /** A PNG that says it is far larger than a picture can be. */
    private static byte[] tooLarge() throws IOException {
        byte[] png = bucket(16, 0xFF0000FF, 2, 5);
        java.nio.ByteBuffer.wrap(png).putInt(16, 100_000).putInt(20, 100_000); // width and height
        return png;
    }

    /** Forge used its cover mask only when the bucket and the mask came from one pack; the game's bucket never does, so its cover was an empty picture. */
    @Test
    void forgesCoverHidesNothing() throws IOException {
        assertEquals("", shape(image(pack(), "assets/forge/textures/items/bucket_cover.png")));
    }

    /** The game's bucket has another opening today: with Forge's own base the fluid is cut by the mask made for today's bucket. */
    @Test
    void theGamesBucketIsFilledByTheMaskOfTodaysBucket() {
        var own = ModelDynBucket.MODEL.retexture(ImmutableMap.of("base", "forge:items/bucket_base", "fluid", "forge:items/bucket_fluid"));
        assertEquals("[forge:items/bucket_base, legacyconnector:item/bucket_opening]", names(own));
        var mods = ModelDynBucket.MODEL.retexture(ImmutableMap.of("base", "testmod:items/wooden_bucket", "fluid", "forge:items/bucket_fluid"));
        assertEquals("[testmod:items/wooden_bucket, forge:items/bucket_fluid]", names(mods));
    }

    private static String names(legacyconnector.v1_12_2.net.minecraftforge.client.model.IModel model) {
        return model.getTextures().stream().map(Object::toString).collect(Collectors.toList()).toString();
    }
}
