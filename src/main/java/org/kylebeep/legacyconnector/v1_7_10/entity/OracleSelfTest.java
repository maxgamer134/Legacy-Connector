package org.kylebeep.legacyconnector.v1_7_10.entity;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Differential test of the shim's vanilla objects against the real 1.7.10 classes (part "oracle"). The oracle jar
 * (tools/dev/oracle/build_oracle.sh) carries 1.7.10's own block, item and tile entity classes, translated by the loader like any mod and
 * registered by 1.7.10's own registration code ({@code lcoracle.Registry}); each answers the same questions as the shim's object of the same
 * name, with the same arguments, in the same world. Every difference is logged as {@code ORACLE MISMATCH <kind> <name> <query>: 1.7.10=..
 * shim=..}; differences that are intended (the modern game's values) are listed in {@code legacyconnector/oracle-allow.txt}. Without the
 * oracle jar the test does nothing.
 */
public final class OracleSelfTest {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Oracle");
    private static final int START_TICK = 40;
    private static ClassLoader loader;
    private static int ticks;
    private static boolean done;

    private OracleSelfTest() {}

    public static void register() {
        if (!org.kylebeep.legacyconnector.core.flags.SelfTests.on("oracle")) return;
        loader = Thread.currentThread().getContextClassLoader();
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (done || ++ticks < START_TICK) return;
            done = true;
            try {
                run(e.getServer());
            } catch (Throwable t) {
                LOG.error("ORACLE SELF TEST failed", t);
            }
        });
    }

    // ------------------------------------------------------------------ comparison

    private record Mismatch(String line, boolean allowed) {}

    private static final List<Mismatch> MISMATCHES = new ArrayList<>();
    private static List<Pattern> allow;
    private static int compared;
    /** Oracle objects to their registry names (they are not in the game's registries). */
    private static final Map<Object, String> ORACLE_NAMES = new IdentityHashMap<>();
    private static Object oracleSelf, shimSelf, oracleSelfItem, shimSelfItem;

    private static void check(String kind, String name, String query, Supplier<Object> oracle, Supplier<Object> shim) {
        String a = value(oracle, true), b = value(shim, false);
        compared++;
        if (a.equals(b)) return;
        String line = kind + " " + name + " " + query + ": 1.7.10=" + a + " shim=" + b;
        boolean allowed = false;
        for (Pattern p : allow) {
            if (p.matcher(line).find()) {
                allowed = true;
                break;
            }
        }
        MISMATCHES.add(new Mismatch(line, allowed));
    }

    private static String value(Supplier<Object> s, boolean oracle) {
        try {
            return norm(s.get(), oracle);
        } catch (Throwable t) {
            return "THROWS " + t.getClass().getSimpleName();
        }
    }

    private static String norm(Object v, boolean oracle) {
        if (v == null) return oracle && oracleSelfItem == null && shimSelf instanceof Block ? "null" : "null";
        if (v == (oracle ? oracleSelf : shimSelf)) return "<self>";
        // the oracle's own item for the block, or the game's (1.7.10's slabs drop Item.getItemFromBlock(Blocks.stone_slab): the game's)
        if (v instanceof Item && (v == oracleSelfItem && oracleSelfItem != null || v == shimSelfItem && shimSelfItem != null)) return "<item of self>";
        if (v instanceof Block b) return "block:" + blockName(b);
        if (v instanceof Item i) return "item:" + itemName(i);
        if (v instanceof ItemStack s) return (s.getItem() == null ? "null" : norm(s.getItem(), oracle)) + "x" + ItemStack.mcc$get$stackSize(s) + "@" + s.getItemDamage();
        if (v instanceof legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB bb) {
            return String.format(java.util.Locale.ROOT, "[%.3f %.3f %.3f %.3f %.3f %.3f]", bb.minX - bx, bb.minY - by, bb.minZ - bz, bb.maxX - bx, bb.maxY - by, bb.maxZ - bz);
        }
        if (v instanceof Float || v instanceof Double) return String.format(java.util.Locale.ROOT, "%.4f", ((Number) v).doubleValue());
        if (v instanceof legacyconnector.v1_7_10.net.minecraft.block.material.Material m) return "material:" + staticName(legacyconnector.v1_7_10.net.minecraft.block.material.Material.class, m);
        if (v instanceof legacyconnector.v1_7_10.net.minecraft.block.material.MapColor c) return "mapColor:" + c.colorIndex;
        if (v instanceof Block.SoundType st) return "sound:" + st.soundName;
        if (v instanceof legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs t) return "tab:" + t.getTabLabel();
        if (v instanceof Enum<?> e) return e.name();
        if (v instanceof int[] arr) return java.util.Arrays.toString(arr);
        if (v instanceof List<?> l) {
            StringBuilder sb = new StringBuilder("[");
            for (Object o : l) sb.append(sb.length() > 1 ? ", " : "").append(norm(o, oracle));
            return sb.append("]").toString();
        }
        return String.valueOf(v);
    }

    private static final Map<Object, String> STATIC_NAMES = new IdentityHashMap<>();

    private static String staticName(Class<?> owner, Object value) {
        if (STATIC_NAMES.isEmpty() || !STATIC_NAMES.containsKey(value)) {
            for (var f : owner.getFields()) {
                if (!java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                try {
                    Object o = f.get(null);
                    if (o != null) STATIC_NAMES.putIfAbsent(o, f.getName());
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    // skip
                }
            }
        }
        return STATIC_NAMES.getOrDefault(value, value.getClass().getSimpleName());
    }

    private static String blockName(Block b) {
        String o = ORACLE_NAMES.get(b);
        if (o != null) return o;
        String n = Block.blockRegistry.getNameForObject(b);
        return n != null ? n : b.getClass().getSimpleName();
    }

    private static String itemName(Item i) {
        String o = ORACLE_NAMES.get(i);
        if (o != null) return o;
        String n = Item.itemRegistry.getNameForObject(i);
        return n != null ? n : i.getClass().getSimpleName();
    }

    private static Object field(Object o, String name) {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
            try {
                var f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(o);
            } catch (NoSuchFieldException e) {
                // up
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
        throw new IllegalStateException("no field " + name);
    }

    // ------------------------------------------------------------------ the run

    private static int bx, by, bz;

    @SuppressWarnings("unchecked")
    private static void run(MinecraftServer server) throws Exception {
        Class<?> registry;
        try {
            registry = Class.forName("lcoracle.Registry", true, loader);
        } catch (ClassNotFoundException e) {
            LOG.info("ORACLE SELF TEST skipped: no oracle jar (tools/dev/oracle/build_oracle.sh) in mods/1.7.10");
            return;
        }
        allow = new ArrayList<>();
        try (var in = OracleSelfTest.class.getResourceAsStream("/legacyconnector/oracle-allow.txt")) {
            if (in != null) {
                for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                    line = line.strip();
                    if (!line.isEmpty() && !line.startsWith("#")) allow.add(Pattern.compile(line));
                }
            }
        }
        registry.getMethod("run").invoke(null);
        var blocks = (OracleRegistry.Store) registry.getField("blocks").get(null);
        var items = (OracleRegistry.Store) registry.getField("items").get(null);
        blocks.byName.forEach((k, v) -> ORACLE_NAMES.put(v, k));
        items.byName.forEach((k, v) -> ORACLE_NAMES.putIfAbsent(v, k));

        ServerLevel level = server.overworld();
        World world = World.mcc$wrap(level);
        var spawn = level.getRespawnData().pos();
        bx = spawn.getX();
        bz = spawn.getZ();
        by = (level.getMaxY() + 1) - 40;

        int blockCount = 0, itemCount = 0, tileCount = 0;
        for (var e : blocks.byName.entrySet()) {
            if (!(e.getValue() instanceof Block oracle)) continue;
            Block shim = Block.getBlockFromName(e.getKey());
            if (shim == null || shim == legacyconnector.v1_7_10.net.minecraft.init.Blocks.air && !e.getKey().equals("minecraft:air")) {
                MISMATCHES.add(new Mismatch("block " + e.getKey() + " missing in the shim", false));
                continue;
            }
            blockCount++;
            compareBlock(e.getKey(), oracle, shim, world);
        }
        for (var e : items.byName.entrySet()) {
            if (!(e.getValue() instanceof Item oracle)) continue;
            Object o = Item.itemRegistry.getObject(e.getKey());
            if (!(o instanceof Item shim)) {
                MISMATCHES.add(new Mismatch("item " + e.getKey() + " missing in the shim", false));
                continue;
            }
            itemCount++;
            compareItem(e.getKey(), oracle, shim);
        }
        tileCount = compareTiles(world);
        writeTable(server, blocks, items);

        int allowed = 0;
        StringBuilder report = new StringBuilder();
        for (Mismatch m : MISMATCHES) {
            if (m.allowed) allowed++;
            report.append(m.allowed ? "ALLOWED " : "").append(m.line).append('\n');
        }
        int shown = 0;
        for (Mismatch m : MISMATCHES) {
            if (m.allowed) continue;
            if (shown++ < 500) LOG.info("ORACLE MISMATCH {}", m.line);
        }
        try {
            Files.writeString(server.getServerDirectory().resolve("oracle-report.txt"), report.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.warn("oracle report not written: {}", e.toString());
        }
        LOG.info("ORACLE SELF TEST: {} blocks, {} items, {} tile entities, {} answers compared; {} mismatches ({} allowed); report oracle-report.txt",
                blockCount, itemCount, tileCount, compared, MISMATCHES.size() - allowed, allowed);
    }

    /**
     * The 1.7.10 values of every vanilla block and item, as the shim's table src/main/resources/legacyconnector/v1_7_10/vanilla-objects.tsv
     * holds them (VanillaObjects1710): copy the file there after a change of what the table records.
     */
    private static void writeTable(MinecraftServer server, OracleRegistry.Store blocks, OracleRegistry.Store items) {
        StringBuilder sb = new StringBuilder();
        sb.append("# What 1.7.10's own vanilla blocks and items held (VanillaObjects1710), written by the vanilla oracle (OracleSelfTest).\n");
        sb.append("# block name hardness resistance light opacity slipperiness sound material tab neighborBrightness randomTicks mapColor[meta] damageDropped[meta] itemDropped[meta] quantityDropped opaqueCube normalBlock renderType renderPass\n");
        sb.append("# item name tab full3D enchantability rarity[meta]\n");
        for (var e : blocks.byName.entrySet()) {
            if (!(e.getValue() instanceof Block b)) continue;
            try {
                StringBuilder colors = new StringBuilder(), damage = new StringBuilder();
                for (int m = 0; m < 16; m++) {
                    var c = b.getMapColor(m);
                    colors.append(m > 0 ? "," : "").append(c == null ? 0 : c.colorIndex);
                    damage.append(m > 0 ? "," : "").append(b.damageDropped(m));
                }
                sb.append("block\t").append(e.getKey())
                        .append('\t').append(field(b, "blockHardness")).append('\t').append(field(b, "blockResistance"))
                        .append('\t').append(field(b, "lightValue")).append('\t').append(field(b, "lightOpacity"))
                        .append('\t').append(field(b, "slipperiness"))
                        .append('\t').append(fieldName(Block.class, field(b, "stepSound")))
                        .append('\t').append(fieldName(legacyconnector.v1_7_10.net.minecraft.block.material.Material.class, b.getMaterial()))
                        .append('\t').append(fieldName(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.class, b.getCreativeTabToDisplayOn()))
                        .append('\t').append(Boolean.TRUE.equals(field(b, "useNeighborBrightness")) ? 1 : 0)
                        .append('\t').append(b.getTickRandomly() ? 1 : 0)
                        .append('\t').append(colors).append('\t').append(damage)
                        .append('\t').append(droppedItems(b)).append('\t').append(usualQuantity(b))
                        .append('\t').append(b.isOpaqueCube() ? 1 : 0).append('\t').append(b.renderAsNormalBlock() ? 1 : 0)
                        .append('\t').append(b.getRenderType()).append('\t').append(b.getRenderBlockPass()).append('\n');
            } catch (RuntimeException ex) {
                LOG.warn("oracle table: block {} not written: {}", e.getKey(), ex.toString());
            }
        }
        for (var e : items.byName.entrySet()) {
            if (!(e.getValue() instanceof Item i)) continue;
            try {
                StringBuilder rarity = new StringBuilder();
                for (int m = 0; m < 16; m++) rarity.append(m > 0 ? "," : "").append(i.getRarity(new ItemStack(Item.itemRegistry.getObject(e.getKey()) instanceof Item s ? s : i, 1, m)).name());
                sb.append("item\t").append(e.getKey())
                        .append('\t').append(fieldName(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.class, i.getCreativeTab()))
                        .append('\t').append(i.isFull3D() ? 1 : 0).append('\t').append(i.getItemEnchantability())
                        .append('\t').append(rarity).append('\n');
            } catch (RuntimeException ex) {
                LOG.warn("oracle table: item {} not written: {}", e.getKey(), ex.toString());
            }
        }
        try {
            Files.writeString(server.getServerDirectory().resolve("oracle-vanilla-1710.tsv"), sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            LOG.warn("oracle table not written: {}", ex.toString());
        }
    }

    /** Per metadata, the item 1.7.10 dropped ("=" the block's own item, "-" none), the most common answer over a few random seeds. */
    private static String droppedItems(Block b) {
        StringBuilder sb = new StringBuilder();
        for (int m = 0; m < 16; m++) {
            Map<String, Integer> votes = new java.util.HashMap<>();
            for (long seed = 0; seed < 8; seed++) {
                Object v = oracleDropped(b, m, new Random(seed));
                String name = v == null ? "-" : v == OracleRegistry.itemOf(b) ? "=" : v instanceof Item i ? itemName(i) : "-";
                votes.merge(name, 1, Integer::sum);
            }
            sb.append(m > 0 ? "," : "").append(votes.entrySet().stream().max(Map.Entry.comparingByValue()).get().getKey());
        }
        return sb.toString();
    }

    /** The quantity 1.7.10 dropped, the most common answer over a few random seeds. */
    private static int usualQuantity(Block b) {
        Map<Integer, Integer> votes = new java.util.HashMap<>();
        for (long seed = 0; seed < 8; seed++) votes.merge(b.quantityDropped(new Random(seed)), 1, Integer::sum);
        return votes.entrySet().stream().max(Map.Entry.comparingByValue()).get().getKey();
    }

    /**
     * An oracle block's dropped item. A class that does not override getItemDropped inherits the shim's Block, whose default looks the block's
     * item up in the game's registries (no oracle object there): 1.7.10's default, the block's own item, comes from the oracle's registry.
     */
    private static Object oracleDropped(Block o, int meta, Random r) {
        if (!oracleDeclares(o, "getItemDropped")) return OracleRegistry.itemOf(o);
        return o.getItemDropped(meta, r, 0);
    }

    /** Whether one of the oracle's own classes (1.7.10's code) declares the method, as opposed to inheriting the shim's base class. */
    private static boolean oracleDeclares(Object o, String method) {
        for (Class<?> c = o.getClass(); c != null && c.getName().startsWith("lcoracle."); c = c.getSuperclass()) {
            for (var m : c.getDeclaredMethods()) if (m.getName().equals(method)) return true;
        }
        return false;
    }

    /** The public static field of {@code owner} holding {@code value} (Block.soundTypeWood, Material.wood, CreativeTabs.tabBlock), or "-". */
    private static String fieldName(Class<?> owner, Object value) {
        if (value == null) return "-";
        for (var f : owner.getFields()) {
            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
            try {
                if (f.get(null) == value) return f.getName();
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // next
            }
        }
        return "-";
    }

    private static final Random R() {
        return new Random(1234L);
    }

    private static void compareBlock(String name, Block o, Block s, World world) {
        oracleSelf = o;
        shimSelf = s;
        oracleSelfItem = OracleRegistry.itemOf(o);
        shimSelfItem = Item.getItemFromBlock(s);
        String k = "block";
        check(k, name, "getRenderType", o::getRenderType, s::getRenderType);
        check(k, name, "isOpaqueCube", o::isOpaqueCube, s::isOpaqueCube);
        check(k, name, "renderAsNormalBlock", o::renderAsNormalBlock, s::renderAsNormalBlock);
        check(k, name, "getRenderBlockPass", o::getRenderBlockPass, s::getRenderBlockPass);
        check(k, name, "isCollidable", o::isCollidable, s::isCollidable);
        check(k, name, "canProvidePower", o::canProvidePower, s::canProvidePower);
        check(k, name, "hasComparatorInputOverride", o::hasComparatorInputOverride, s::hasComparatorInputOverride);
        check(k, name, "getMobilityFlag", o::getMobilityFlag, s::getMobilityFlag);
        check(k, name, "canSilkHarvest", o::canSilkHarvest, s::canSilkHarvest);
        check(k, name, "getTickRandomly", o::getTickRandomly, s::getTickRandomly);
        check(k, name, "getLightOpacity", o::getLightOpacity, s::getLightOpacity);
        check(k, name, "getLightValue", o::getLightValue, s::getLightValue);
        check(k, name, "getExplosionResistance", () -> o.getExplosionResistance(null), () -> s.getExplosionResistance(null));
        check(k, name, "isNormalCube", o::isNormalCube, s::isNormalCube);
        check(k, name, "isBlockNormalCube", o::isBlockNormalCube, s::isBlockNormalCube);
        check(k, name, "getMaterial", o::getMaterial, s::getMaterial);
        check(k, name, "getUnlocalizedName", o::getUnlocalizedName, s::getUnlocalizedName);
        check(k, name, "getCreativeTab", o::getCreativeTabToDisplayOn, s::getCreativeTabToDisplayOn);
        check(k, name, "blockHardness", () -> field(o, "blockHardness"), () -> field(s, "blockHardness"));
        check(k, name, "slipperiness", () -> field(o, "slipperiness"), () -> field(s, "slipperiness"));
        check(k, name, "stepSound", () -> field(o, "stepSound"), () -> field(s, "stepSound"));
        check(k, name, "useNeighborBrightness", () -> field(o, "useNeighborBrightness"), () -> field(s, "useNeighborBrightness"));
        check(k, name, "quantityDropped", () -> o.quantityDropped(R()), () -> s.quantityDropped(R()));
        check(k, name, "quantityDroppedWithBonus(3)", () -> o.quantityDroppedWithBonus(3, R()), () -> s.quantityDroppedWithBonus(3, R()));

        // in the world: the shim's block placed with each meta over stone, air around; the metadata the game keeps are the block's real ones
        int x = bx, y = by, z = bz;
        List<Integer> valid = new ArrayList<>();
        for (int meta = 0; meta < 16; meta++) {
            final int m = meta;
            String q = "#" + m;
            try {
                world.setBlock(x, y - 1, z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, 0, 2);
                world.setBlock(x, y, z, s, m, 2);
            } catch (RuntimeException e) {
                continue;
            }
            if (world.getBlock(x, y, z) != s || world.getBlockMetadata(x, y, z) != m) {
                clear(world, x, y, z);
                if (m == 0) MISMATCHES.add(new Mismatch("block " + name + " not placeable in the test world", true));
                continue;
            }
            valid.add(m);
            // 1.7.10's callers set a block's bounds for the position before reading boxes (the renderer, ray traces, collision lists)
            try {
                o.setBlockBoundsBasedOnState(world, x, y, z);
                s.setBlockBoundsBasedOnState(world, x, y, z);
            } catch (RuntimeException ignored) {
                // the box queries report it
            }
            check(k, name, "collisionBox" + q, () -> o.getCollisionBoundingBoxFromPool(world, x, y, z), () -> s.getCollisionBoundingBoxFromPool(world, x, y, z));
            check(k, name, "selectedBox" + q, () -> o.getSelectedBoundingBoxFromPool(world, x, y, z), () -> s.getSelectedBoundingBoxFromPool(world, x, y, z));
            check(k, name, "canBlockStay" + q, () -> o.canBlockStay(world, x, y, z), () -> s.canBlockStay(world, x, y, z));
            check(k, name, "getBlocksMovement" + q, () -> o.getBlocksMovement(world, x, y, z), () -> s.getBlocksMovement(world, x, y, z));
            check(k, name, "isReplaceable" + q, () -> o.isReplaceable(world, x, y, z), () -> s.isReplaceable(world, x, y, z));
            check(k, name, "getBlockHardness" + q, () -> o.getBlockHardness(world, x, y, z), () -> s.getBlockHardness(world, x, y, z));
            check(k, name, "lightValueAt" + q, () -> o.getLightValue(world, x, y, z), () -> s.getLightValue(world, x, y, z));
            check(k, name, "isWood" + q, () -> o.isWood(world, x, y, z), () -> s.isWood(world, x, y, z));
            check(k, name, "isLeaves" + q, () -> o.isLeaves(world, x, y, z), () -> s.isLeaves(world, x, y, z));
            check(k, name, "comparator" + q, () -> o.getComparatorInputOverride(world, x, y, z, 2), () -> s.getComparatorInputOverride(world, x, y, z, 2));
            for (int side = 0; side < 6; side++) {
                final int sd = side;
                var dir = ForgeDirection.getOrientation(side);
                check(k, name, "isSideSolid" + q + "/" + sd, () -> o.isSideSolid(world, x, y, z, dir), () -> s.isSideSolid(world, x, y, z, dir));
                check(k, name, "weakPower" + q + "/" + sd, () -> o.isProvidingWeakPower(world, x, y, z, sd), () -> s.isProvidingWeakPower(world, x, y, z, sd));
                check(k, name, "flammability" + q + "/" + sd, () -> o.getFlammability(world, x, y, z, dir), () -> s.getFlammability(world, x, y, z, dir));
                check(k, name, "fireSpread" + q + "/" + sd, () -> o.getFireSpreadSpeed(world, x, y, z, dir), () -> s.getFireSpreadSpeed(world, x, y, z, dir));
            }
            clear(world, x, y, z);
        }
        // placement over stone at an empty position
        world.setBlock(x, y - 1, z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, 0, 2);
        check(k, name, "canPlaceBlockAt", () -> o.canPlaceBlockAt(world, x, y, z), () -> s.canPlaceBlockAt(world, x, y, z));
        clear(world, x, y, z);
        // per metadata, without the world: only the metadata the block has (1.7.10 never asked about the others)
        if (valid.isEmpty()) valid.add(0);
        for (int meta : valid) {
            final int m = meta;
            String q = "#" + m;
            check(k, name, "damageDropped" + q, () -> o.damageDropped(m), () -> s.damageDropped(m));
            check(k, name, "getItemDropped" + q, () -> oracleDropped(o, m, R()), () -> s.getItemDropped(m, R(), 0));
            check(k, name, "getMapColor" + q, () -> o.getMapColor(m), () -> s.getMapColor(m));
            check(k, name, "canCollideCheck" + q, () -> o.canCollideCheck(m, false), () -> s.canCollideCheck(m, false));
            check(k, name, "hasTileEntity" + q, () -> o.hasTileEntity(m), () -> s.hasTileEntity(m));
        }
    }

    private static void clear(World world, int x, int y, int z) {
        world.setBlock(x, y, z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.air, 0, 2);
        world.setBlock(x, y - 1, z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.air, 0, 2);
    }

    private static final String[] SAMPLE_BLOCKS = {"stone", "obsidian", "dirt", "log", "web", "wool", "leaves", "glass", "iron_ore", "diamond_ore",
            "planks", "sand", "pumpkin", "melon_block", "vine", "tallgrass", "snow_layer", "clay", "ladder", "anvil"};

    private static void compareItem(String name, Item o, Item s) {
        oracleSelf = o;
        shimSelf = s;
        oracleSelfItem = null;
        shimSelfItem = null;
        String k = "item";
        check(k, name, "getItemStackLimit", o::getItemStackLimit, s::getItemStackLimit);
        check(k, name, "getMaxDamage", o::getMaxDamage, s::getMaxDamage);
        check(k, name, "getHasSubtypes", o::getHasSubtypes, s::getHasSubtypes);
        check(k, name, "isFull3D", o::isFull3D, s::isFull3D);
        check(k, name, "isDamageable", o::isDamageable, s::isDamageable);
        check(k, name, "getItemEnchantability", o::getItemEnchantability, s::getItemEnchantability);
        check(k, name, "getUnlocalizedName", o::getUnlocalizedName, s::getUnlocalizedName);
        check(k, name, "getCreativeTab", o::getCreativeTab, s::getCreativeTab);
        check(k, name, "getContainerItem", o::getContainerItem, s::getContainerItem);
        check(k, name, "getSubItems", () -> {
            List<Object> l = new ArrayList<>();
            o.getSubItems(o, null, l);
            return metas(l);
        }, () -> {
            List<Object> l = new ArrayList<>();
            s.getSubItems(s, null, l);
            return metas(l);
        });
        // the metadata 1.7.10 listed for the item (its subtypes), or 0
        List<Integer> metas = new ArrayList<>();
        try {
            List<Object> l = new ArrayList<>();
            o.getSubItems(o, null, l);
            if (o.getHasSubtypes()) metas.addAll(metas(l));
        } catch (RuntimeException ignored) {
            // just 0
        }
        if (!metas.contains(0)) metas.add(0, 0);
        for (int meta : metas) {
            final int m = meta;
            String q = "#" + m;
            // both answer about the shim's stack (the oracle reads damage and tags, not the item identity)
            Supplier<ItemStack> st = () -> new ItemStack(s, 1, m);
            check(k, name, "getUnlocalizedName" + q, () -> o.getUnlocalizedName(st.get()), () -> s.getUnlocalizedName(st.get()));
            check(k, name, "getItemUseAction" + q, () -> o.getItemUseAction(st.get()), () -> s.getItemUseAction(st.get()));
            check(k, name, "getMaxItemUseDuration" + q, () -> o.getMaxItemUseDuration(st.get()), () -> s.getMaxItemUseDuration(st.get()));
            check(k, name, "getRarity" + q, () -> o.getRarity(st.get()), () -> s.getRarity(st.get()));
            check(k, name, "hasEffect" + q, () -> o.hasEffect(st.get()), () -> s.hasEffect(st.get()));
            check(k, name, "getPotionEffect" + q, () -> o.getPotionEffect(st.get()), () -> s.getPotionEffect(st.get()));
            check(k, name, "isPotionIngredient" + q, () -> o.isPotionIngredient(st.get()), () -> s.isPotionIngredient(st.get()));
            check(k, name, "isItemTool" + q, () -> o.isItemTool(st.get()), () -> s.isItemTool(st.get()));
            check(k, name, "hasContainerItem" + q, () -> o.hasContainerItem(st.get()), () -> s.hasContainerItem(st.get()));
            check(k, name, "getItemEnchantability" + q, () -> o.getItemEnchantability(st.get()), () -> s.getItemEnchantability(st.get()));
            check(k, name, "getItemStackLimit" + q, () -> o.getItemStackLimit(st.get()), () -> s.getItemStackLimit(st.get()));
        }
        for (String b : SAMPLE_BLOCKS) {
            Block block = Block.getBlockFromName(b);
            if (block == null) continue;
            Supplier<ItemStack> st = () -> new ItemStack(s, 1, 0);
            check(k, name, "getDigSpeed/" + b, () -> o.getDigSpeed(st.get(), block, 0), () -> s.getDigSpeed(st.get(), block, 0));
            check(k, name, "canHarvestBlock/" + b, () -> o.canHarvestBlock(block, st.get()), () -> s.canHarvestBlock(block, st.get()));
        }
    }

    private static List<Integer> metas(List<Object> stacks) {
        List<Integer> out = new ArrayList<>();
        for (Object x : stacks) if (x instanceof ItemStack st) out.add(st.getItemDamage());
        return out;
    }

    // (the command block and the spawner build their logic objects around the game's class: their copies do not construct)
    private static final String[][] TILES = {
            {"TileEntityFurnace", "furnace"}, {"TileEntityChest", "chest"}, {"TileEntityDispenser", "dispenser"}, {"TileEntityDropper", "dropper"},
            {"TileEntityHopper", "hopper"}, {"TileEntityBrewingStand", "brewing_stand"}, {"TileEntityBeacon", "beacon"},
            {"TileEntityEnchantmentTable", "enchanting_table"}, {"TileEntityNote", "noteblock"}, 
            {"TileEntitySign", "standing_sign"}, {"TileEntitySkull", "skull"}, {"TileEntityFlowerPot", "flower_pot"},
            {"TileEntityComparator", "unpowered_comparator"}, {"TileEntityEnderChest", "ender_chest"},
            {"TileEntityDaylightDetector", "daylight_detector"}};

    private static final String[] SAMPLE_ITEMS = {"coal", "iron_ore", "stick", "sand", "potion", "nether_wart", "blaze_powder", "glass_bottle",
            "lava_bucket", "sapling", "diamond", "iron_ingot", "emerald", "gold_ingot", "redstone", "gunpowder", "book", "dye"};

    private static int compareTiles(World world) {
        int n = 0;
        int x = bx + 3, y = by, z = bz;
        for (String[] t : TILES) {
            Object oracle;
            try {
                oracle = Class.forName("lcoracle.tileentity." + t[0], true, loader).getConstructor().newInstance();
            } catch (ReflectiveOperationException | LinkageError e) {
                MISMATCHES.add(new Mismatch("tile " + t[0] + " oracle not constructed: " + e, false));
                continue;
            }
            Block block = Block.getBlockFromName(t[1]);
            if (block == null) continue;
            world.setBlock(x, y - 1, z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, 0, 2);
            world.setBlock(x, y, z, block, 0, 2);
            Object shim = world.getTileEntity(x, y, z);
            n++;
            oracleSelf = oracle;
            shimSelf = shim;
            String k = "tile";
            String name = t[0];
            check(k, name, "class", () -> "TileEntity", () -> shim == null ? "null" : "TileEntity");
            if (oracle instanceof legacyconnector.v1_7_10.net.minecraft.inventory.IInventory oi) {
                if (!(shim instanceof legacyconnector.v1_7_10.net.minecraft.inventory.IInventory si)) {
                    MISMATCHES.add(new Mismatch("tile " + name + " is not an IInventory in the shim", false));
                } else {
                    check(k, name, "getSizeInventory", oi::getSizeInventory, si::getSizeInventory);
                    check(k, name, "getInventoryStackLimit", oi::getInventoryStackLimit, si::getInventoryStackLimit);
                    check(k, name, "getInventoryName", oi::getInventoryName, si::getInventoryName);
                    int size = Math.min(oi.getSizeInventory(), 32);
                    for (String itemName : SAMPLE_ITEMS) {
                        Object item = Item.itemRegistry.getObject(itemName);
                        if (!(item instanceof Item it)) continue;
                        for (int slot = 0; slot < size; slot++) {
                            final int sl = slot;
                            check(k, name, "isItemValidForSlot/" + sl + "/" + itemName, () -> oi.isItemValidForSlot(sl, new ItemStack(it)),
                                    () -> si.isItemValidForSlot(sl, new ItemStack(it)));
                        }
                    }
                    if (oracle instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ISidedInventory os) {
                        if (!(shim instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ISidedInventory ss)) {
                            MISMATCHES.add(new Mismatch("tile " + name + " is not an ISidedInventory in the shim", false));
                        } else {
                            for (int side = 0; side < 6; side++) {
                                final int sd = side;
                                check(k, name, "getAccessibleSlotsFromSide/" + sd, () -> os.getAccessibleSlotsFromSide(sd), () -> ss.getAccessibleSlotsFromSide(sd));
                                for (String itemName : SAMPLE_ITEMS) {
                                    Object item = Item.itemRegistry.getObject(itemName);
                                    if (!(item instanceof Item it)) continue;
                                    for (int slot = 0; slot < size; slot++) {
                                        final int sl = slot;
                                        check(k, name, "canInsertItem/" + sl + "/" + sd + "/" + itemName, () -> os.canInsertItem(sl, new ItemStack(it), sd),
                                                () -> ss.canInsertItem(sl, new ItemStack(it), sd));
                                        check(k, name, "canExtractItem/" + sl + "/" + sd + "/" + itemName, () -> os.canExtractItem(sl, new ItemStack(it), sd),
                                                () -> ss.canExtractItem(sl, new ItemStack(it), sd));
                                    }
                                }
                            }
                        }
                    }
                }
            }
            clear(world, x, y, z);
        }
        return n;
    }
}
