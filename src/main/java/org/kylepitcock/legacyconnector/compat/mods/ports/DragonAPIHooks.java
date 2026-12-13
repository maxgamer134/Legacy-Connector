package org.kylepitcock.legacyconnector.compat.mods.ports;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenerator;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent;

/** MOD-SPECIFIC: runtime side of the DragonAPI fixes ({@code loader/.../compat/ports/DragonAPIFixes}). */
public final class DragonAPIHooks {
    private static final String PREFIX = "Collected ";
    private static final ThreadLocal<List<String>> COLLECTED = ThreadLocal.withInitial(ArrayList::new);

    private DragonAPIHooks() {}

    /** GRASSMEAL: the biome foliage grows (and takes the bone meal) only where vanilla's grass growth cannot run, as it needs air above. */
    public static boolean grassMeal(Object generator, World world, Random rand, int x, int y, int z) {
        if (world.isAirBlock(x, y + 1, z)) return false; // vanilla grows the grass and takes the one bone meal
        return ((WorldGenerator) generator).generate(world, rand, x, y, z);
    }

    /** CTRLCOLLECT: one collected stack, reported with the others when the collect is done (it was a floating text per stack). */
    public static void collected(String channel, int packet, String message, Object tile) {
        COLLECTED.get().add(message);
    }

    /** CTRLCOLLECT done: one action-bar line lists what was collected. */
    public static void collectDone(Object event) {
        List<String> lines = COLLECTED.get();
        if (lines.isEmpty()) return;
        StringBuilder text = new StringBuilder();
        for (String line : lines) {
            if (text.length() > 0) text.append(", ");
            text.append(text.length() == 0 || !line.startsWith(PREFIX) ? line : line.substring(PREFIX.length()));
        }
        lines.clear();
        EntityPlayer player = event instanceof PlayerEvent e ? e.entityPlayer : null;
        if (player != null) player.mcc$player().displayClientMessage(net.minecraft.network.chat.Component.literal(text.toString()), true);
    }

    /** AbstractSearch.FoundPath.getPath: a copy of the path, or null when there is none. */
    public static LinkedList<?> copyPath(LinkedList<?> path) {
        return path == null ? null : new LinkedList<>(path);
    }

    /**
     * ReikaEntityHelper.damageArmorItem (BUGS.md #2996): the damage its "broken?" test compares with the maximum. An armour piece that
     * cannot take damage (maximum 0, or the "Unbreakable" tag; ThaumicTinkerer's disabled Kami armour has damage 1 at maximum 0) was
     * thrown away whenever a machine hit its wearer; it now counts as undamaged, so only a stack that really broke is removed.
     */
    public static int armorDamage(ItemStack armor) {
        if (armor == null) return 0;
        legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag = armor.getTagCompound();
        boolean breakable = armor.getMaxDamage() > 0 && (tag == null || !tag.getBoolean("Unbreakable"));
        return breakable ? armor.getItemDamage() : 0;
    }

    /** What each retrogen cache file last held (chunk count), so an unchanged cache is not rewritten. */
    private static final java.util.Map<String, Integer> RETROGEN_WRITTEN = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * RetroGenController.updateFile (BUGS.md #3277): 1.7.10 deleted and rewrote every retrogen cache file (one line per generated chunk) on
     * every world save, which froze large servers for seconds at each autosave. The file is now written only when chunks were added since
     * the last write (the set only grows), in one buffered write to a temporary file that then replaces the old one.
     */
    public static void retrogenSave(Object controller, World world, Object entry) {
        if (controller == null || world == null || entry == null || world.isRemote) return;
        Object cache = Reflect.invoke(controller, "getOrCreateCache", new Class<?>[] {World.class}, world);
        if (cache == null) return;
        java.io.File file = (java.io.File) Reflect.invoke(controller, "getFile", new Class<?>[] {World.class, entry.getClass()}, world, entry);
        if (file == null) return;
        Object id = Reflect.get(entry, "id");
        Object chunks = Reflect.invoke(Reflect.get(cache, "generatedChunks"), "get", new Class<?>[] {Object.class}, id);
        java.util.Collection<?> list = chunks instanceof java.util.Collection<?> c ? c : java.util.List.of();
        String key = file.getAbsolutePath();
        Integer last = RETROGEN_WRITTEN.get(key);
        if (last != null && last == list.size()) return;
        if (last == null && list.isEmpty() && !file.exists()) {
            RETROGEN_WRITTEN.put(key, 0);
            return;
        }
        List<String> lines = new ArrayList<>(list.size());
        for (Object o : list) {
            if (o instanceof legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair p) lines.add(p.chunkXPos + ":" + p.chunkZPos);
        }
        try {
            java.nio.file.Path target = file.toPath();
            java.nio.file.Files.createDirectories(target.getParent());
            java.nio.file.Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            java.nio.file.Files.write(tmp, lines, java.nio.charset.StandardCharsets.UTF_8);
            try {
                java.nio.file.Files.move(tmp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                java.nio.file.Files.move(tmp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            RETROGEN_WRITTEN.put(key, list.size());
        } catch (java.io.IOException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/DragonAPI").warn("Could not write the retrogen cache {}: {}", file, e.toString());
        }
    }

    /**
     * WAILA bodies of RotaryCraft, ReactorCraft and ChromatiCraft machines: whether their tank lines are added (dragonfixes'
     * {@code disableWailaPlugins}). Under Legacy Connector these bodies run only through the Waila-to-Jade bridge, and Jade already shows
     * the tanks from the fluid capability Legacy Connector gives every legacy fluid tile, so the text lines repeat them:
     * {@code compat.reika.wailaTankLines} (default false) brings them back.
     */
    public static boolean wailaTankLines(boolean isTank) {
        return isTank && org.kylepitcock.legacyconnector.core.LegacyConfig.compat("reika.wailaTankLines", false);
    }
}
