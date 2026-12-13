package org.kylepitcock.legacyconnector.compat.tinkers;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLInterModComms;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import org.kylepitcock.legacyconnector.compat.MetalCatalog;
import org.kylepitcock.legacyconnector.compat.MetalCatalog.Metal;
import org.kylepitcock.legacyconnector.core.LegacyConfig;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.ImcHooks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compat label: keyed by the legacy mod id {@code TConstruct} (Tinkers' Construct 1.7.10). Every metal and gem of the pack that Tinkers has no
 * material for ({@link MetalCatalog}: other mods' ore dictionary ingots and gems, modern {@code x_ingot}/{@code x_gem} items) becomes a Tinkers
 * tool material through Tinkers' own IMC API, as a 1.7.10 add-on would add one: {@code addMaterial} (stats from the metal's tool tier on
 * Tinkers' scale, its colour, which Tinkers uses to tint its default part textures), {@code addPartBuilderMaterial} for each of its items
 * (one ingot or gem is one material unit), and where a molten fluid of that metal exists ({@code tin.molten}, {@code molten_tin}...),
 * {@code addPartCastingMaterial} and the ingot's {@code addSmelteryMelting}. Material ids are stable per name (a hash in 1000-9999, probing
 * past taken ids), so tools keep their material when other mods are added. Off by default (Tinkers keeps its own materials); {@code compat.tconstruct1710metals = true} turns it on.
 */
public final class TinkersMetals1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/TinkersMetals");
    private static final String TINKERS = "TConstruct";

    private TinkersMetals1710() {}

    /** The materials sent, by id, for the client's colour pass. */
    private static final Map<Integer, Metal> SENT = new java.util.concurrent.ConcurrentHashMap<>();

    public static void register() {
        ImcHooks.beforeDelivery(TINKERS, TinkersMetals1710::send);
        // the client registers the legacy icons while it builds the legacy assets: the ingots' own textures give the final colours then
        org.kylepitcock.legacyconnector.core.pack.GeneratedPack.addLateContributor((type, out) -> {
            if (type == net.minecraft.server.packs.PackType.CLIENT_RESOURCES && !SENT.isEmpty()) recolor(out);
        });
    }

    /** Tinkers tints parts with {@code ToolMaterial.primaryColor}: set it from the ingot's icon once the icons exist. */
    private static void recolor(Map<String, java.util.function.Supplier<byte[]>> out) {
        try {
            Class<?> registry = Class.forName("tconstruct.library.TConstructRegistry", true, Thread.currentThread().getContextClassLoader());
            java.lang.reflect.Method get = registry.getMethod("getMaterial", int.class);
            for (var e : SENT.entrySet()) {
                Object material = get.invoke(null, e.getKey());
                if (material == null) continue;
                java.lang.reflect.Field color = material.getClass().getField("primaryColor");
                color.setAccessible(true);
                color.setInt(material, MetalCatalog.recolor(e.getValue(), out) & 0xFFFFFF);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.debug("Could not update the colours of the Tinkers materials", e);
        }
    }

    static void send() {
        // opt-in: Tinkers keeps only its own materials and those its add-ons send unless the pack asks for the others
        if (!LegacyConfig.compat("tconstruct1710metals", false)) return;
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        Set<Integer> usedIds = new HashSet<>();
        Set<String> usedNames = new HashSet<>();
        Set<Item> usedItems = new HashSet<>();
        Class<?> smeltery;
        try {
            Class<?> registry = Class.forName("tconstruct.library.TConstructRegistry", true, loader);
            smeltery = Class.forName("tconstruct.library.crafting.Smeltery", true, loader);
            for (Map.Entry<?, ?> e : ((Map<?, ?>) registry.getField("toolMaterials").get(null)).entrySet()) {
                usedIds.add(((Number) e.getKey()).intValue());
                usedNames.add(key(String.valueOf(MetalCatalog.field(e.getValue(), "materialName"))));
            }
            for (Set<Item> items : MetalCatalog.tinkersItems(loader).values()) usedItems.addAll(items);
        } catch (ClassNotFoundException e) {
            return;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Could not read Tinkers' Construct's materials", e);
            return;
        }
        // materials other add-ons are adding in this same IMC round
        for (var message : FMLInterModComms.mcc$pending(TINKERS)) {
            if (!message.isNBTMessage() || !message.key.equals("addMaterial")) continue;
            NBTTagCompound tag = message.getNBTValue();
            usedIds.add(tag.getInteger("Id"));
            usedNames.add(key(tag.getString("Name")));
        }
        List<String> added = new ArrayList<>();
        for (Metal m : MetalCatalog.collect(false).values()) {
            if (usedNames.contains(key(m.name)) || !MetalCatalog.toolWorthy(m)) continue;
            m.items.removeIf(usedItems::contains);
            if (m.items.isEmpty()) continue;
            int id = id(m.name, usedIds);
            usedIds.add(id);
            MetalCatalog.Stats s = m.stats;
            String name = MetalCatalog.title(m.name);
            NBTTagCompound material = new NBTTagCompound();
            material.setInteger("Id", id);
            material.setString("Name", name);
            material.setInteger("HarvestLevel", s.harvestLevel());
            material.setInteger("Durability", Math.max(1, s.uses()));
            // Tinkers' own scale: mining speed in hundredths (iron 600), the head's attack bonus (iron 2)
            material.setInteger("MiningSpeed", Math.max(100, Math.round(s.speed() * 100.0F)));
            material.setInteger("Attack", Math.max(0, Math.round(s.damage())));
            material.setFloat("HandleModifier", m.gem ? 1.0F : 1.2F);
            material.setInteger("Reinforced", Math.max(0, s.harvestLevel() - 2));
            material.setString("Style", "");
            material.setInteger("Color", MetalCatalog.colorOf(m, Map.of()) & 0xFFFFFF);
            // part names read "material.<key>" (and "material.<key>.display"): a 1.7.10 add-on ships them in its lang file
            String langKey = "material." + m.name;
            material.setString("localizationString", langKey);
            legacyconnector.v1_7_10.cpw.mods.fml.common.registry.LanguageRegistry.instance().addStringLocalization(langKey, "en_US", name);
            FMLInterModComms.sendMessage(TINKERS, "addMaterial", material);
            SENT.put(id, m);

            Fluid molten = molten(m.name);
            boolean firstItem = true;
            for (Item item : m.items) {
                ItemStack stack = ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(item));
                NBTTagCompound part = new NBTTagCompound();
                part.setInteger("MaterialId", id);
                part.setTag("Item", stack.writeToNBT(new NBTTagCompound()));
                part.setInteger("Value", 2);
                FMLInterModComms.sendMessage(TINKERS, "addPartBuilderMaterial", part);
                if (molten != null && firstItem) melting(smeltery, m, stack, molten, s);
                firstItem = false;
            }
            if (molten != null) {
                NBTTagCompound casting = new NBTTagCompound();
                casting.setInteger("MaterialId", id);
                casting.setString("FluidName", molten.getName());
                casting.setInteger("Amount", 144);
                FMLInterModComms.sendMessage(TINKERS, "addPartCastingMaterial", casting);
            }
            added.add(name + " #" + id + " (" + s.source() + (molten != null ? ", cast from " + molten.getName() : "") + ")");
        }
        if (!added.isEmpty()) LOG.info("Adding {} Tinkers' Construct materials for other mods' metals and gems: {}", added.size(), added);
    }

    /** The ingot melts into the metal's fluid when nothing melts it yet (rendered in the smeltery as the metal's storage block). */
    private static void melting(Class<?> smeltery, Metal m, ItemStack ingot, Fluid molten, MetalCatalog.Stats s) {
        try {
            if (smeltery.getMethod("getSmelteryResult", ItemStack.class).invoke(null, ingot) != null) return;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return;
        }
        ItemStack block = storageBlock(m.name);
        if (block == null) return;
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("FluidName", molten.getName());
        tag.setInteger("Amount", 144);
        tag.setInteger("Temperature", 400 + 100 * s.harvestLevel());
        tag.setTag("Item", ingot.writeToNBT(new NBTTagCompound()));
        tag.setTag("Block", block.writeToNBT(new NBTTagCompound()));
        FMLInterModComms.sendMessage(TINKERS, "addSmelteryMelting", tag);
    }

    /** The metal's storage block ({@code blockTin}, a modern {@code tin_block}), shown in the smeltery while the ingot melts. */
    private static ItemStack storageBlock(String name) {
        try {
            String ore = "block" + Character.toUpperCase(name.charAt(0)) + camel(name.substring(1));
            for (ItemStack s : legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOres(ore)) {
                if (s != null && s.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock) {
                    return new ItemStack(s.getItem(), 1, s.getItemDamage() == 32767 ? 0 : s.getItemDamage());
                }
            }
        } catch (RuntimeException | LinkageError ignored) {
            // look among modern blocks
        }
        for (var id : BuiltInRegistries.ITEM.keySet()) {
            if (!id.getPath().equals(name + "_block") && !id.getPath().equals("block_of_" + name)) continue;
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item instanceof net.minecraft.world.item.BlockItem) return ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(item));
        }
        return null;
    }

    /** A molten fluid of the metal under the names Tinkers and other mods use. */
    private static Fluid molten(String name) {
        String plain = name.replace("_", "");
        for (String candidate : new String[] {name + ".molten", plain + ".molten", "molten_" + name, "molten" + plain, name + "_molten", "molten." + name}) {
            try {
                Fluid f = FluidRegistry.getFluid(candidate);
                if (f != null) return f;
            } catch (RuntimeException | LinkageError ignored) {
                // next name
            }
        }
        return null;
    }

    /** A stable id for a material name: hashed into 1000-9999, probing past taken ids. */
    private static int id(String name, Set<Integer> used) {
        CRC32 crc = new CRC32();
        crc.update(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        int id = 1000 + (int) (crc.getValue() % 9000);
        while (used.contains(id)) id = id >= 9999 ? 1000 : id + 1;
        return id;
    }

    private static String key(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static String camel(String snake) {
        StringBuilder sb = new StringBuilder();
        boolean up = false;
        for (char c : snake.toCharArray()) {
            if (c == '_') {
                up = true;
                continue;
            }
            sb.append(up ? Character.toUpperCase(c) : c);
            up = false;
        }
        return sb.toString();
    }
}
