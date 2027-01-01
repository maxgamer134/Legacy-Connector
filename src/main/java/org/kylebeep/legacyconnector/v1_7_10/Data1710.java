package org.kylebeep.legacyconnector.v1_7_10;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;

/**
 * Generated data for 1.7.10 content (recipes and ore dictionary tags are the recipe pack: {@code RecipeBridge}): mining tags derived from legacy
 * {@code setHarvestLevel(tool, level)} so modern tools mine legacy blocks at the right speed and only drop items
 * when the legacy harvest level is met.
 */
public final class Data1710 implements GeneratedPack.Contributor {
    private static final String[] TIERS = {null, "minecraft:needs_stone_tool", "minecraft:needs_iron_tool", "minecraft:needs_diamond_tool"};

    @Override
    public void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA) return;
        org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.warmProviders();
        org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyBiomes.contribute(out);
        org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyWorldPresets.contributeData(out);
        org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyEntitySpawns.contribute(out);
        org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyBiomes.contributeReplaced(out);
        org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyBiomes.contributeClimates(out);
        org.kylebeep.legacyconnector.v1_7_10.bridge.Records1710.contribute(out);
        org.kylebeep.legacyconnector.v1_7_10.bridge.Paintings1710.data(out);
        org.kylebeep.legacyconnector.v1_7_10.adapter.ArmorDye1710.contribute(out);
        org.kylebeep.legacyconnector.v1_7_10.bridge.Enchantments1710.contribute(out);
        org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.contribute(out);
        if (org.kylebeep.legacyconnector.core.NativeMods.isLoaded("curios")) org.kylebeep.legacyconnector.compat.curios.CuriosBaubles.data(out);
        Map<String, Set<String>> tags = new LinkedHashMap<>();
        for (Block b : BlockBridge.modBlocks()) {
            if (b.mcc$modern == null) continue;
            tagBlock(b, BuiltInRegistries.BLOCK.getKey(b.mcc$modern).toString(), deepId(b), 0, tags);
            boolean leaves = isLeaves(b);
            // leaf blocks are in minecraft:leaves, which the heightmap of ground-finding legacy code (getTopSolidOrLiquidBlock) skips:
            // without it trees of mods were planted on the canopies of other trees (ExtrabiomesXL, #357)
            if (leaves) tags.computeIfAbsent("minecraft:leaves", k -> new LinkedHashSet<>()).add(BuiltInRegistries.BLOCK.getKey(b.mcc$modern).toString());
            // mods' tracks are modern rails (LegacyRailBlockAdapter): in minecraft:rails, which minecarts, dispensers and other mods look for
            boolean track = b.mcc$modern instanceof net.minecraft.world.level.block.BaseRailBlock;
            if (track) tags.computeIfAbsent("minecraft:rails", k -> new LinkedHashSet<>()).add(BuiltInRegistries.BLOCK.getKey(b.mcc$modern).toString());
            // blocks drawn as fences are fences for leads and their knots, which asked for that render type (1.7.10 ItemLead, EntityLeashKnot)
            boolean fence = isFence(b);
            if (fence) tags.computeIfAbsent("minecraft:fences", k -> new LinkedHashSet<>()).add(BuiltInRegistries.BLOCK.getKey(b.mcc$modern).toString());
            boolean crop = keepsFarmland(b);
            if (crop) org.kylebeep.legacyconnector.core.pack.FarmlandPlants.add(tags, BuiltInRegistries.BLOCK.getKey(b.mcc$modern).toString());
            // flattened subtype blocks (BlockFlattening1710): the harvest tool of their own metadata
            if (b.mcc$modern instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter a) {
                for (var member : a.members()) {
                    if (leaves) tags.computeIfAbsent("minecraft:leaves", k -> new LinkedHashSet<>()).add(BuiltInRegistries.BLOCK.getKey(member.block()).toString());
                    if (track) tags.computeIfAbsent("minecraft:rails", k -> new LinkedHashSet<>()).add(BuiltInRegistries.BLOCK.getKey(member.block()).toString());
                    if (fence) tags.computeIfAbsent("minecraft:fences", k -> new LinkedHashSet<>()).add(BuiltInRegistries.BLOCK.getKey(member.block()).toString());
                    if (crop) org.kylebeep.legacyconnector.core.pack.FarmlandPlants.add(tags, BuiltInRegistries.BLOCK.getKey(member.block()).toString());
                    try {
                        tagBlock(b, BuiltInRegistries.BLOCK.getKey(member.block()).toString(), null, member.keyMeta(), tags);
                    } catch (RuntimeException | LinkageError e) {
                        // a harvest rule that needs a world: the subtype block has no tool tags
                    }
                }
                if (a.deepVariant() != null) {
                    for (var member : a.deepVariant().members()) {
                        try {
                            tagBlock(b, BuiltInRegistries.BLOCK.getKey(member.block()).toString(), null, member.keyMeta(), tags);
                        } catch (RuntimeException | LinkageError e) {
                            // as above
                        }
                    }
                }
            }
        }
        for (var e : tags.entrySet()) {
            String[] rl = e.getKey().split(":");
            JsonObject json = new JsonObject();
            json.addProperty("replace", false);
            JsonArray values = new JsonArray();
            e.getValue().forEach(values::add);
            json.add("values", values);
            byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
            out.put("data/" + rl[0] + "/tags/block/" + rl[1] + ".json", () -> bytes);
        }
        itemTags(out);
        org.kylebeep.legacyconnector.v1_7_10.bridge.CommonTags1710.contribute(out);
        org.kylebeep.legacyconnector.compat.backport.BackportLists.data(out);
        org.kylebeep.legacyconnector.compat.bettercombat.BetterCombatWeapons1710.contribute(out);
    }

    /**
     * The item kind tags of legacy tools, weapons and armor ({@code minecraft:pickaxes}, {@code minecraft:enchantable/mining}, ...). Modern
     * enchantments list the items they apply to by these tags: without them no legacy tool could take Fortune, Efficiency, Sharpness or
     * Unbreaking (the enchanting table offered nothing, anvils and {@code /enchant} refused). The kind comes from the legacy class
     * ({@code ItemSword}, {@code ItemArmor}, {@code ItemBow}, ...) or, for a tool of its own class, from the tool classes it declares with
     * {@code setHarvestLevel}; any other damageable item that has an enchantability takes the durability enchantments.
     */
    private static void itemTags(Map<String, Supplier<byte[]>> out) {
        Map<String, Set<String>> tags = new LinkedHashMap<>();
        for (net.minecraft.world.item.Item modern : BuiltInRegistries.ITEM) {
            if (!(modern instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter holder)) continue;
            if (!(holder.legacyItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.Item item)) continue;
            Set<String> groups;
            try {
                groups = itemGroups(item);
            } catch (RuntimeException | LinkageError e) {
                continue; // a mod's tool that needs a world or a stack to say what it is
            }
            String id = BuiltInRegistries.ITEM.getKey(modern).toString();
            for (String g : groups) tags.computeIfAbsent(g, k -> new LinkedHashSet<>()).add(id);
            if (beaconPayment(item, modern)) tags.computeIfAbsent("minecraft:beacon_payment_items", k -> new LinkedHashSet<>()).add(id);
        }
        // the items of mods' tracks, as vanilla's rails are in the item tag minecraft:rails
        for (net.minecraft.world.item.Item modern : BuiltInRegistries.ITEM) {
            if (modern instanceof net.minecraft.world.item.BlockItem bi && bi.getBlock() instanceof net.minecraft.world.level.block.BaseRailBlock
                    && bi.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter) {
                tags.computeIfAbsent("minecraft:rails", k -> new LinkedHashSet<>()).add(BuiltInRegistries.ITEM.getKey(modern).toString());
            }
        }
        for (var e : tags.entrySet()) {
            String[] rl = e.getKey().split(":");
            JsonObject json = new JsonObject();
            json.addProperty("replace", false);
            JsonArray values = new JsonArray();
            e.getValue().forEach(values::add);
            json.add("values", values);
            byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
            out.put("data/" + rl[0] + "/tags/item/" + rl[1] + ".json", () -> bytes);
        }
    }

    /** The beacon's payment slot asked the item (Forge); the modern one asks a tag. */
    static boolean beaconPayment(legacyconnector.v1_7_10.net.minecraft.item.Item item, net.minecraft.world.item.Item modern) {
        try {
            return item.isBeaconPayment(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(modern)));
        } catch (RuntimeException | LinkageError e) {
            return false; // an item that needs a world or stack data to say so
        }
    }

    private static Set<String> itemGroups(legacyconnector.v1_7_10.net.minecraft.item.Item item) {
        Set<String> g = new LinkedHashSet<>();
        if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemSword) {
            g.add("minecraft:swords");
            g.add("minecraft:enchantable/sword");
            g.add("minecraft:enchantable/weapon");
            g.add("minecraft:enchantable/sharp_weapon");
            g.add("minecraft:enchantable/fire_aspect");
        } else if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemArmor armor) {
            String slot = switch (armor.armorType) {
                case 0 -> "head";
                case 1 -> "chest";
                case 2 -> "leg";
                case 3 -> "foot";
                default -> null;
            };
            if (slot != null) {
                g.add("minecraft:" + slot + "_armor");
                g.add("minecraft:enchantable/" + slot + "_armor");
                g.add("minecraft:enchantable/armor");
                g.add("minecraft:enchantable/equippable");
            }
        } else if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBow) {
            g.add("minecraft:enchantable/bow");
        } else if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemFishingRod) {
            g.add("minecraft:enchantable/fishing");
        } else if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemShears) {
            g.add("minecraft:enchantable/mining");
        } else {
            Set<String> classes = new LinkedHashSet<>(item.getToolClasses(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, 0)));
            if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemPickaxe) classes.add("pickaxe");
            if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemAxe) classes.add("axe");
            if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemSpade) classes.add("shovel");
            if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemHoe) classes.add("hoe");
            for (String c : classes) {
                String kind = switch (c) {
                    case "pickaxe" -> "minecraft:pickaxes";
                    case "axe" -> "minecraft:axes";
                    case "shovel" -> "minecraft:shovels";
                    case "hoe" -> "minecraft:hoes";
                    default -> null;
                };
                if (kind == null) continue;
                g.add(kind);
                g.add("minecraft:enchantable/mining");
                g.add("minecraft:enchantable/mining_loot");
                if (c.equals("axe")) {
                    g.add("minecraft:enchantable/weapon");
                    g.add("minecraft:enchantable/sharp_weapon");
                }
            }
        }
        if (item.isDamageable() && (!g.isEmpty() || item.getItemEnchantability() > 0)) g.add("minecraft:enchantable/durability");
        return g;
    }

    /** 1.7.10's {@code BlockFarmland.func_149822_e}: an {@code IPlantable} that farmland sustains. */
    static boolean keepsFarmland(Block b) {
        return b instanceof legacyconnector.v1_7_10.net.minecraftforge.common.IPlantable plant && org.kylebeep.legacyconnector.core.pack.FarmlandPlants.keeps(
                (field, soil) -> {
                    var world = org.kylebeep.legacyconnector.v1_7_10.bridge.BlockAccessView.of(field);
                    return world.getBlock(soil.getX(), soil.getY(), soil.getZ()).canSustainPlant(world, soil.getX(), soil.getY(), soil.getZ(),
                            legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UP, plant);
                });
    }

    /** Whether 1.7.10 took the block for a fence where leads are concerned: render type 11. */
    static boolean isFence(Block b) {
        try {
            return b.getRenderType() == 11;
        } catch (RuntimeException | LinkageError e) {
            return false; // a render id the mod only knows on a client
        }
    }

    /** The mineable and tool tier tags of one modern block of a legacy block, from the legacy harvest rule of {@code meta}. */
    private static void tagBlock(Block b, String id, String deepId, int meta, Map<String, Set<String>> tags) {
        try {
            materialTags(b.getMaterial(), id, deepId, tags);
        } catch (RuntimeException | LinkageError e) {
            // a mod material the shim cannot build: no material tool tags
        }
        {
            String tool = b.getHarvestTool(meta);
            int level = b.getHarvestLevel(meta);
            if (tool == null) {
                // Legacy blocks without a declared tool fell back to material rules: rock/iron need a pickaxe.
                if (!b.getMaterial().isToolNotRequired()) tool = "pickaxe";
                else return;
            }
            String mineable = switch (tool) {
                case "pickaxe" -> "minecraft:mineable/pickaxe";
                case "axe" -> "minecraft:mineable/axe";
                case "shovel" -> "minecraft:mineable/shovel";
                case "hoe" -> "minecraft:mineable/hoe";
                default -> null;
            };
            if (mineable != null) {
                Set<String> set = tags.computeIfAbsent(mineable, k -> new LinkedHashSet<>());
                set.add(id);
                if (deepId != null) set.add(deepId);
            }
            if (level >= 1) {
                Set<String> set = tags.computeIfAbsent(TIERS[Math.min(level, 3)], k -> new LinkedHashSet<>());
                set.add(id);
                if (deepId != null) set.add(deepId);
            }
        }
    }

    /**
     * The tools 1.7.10 sped up by the block's material, whatever harvest tool the block declared: {@code ItemAxe.func_150893_a} on wood,
     * plants and vine, {@code ItemPickaxe} on rock, iron and anvil, {@code ItemSword} (1.5x) on plants, vine, coral, leaves and gourd.
     * A wood block that never called {@code setHarvestLevel("axe")} was still mined fast with an axe; without the tag a modern axe
     * mines it at hand speed. Only speed: none of these tags makes a tool required.
     */
    private static void materialTags(legacyconnector.v1_7_10.net.minecraft.block.material.Material m, String id, String deepId, Map<String, Set<String>> tags) {
        if (m == null) return;
        String mineable = m == Material.wood || m == Material.plants || m == Material.vine ? "minecraft:mineable/axe"
                : m == Material.rock || m == Material.iron || m == Material.anvil ? "minecraft:mineable/pickaxe" : null;
        boolean sword = m == Material.plants || m == Material.vine || m == Material.coral || m == Material.leaves || m == Material.gourd;
        for (String tag : new String[] {mineable, sword ? net.minecraft.tags.BlockTags.SWORD_EFFICIENT.location().toString() : null}) {
            if (tag == null) continue;
            Set<String> set = tags.computeIfAbsent(tag, k -> new LinkedHashSet<>());
            set.add(id);
            if (deepId != null) set.add(deepId);
        }
    }

    /** A BlockLeaves subclass or a block of the leaves material. */
    public static boolean isLeaves(Block b) {
        if (b instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockLeaves) return true;
        try {
            return b.getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.leaves;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static String deepId(Block b) {
        if (!(b.mcc$modern instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter a) || a.deepVariant() == null) return null;
        return BuiltInRegistries.BLOCK.getKey(a.deepVariant().block()).toString();
    }

    @Override
    public String toString() {
        return "1.7.10 data";
    }
}
