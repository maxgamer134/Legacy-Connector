package org.kylebeep.legacyconnector.v1_7_10.compat.dragonapi;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_7_10.Assets1710;

/**
 * MOD-SPECIFIC COMPAT (DragonAPI, the library of every Reika mod: ChromatiCraft, RotaryCraft, ReactorCraft, ElectriCraft, ...). Items
 * implementing DragonAPI's {@code IndexedItemSprites} have no atlas icon: DragonAPI's item renderer draws cell
 * {@code getItemSpriteIndex(stack)} of the 16x16-cell sprite sheet {@code getTexture(stack)} (a resource next to
 * {@code getTextureReferenceClass()}), tinted by {@code getColorFromItemStack}. Their generated model then had no particle texture, so
 * eating a ChromatiCraft berry or breaking anything with such an item in hand threw missing-texture particles. This cuts the item's cell
 * out of its sheet, tinted as drawn, as the model's particle texture ({@link Assets1710#addItemParticleSource}).
 */
public final class DragonApiItemSprites {
    private static final String INTERFACE = "Reika.DragonAPI.Interfaces.Item.IndexedItemSprites";
    private static final Map<String, BufferedImage> SHEETS = new ConcurrentHashMap<>();
    private static final BufferedImage NONE = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);

    private DragonApiItemSprites() {}

    /** Hooks the particle source in (from DragonApiEvents.register; a no-op for items without the interface). */
    static void register() {
        Assets1710.addItemParticleSource(DragonApiItemSprites::particle);
    }

    private static String particle(Item item, int meta, Map<String, Supplier<byte[]>> out) {
        Class<?> api = implemented(item.getClass());
        if (api == null) return null;
        try {
            ItemStack stack = new ItemStack(item, 1, meta);
            Method index = api.getMethod("getItemSpriteIndex", ItemStack.class);
            Method texture = api.getMethod("getTexture", ItemStack.class);
            Method reference = api.getMethod("getTextureReferenceClass");
            int cell = (Integer) index.invoke(item, stack);
            String path = (String) texture.invoke(item, stack);
            Class<?> ref = (Class<?>) reference.invoke(item);
            if (path == null || cell < 0) return null;
            BufferedImage sheet = SHEETS.computeIfAbsent((ref == null ? "" : ref.getName()) + "|" + path, k -> load(ref == null ? item.getClass() : ref, path));
            if (sheet == NONE) return null;
            int size = sheet.getWidth() / 16;
            int x = (cell % 16) * size, y = (cell / 16) * size;
            if (size <= 0 || y + size > sheet.getHeight()) return null;
            int tint = 0xFFFFFF;
            try {
                tint = item.getColorFromItemStack(stack, 0);
            } catch (RuntimeException | LinkageError ignored) {
                // untinted
            }
            BufferedImage sprite = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            boolean any = false;
            for (int i = 0; i < size; i++) {
                for (int j = 0; j < size; j++) {
                    int argb = sheet.getRGB(x + i, y + j);
                    if ((argb >>> 24) != 0) any = true;
                    int r = ((argb >> 16) & 255) * ((tint >> 16) & 255) / 255;
                    int g = ((argb >> 8) & 255) * ((tint >> 8) & 255) / 255;
                    int b = (argb & 255) * (tint & 255) / 255;
                    sprite.setRGB(i, j, (argb & 0xFF000000) | r << 16 | g << 8 | b);
                }
            }
            if (!any) return null;
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(sprite, "png", png);
            byte[] bytes = png.toByteArray();
            Identifier id = BuiltInRegistries.ITEM.getKey(item.mcc$variants.get(meta));
            if (id == null) return null;
            String name = "item/legacy_sprites/" + id.getPath();
            out.put("assets/" + id.getNamespace() + "/textures/" + name + ".png", () -> bytes);
            return id.getNamespace() + ":" + name;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError | java.io.IOException e) {
            return null;
        }
    }

    private static Class<?> implemented(Class<?> c) {
        for (; c != null; c = c.getSuperclass()) {
            for (Class<?> i : c.getInterfaces()) if (i.getName().equals(INTERFACE)) return i;
        }
        return null;
    }

    private static BufferedImage load(Class<?> ref, String path) {
        try (InputStream in = open(ref, path)) {
            if (in == null) return NONE;
            BufferedImage img = ImageIO.read(in);
            return img == null ? NONE : img;
        } catch (java.io.IOException | RuntimeException e) {
            return NONE;
        }
    }

    private static InputStream open(Class<?> ref, String path) {
        InputStream in = ref.getResourceAsStream(path);
        if (in == null && ref.getClassLoader() != null) in = ref.getClassLoader().getResourceAsStream(path.startsWith("/") ? path.substring(1) : path);
        return in;
    }
}
