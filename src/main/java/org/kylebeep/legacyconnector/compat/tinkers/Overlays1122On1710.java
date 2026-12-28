package org.kylebeep.legacyconnector.compat.tinkers;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compat label, keyed by mod id {@code tconstruct}: the picture a 1.12.2 add-on's modifier puts on a tool, on the 1.7.10 tool of that kind. Which
 * picture belongs to which tool is read by the original {@code ModifierModelLoader} from the files the add-on registered there. The layers after a
 * tool's own 1.7.10 effects show them; the tool's data is not changed. A 1.7.10 tool of a kind 1.12.2 does not have shows none: no picture fits it.
 * Neither does a modifier whose picture 1.12.2 colours by material.
 */
public final class Overlays1122On1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Tinkers1122On1710");
    private static final String API = "legacyconnector_relocated.sbs_1_12_2.slimeknights.tconstruct.";
    /** Tool object to its pictures by modifier. Empty unless an add-on has some. */
    private static final Map<Object, Map<String, IIcon>> ICONS = new ConcurrentHashMap<>();
    private static ClassLoader loader;
    private static boolean failed;

    private Overlays1122On1710() {}

    static void install(ClassLoader from) {
        loader = from;
    }

    /** {@code ToolCore.registerIcons}. */
    public static void register(Object tool, IIconRegister register) {
        if (loader == null || failed) return;
        ICONS.remove(tool);
        String kind = ToolStandIns1122.pictureKind(tool.getClass());
        if (kind == null) return;
        try {
            Map<String, IIcon> icons = new HashMap<>();
            for (var e : pictures(kind).entrySet()) {
                String name = iconName(e.getValue());
                if (name == null || ToolStandIns1122.OWN_MODIFIERS.contains(e.getKey()) || perMaterial(e.getKey())) continue;
                int colon = name.indexOf(':');
                if (OwnParts1122On1710.resource(name.substring(0, colon), "textures/items/" + name.substring(colon + 1) + ".png") == null) continue;
                icons.put(e.getKey(), register.registerIcon(name));
            }
            if (!icons.isEmpty()) ICONS.put(tool, icons);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            failed = true;
            LOG.warn("1.12.2 modifiers have no pictures on 1.7.10 tools", e.getCause() == null ? e : e.getCause());
        }
    }

    /** {@code ToolCore.getIcon}, for a layer that would be {@code blank}. */
    public static IIcon icon(IIcon blank, Object tool, ItemStack stack, int pass, int parts) {
        if (ICONS.isEmpty() || pass < parts || stack == null) return blank;
        Map<String, IIcon> icons = ICONS.get(tool);
        var data = icons == null ? null : stack.mcc$modern().get(DataComponents.CUSTOM_DATA);
        if (data == null) return blank;
        @SuppressWarnings("deprecation") CompoundTag tag = data.tag;
        List<String> shown = shown(tag, icons.keySet());
        int layer = layer(tag.getCompoundOrEmpty(ToolStats1710.INFI), pass - parts);
        return layer >= 0 && layer < shown.size() ? icons.get(shown.get(layer)) : blank;
    }

    /** Whether 1.12.2 draws the modifier with a picture made for one of the tool's materials: the file itself is only the grey one those are made from. */
    private static boolean perMaterial(String modifier) throws ReflectiveOperationException {
        Object found = Class.forName(API + "library.TinkerRegistry", true, loader).getMethod("getModifier", String.class).invoke(null, modifier);
        return found == null || (boolean) Class.forName(API + "library.modifiers.IModifier", true, loader).getMethod("hasTexturePerMaterial").invoke(found);
    }

    /** The number of this blank layer among the blank ones. */
    static int layer(CompoundTag infi, int effect) {
        int before = 0;
        for (int i = 1; i <= effect; i++) if (org.kylebeep.legacyconnector.core.OldNbt.contains(infi, "Effect" + i, Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER)) before++;
        return effect - before;
    }

    /** The modifiers with a picture, in the order they were put on the tool. */
    static List<String> shown(CompoundTag tag, java.util.Set<String> pictured) {
        List<String> shown = new ArrayList<>();
        for (Tag t : org.kylebeep.legacyconnector.core.OldNbt.list(tag.getCompoundOrEmpty("TinkerData"), "Modifiers", Tag.TAG_STRING))
            if (pictured.contains(org.kylebeep.legacyconnector.core.OldNbt.string(t)) && !shown.contains(org.kylebeep.legacyconnector.core.OldNbt.string(t))) shown.add(org.kylebeep.legacyconnector.core.OldNbt.string(t));
        return shown;
    }

    /** 1.12.2 names a texture from the textures folder, 1.7.10 an item's from {@code textures/items}. */
    static String iconName(String texture) {
        int colon = texture.indexOf(':');
        String path = texture.substring(colon + 1);
        return path.startsWith("items/") ? (colon < 0 ? "minecraft" : texture.substring(0, colon)) + ":" + path.substring(6) : null;
    }

    /** Modifier to texture for a 1.12.2 kind of tool, from the original's own loader. */
    @SuppressWarnings("unchecked")
    private static Map<String, String> pictures(String kind) throws ReflectiveOperationException {
        Field own = Class.forName(API + "common.ClientProxy", true, loader).getDeclaredField("modifierLoader");
        own.setAccessible(true);
        Object models = own.get(null);
        Field cache = models.getClass().getDeclaredField("cache"), locations = models.getClass().getDeclaredField("locations");
        cache.setAccessible(true);
        locations.setAccessible(true);
        if (((Map<?, ?>) locations.get(models)).isEmpty()) return Map.of();
        if (cache.get(models) == null) {
            cache.set(models, new HashMap<>());
            Method load = models.getClass().getDeclaredMethod("loadFilesIntoCache");
            load.setAccessible(true);
            load.invoke(models);
        }
        var found = ((Map<String, Map<String, String>>) cache.get(models)).get(kind);
        return found == null ? Map.of() : found;
    }
}
