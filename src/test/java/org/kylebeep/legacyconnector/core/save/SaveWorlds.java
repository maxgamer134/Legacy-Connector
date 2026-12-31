package org.kylebeep.legacyconnector.core.save;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;

/** Worlds and steps for the tests about {@link SaveVersion}. */
public final class SaveWorlds {
    public static final String FILE = "data/legacyconnector_weather.dat";

    /** Three steps. Their changes add up when one runs twice, which real steps must not do: here it shows. */
    public static final List<SaveStep> STEPS = List.of(
            new SaveStep(0, 1, "first-number", draft -> {}),
            new SaveStep(1, 2, "count", draft -> {
                CompoundTag world = draft.level().getCompound("legacyconnector_world");
                if (world.contains("Count")) world.putInt("Count", world.getInt("Count") + 1);
            }),
            new SaveStep(2, 3, "file", draft -> {
                CompoundTag file = draft.file(FILE);
                if (file != null) file.putString("Said", file.getString("Said") + "!");
            }));

    private SaveWorlds() {}

    public static void steps(List<SaveStep> steps, int target) {
        SaveVersion.chain = new SaveChain(target, steps);
    }

    public static void reset() {
        SaveVersion.resetForTest();
    }

    /** A world with a player, something of a mod, and of the layer: {@code legacyconnector_world} and a file. {@code number} below 0: no mark. */
    public static Path make(Path world, int number) throws IOException {
        CompoundTag root = new CompoundTag(), data = new CompoundTag(), player = new CompoundTag(), notes = new CompoundTag(), mod = new CompoundTag();
        player.putFloat("Broken", Float.NaN);
        player.putDouble("AlsoBroken", Double.NaN);
        data.put("Player", player);
        data.putString("LevelName", "Home");
        data.putBoolean("initialized", true);
        root.put("Data", data);
        mod.putInt("Count", 7);
        root.put("somemod", mod);
        notes.putInt("Count", 1);
        notes.putFloat("Odd", Float.NaN);
        root.put("legacyconnector_world", notes);
        if (number >= 0) root.put(SaveMark.KEY, SaveMark.of(number));
        Files.createDirectories(world.resolve("data"));
        write(world.resolve("level.dat"), root);
        write(world.resolve("level.dat_old"), root);
        CompoundTag file = new CompoundTag();
        file.putString("Said", "rain");
        write(world.resolve(FILE), file);
        CompoundTag other = new CompoundTag();
        other.putString("Said", "a mod's");
        write(world.resolve("data/somemod.dat"), other);
        return world;
    }

    static void write(Path file, CompoundTag tag) throws IOException {
        Files.createDirectories(file.getParent());
        NbtIo.writeCompressed(tag, file);
    }

    public static CompoundTag read(Path file) throws IOException {
        return NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
    }

    static CompoundTag level(Path world) throws IOException {
        return read(world.resolve("level.dat"));
    }

    /** Every file with its bytes. */
    public static Map<String, String> bytes(Path world) throws IOException {
        Map<String, String> out = new TreeMap<>();
        try (var files = Files.walk(world)) {
            for (Path f : files.filter(Files::isRegularFile).toList()) out.put(world.relativize(f).toString().replace('\\', '/'), java.util.HexFormat.of().formatHex(Files.readAllBytes(f)));
        }
        return out;
    }

    /** The game reads the world; what the other parts of the layer are given. */
    public static CompoundTag open(Path world) throws IOException {
        SaveVersion.beforeRead(world, false);
        return SaveVersion.onLevelRead(level(world));
    }

    /** Reads it and says yes to what is asked. */
    static CompoundTag openAndAgree(Path world) throws IOException {
        CompoundTag root = open(world);
        SaveVersion.takeAsk();
        Component closed = SaveVersion.agreed();
        if (closed != null) throw new IOException(closed.getString());
        return root;
    }

    /** The game writes {@code level.dat} as it does: anew, with nothing but its own part and what {@code parts} hold. */
    static CompoundTag save(Path world, Path running, CompoundTag parts) throws IOException {
        CompoundTag root = new CompoundTag();
        root.put("Data", Files.exists(world.resolve("level.dat")) ? level(world).getCompound("Data") : new CompoundTag());
        for (String key : parts.getAllKeys()) root.put(key, parts.get(key));
        SaveVersion.onLevelWrite(root, world, running, true);
        if (Files.exists(world.resolve("level.dat"))) Files.copy(world.resolve("level.dat"), world.resolve("level.dat_old"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        write(world.resolve("level.dat"), root);
        return root;
    }
}
