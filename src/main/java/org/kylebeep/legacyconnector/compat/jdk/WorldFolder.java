package org.kylebeep.legacyconnector.compat.jdk;

import java.io.File;
import java.nio.file.Path;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * The folder of the world that runs, for mods that look for it under the world's name ({@code saves/<getWorldName()>}). A world's folder has another name than the
 * world when an older world of that name lies beside it ("New World (1)", on 1.7.10 "New World-"), when the name holds a character no folder may have, or when the
 * world was renamed. Such a path leads into the folder of the other world, which is not even open: Magic Crusade unpacked its dungeons there. It leads to
 * the folder of the running world here; every other path stays as it is. The loader's {@code WorldFolderPaths} sends the calls. Names no game class in its signatures.
 */
public final class WorldFolder {
    private WorldFolder() {}

    /** @param worlds the folder the worlds lie in */
    record Running(Path worlds, String name, String folder, boolean dedicated) {}

    private static java.lang.ref.WeakReference<MinecraftServer> asked = new java.lang.ref.WeakReference<>(null); // keeps no closed world
    private static Running running;
    private static String told;

    /** The running world when its folder has another name than the world, else null. */
    private static synchronized Running running() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        if (server != asked.get()) {
            Path root = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            String name = server.getWorldData().getLevelName();
            running = of(root, name, server.isDedicatedServer());
            asked = new java.lang.ref.WeakReference<>(server);
        }
        return running;
    }

    static Running of(Path root, String name, boolean dedicated) {
        if (name == null || name.isBlank() || name.equals(".") || name.equals("..") || root.getFileName() == null || root.getParent() == null) return null;
        String folder = root.getFileName().toString();
        return folder.equals(name) ? null : new Running(root.getParent(), name, folder, dedicated);
    }

    /** The path a mod opens by its text. */
    public static String path(String path) {
        Running world = path == null ? null : running();
        return world == null ? path : told(world, path, lead(world, null, path));
    }

    /** The second part of {@code new File(parent, child)}. */
    public static String child(File parent, String child) {
        Running world = child == null ? null : running();
        return world == null ? child : told(world, child, lead(world, parent, child));
    }

    /** As {@link #child(File, String)}; {@code new File("", child)} lies in the root of the disk. */
    public static String child(String parent, String child) {
        return child(parent == null ? null : new File(parent.isEmpty() ? File.separator : parent), child);
    }

    public static Path path(Path path) {
        if (path == null || path.getFileSystem() != java.nio.file.FileSystems.getDefault()) return path;
        String own = path.toString(), led = path(own);
        return led.equals(own) ? path : Path.of(led);
    }

    private static String told(Running world, String path, String led) {
        if (!led.equals(path) && !world.folder().equals(told)) {
            told = world.folder();
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/WorldFolder").info("A mod looks for the world \"{}\" in the folder {}; it is led to the world's own folder {}",
                    world.name(), world.name(), world.folder());
        }
        return led;
    }

    /** {@code path} (below {@code parent}, or as it stands) with the folder of the running world where it names the world right in the folder of the worlds. */
    static String lead(Running world, File parent, String path) {
        String name = world.name();
        for (int at = path.indexOf(name); at >= 0; at = path.indexOf(name, at + 1)) {
            int end = at + name.length();
            if (at > 0 && !separator(path.charAt(at - 1)) || end < path.length() && !separator(path.charAt(end))) continue;
            String before = path.substring(0, at);
            if (!isWorlds(world, parent == null ? new File(before) : new File(parent, before))) continue;
            // beside a server's world lie its other folders (config, mods): one of those is no world
            if (world.dedicated()) {
                File there = new File(world.worlds().toFile(), name);
                if (there.exists() && !new File(there, "level.dat").exists()) return path;
            }
            return before + world.folder() + path.substring(end);
        }
        return path;
    }

    private static boolean isWorlds(Running world, File folder) {
        try {
            return folder.getAbsoluteFile().toPath().normalize().equals(world.worlds());
        } catch (java.nio.file.InvalidPathException e) {
            return false; // no folder can have this name
        }
    }

    private static boolean separator(char c) {
        return c == '/' || c == File.separatorChar;
    }
}
