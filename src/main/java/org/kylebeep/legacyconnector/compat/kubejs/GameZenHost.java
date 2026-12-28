package org.kylebeep.legacyconnector.compat.kubejs;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import org.kylebeep.legacyconnector.core.scripts.ScriptRecipeJson;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** {@link ZenHost} on the running game: the layer's item lookups (as the data path), ore tags, the legacy ore dictionaries and mods. */
final class GameZenHost implements ZenHost {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ZenScript");

    @Override
    public String modernItemId(String version, String name, int meta) {
        return ScriptRecipeJson.game(version).modernId(name, meta);
    }

    @Override
    public String oreTag(String ore) {
        // OreDictBridge encodes every character a tag path cannot hold, so any ore name has its tag ("mod:machineFrame" included)
        return ScriptRecipeJson.game("1.7.10").tag(ore).toString();
    }

    @Override
    public List<ItemRef> oreItems(String version, String ore) {
        Set<String> ids = new LinkedHashSet<>();
        try {
            if (version.startsWith("1.7")) {
                for (var stack : legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOres(ore)) {
                    ItemStack modern = stack.mcc$modern();
                    if (!modern.isEmpty()) ids.add(BuiltInRegistries.ITEM.getKey(modern.getItem()).toString());
                }
            } else if (version.startsWith("1.12")) {
                for (var stack : legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.getOres(ore)) {
                    ItemStack modern = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack);
                    if (!modern.isEmpty()) ids.add(BuiltInRegistries.ITEM.getKey(modern.getItem()).toString());
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // no legacy ore dictionary of that version: the tag below
        }
        try {
            var tag = BuiltInRegistries.ITEM.get(TagKey.create(Registries.ITEM, Identifier.parse(oreTag(ore))));
            tag.ifPresent(set -> set.forEach(h -> ids.add(BuiltInRegistries.ITEM.getKey(h.value()).toString())));
        } catch (RuntimeException e) {
            // tags not bound yet
        }
        List<ItemRef> out = new ArrayList<>();
        for (String id : ids) out.add(new ItemRef(id, 0));
        return out;
    }

    @Override
    public Object itemProperty(String version, String name, int meta, String property) {
        String id = modernItemId(version, name, meta);
        if (id == null) return null;
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
        if (item == Items.AIR) return null;
        ItemStack stack = new ItemStack(item);
        return switch (property) {
            case "displayName" -> stack.getHoverName().getString();
            case "name" -> item.getDescriptionId();
            case "maxStackSize" -> stack.getMaxStackSize();
            case "maxDamage" -> stack.getMaxDamage();
            case "damageable" -> stack.isDamageableItem();
            case "ores" -> {
                List<String> ores = new ArrayList<>();
                item.builtInRegistryHolder().tags().forEach(t -> ores.add(t.location().toString()));
                yield ores;
            }
            default -> null;
        };
    }

    @Override
    public List<ItemRef> itemsByRegex(String regex) {
        List<ItemRef> out = new ArrayList<>();
        Pattern p;
        try {
            p = Pattern.compile(regex);
        } catch (PatternSyntaxException e) {
            return out;
        }
        for (Identifier id : BuiltInRegistries.ITEM.keySet()) {
            if (p.matcher(id.toString()).matches()) out.add(new ItemRef(id.toString(), 0));
        }
        return out;
    }

    @Override
    public boolean legacyBlock(String version, String name) {
        return org.kylebeep.legacyconnector.core.scripts.ScriptLegacyProperties.hostedBlock(version, name);
    }

    @Override
    public boolean legacyFluid(String version, String liquid) {
        return org.kylebeep.legacyconnector.core.scripts.ScriptLegacyProperties.hostedFluid(version, liquid);
    }

    @Override
    public boolean modLoaded(String id) {
        if (id == null || id.isEmpty()) return false;
        try {
            if (org.kylebeep.legacyconnector.core.LegacyMods.byLegacyId(id) != null) return true;
        } catch (RuntimeException | LinkageError ignored) {
            // no legacy mods
        }
        ModList list = ModList.get();
        return list != null && (list.isLoaded(id) || list.isLoaded(id.toLowerCase(Locale.ROOT)));
    }

    @Override
    public List<String> loadedMods() {
        Set<String> out = new LinkedHashSet<>();
        try {
            for (var m : org.kylebeep.legacyconnector.core.LegacyMods.all()) {
                if (m.container != null) out.add(m.container.getModId());
            }
        } catch (RuntimeException | LinkageError ignored) {
            // no legacy mods
        }
        ModList list = ModList.get();
        if (list != null) list.getMods().forEach(m -> out.add(m.getModId()));
        return new ArrayList<>(out);
    }

    @Override
    public boolean liquidExists(String name) {
        Identifier id = Identifier.tryParse(name.indexOf(':') < 0 ? "minecraft:" + name.toLowerCase(Locale.ROOT) : name);
        if (id != null && BuiltInRegistries.FLUID.containsKey(id)) return true;
        try {
            return legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry.getFluid(name) != null;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    @Override
    public ScriptRecipeJson.TagForm tagged(String version, String name, int meta, java.util.Map<String, Object> tag) {
        return org.kylebeep.legacyconnector.core.scripts.ScriptStacks.tagged(version, name, meta, tag);
    }

    @Override
    public String fluidId(String version, String liquid) {
        return org.kylebeep.legacyconnector.core.scripts.ScriptStacks.fluid(version, liquid);
    }

    @Override
    public List<String> oreNames(String version) {
        try {
            if (version.startsWith("1.7")) return List.of(legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOreNames());
            if (version.startsWith("1.12")) return List.of(legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.getOreNames());
        } catch (RuntimeException | LinkageError e) {
            // no legacy ore dictionary of that version
        }
        return List.of();
    }

    @Override
    public int enchantmentId(String version, String name) {
        try {
            if (version.startsWith("1.12")) {
                var e = legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.getEnchantmentByLocation(name);
                if (e != null) return legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.getEnchantmentID(e);
            }
        } catch (RuntimeException | LinkageError e) {
            // not a 1.12 enchantment
        }
        return ZEnchantment.vanillaId(name);
    }

    @Override
    public String entityId(String version, String name) {
        if (version.startsWith("1.12")) {
            try {
                // the legacy entity's class, then the modern type the layer registered for it (ids that collided carry a suffix)
                var cls = legacyconnector.v1_12_2.net.minecraft.entity.EntityList.getClass(
                        new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(name));
                if (cls != null) {
                    for (var type : org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.allTypes()) {
                        var info = org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.info(type);
                        if (info != null && info.legacyClass() == cls) return info.id().toString();
                    }
                }
            } catch (RuntimeException | LinkageError e) {
                // not a 1.12 entity: the names below
            }
        }
        String full = name.indexOf(':') < 0 ? "minecraft:" + name : name;
        int colon = full.indexOf(':');
        List<String> candidates = List.of(full.toLowerCase(Locale.ROOT),
                org.kylebeep.legacyconnector.core.Ids.modernModId(full.substring(0, colon)) + ":"
                        + org.kylebeep.legacyconnector.core.Ids.normalizePath(full.substring(colon + 1)).replace('/', '_'));
        for (String c : candidates) {
            Identifier id = Identifier.tryParse(c);
            if (id != null && BuiltInRegistries.ENTITY_TYPE.containsKey(id)) return id.toString();
        }
        return null;
    }

    @Override
    public ChestTable chestTable(String category) {
        try {
            Identifier table = org.kylebeep.legacyconnector.v1_7_10.bridge.ChestLootBridge1710.tableFor(category);
            if (table == null) return null;
            var info = legacyconnector.v1_7_10.net.minecraftforge.common.ChestGenHooks.getInfo(category);
            double rolls = info == null ? 1.0 : (info.getMin() + info.getMax()) / 2.0;
            return new ChestTable(table.toString(), Math.max(1.0, rolls));
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    @Override
    public void log(String level, String message) {
        switch (level) {
            case "error" -> LOG.error(message);
            case "warn" -> LOG.warn(message);
            default -> LOG.info(message);
        }
    }
}
