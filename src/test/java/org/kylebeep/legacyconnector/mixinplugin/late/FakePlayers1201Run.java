package org.kylebeep.legacyconnector.mixinplugin.late;

import java.io.OutputStream;
import java.lang.module.ModuleFinder;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.jar.Attributes;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.HorseInventoryMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.FakePlayers1201;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * Asks the {@code FakePlayer} the class path has first to sit down, to open a chest and to open a horse's inventory, through the game's own code. The players,
 * their level and the server are made without their constructors, with the fields that code reads. Argument: a folder for two small mod jars.
 */
public final class FakePlayers1201Run {
    private static sun.misc.Unsafe unsafe;
    private static Queue<Runnable> tasks;

    private FakePlayers1201Run() {}

    /** Tells whether it was asked for a place, and has none. */
    private static final class Seat extends Entity {
        boolean asked;

        private Seat() {
            super(null, null);
        }

        @Override
        protected boolean couldAcceptPassenger() {
            asked = true;
            return false;
        }

        @Override
        protected void defineSynchedData(SynchedEntityData.Builder builder) {}

        @Override
        protected void readAdditionalSaveData(CompoundTag tag) {}

        @Override
        protected void addAdditionalSaveData(CompoundTag tag) {}
    }

    public static void main(String[] args) throws Exception {
        GameForTests.boot();
        Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        unsafe = (sun.misc.Unsafe) field.get(null);

        ask("unmarked", player(FakePlayer.class));
        ask("oldMod", FakePlayers1201.ofOldMod(player(FakePlayer.class)));
        FakePlayer seated = player(FakePlayer.class);
        FakePlayers1201.seated(seated);
        ask("seated", seated);

        // whose a class is, the layer learns from the module it lies in; the list of the mods is empty here, so the answers are put in
        Field known = LoadGuard1201.class.getDeclaredField("HOSTED_OF_MODULE");
        known.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, String> mods = (Map<String, String>) known.get(null);
        mods.put("oldmod", "oldmod");
        mods.put("newmod", "");
        ask("oldClass", player(ownClass(Path.of(args[0]), "oldmod")));
        ask("newClass", player(ownClass(Path.of(args[0]), "newmod")));
        System.exit(0);
    }

    private static void ask(String name, FakePlayer player) throws Exception {
        Seat seat = (Seat) unsafe.allocateInstance(Seat.class);
        player.startRiding(seat, true);
        StringBuilder line = new StringBuilder(name).append(" seat=").append(seat.asked);

        OptionalInt number = player.openMenu(new SimpleMenuProvider((id, inventory, who) -> ChestMenu.oneRow(id, inventory), Component.literal("chest")));
        line.append(" menu=").append(number).append(" open=").append(player.containerMenu instanceof ChestMenu);
        after(line, player);

        Horse horse = (Horse) unsafe.allocateInstance(Horse.class);
        set(AbstractHorse.class, "bodyArmorAccess", horse, new SimpleContainer(1));
        player.openHorseInventory(horse, new SimpleContainer(1));
        line.append(" horse=").append(player.containerMenu instanceof HorseInventoryMenu);
        after(line, player);
        System.out.println(line);
    }

    /** What the server does at the end of its tick. */
    private static void after(StringBuilder line, FakePlayer player) {
        line.append(" waits=").append(tasks.size());
        for (Runnable task; (task = tasks.poll()) != null;) task.run();
        line.append(" own=").append(player.containerMenu == player.inventoryMenu);
    }

    private static FakePlayer player(Class<? extends FakePlayer> type) throws Exception {
        tasks = new ConcurrentLinkedQueue<>();
        MinecraftServer server = (MinecraftServer) unsafe.allocateInstance(DedicatedServer.class);
        set(BlockableEventLoop.class, "pendingRunnables", server, tasks);
        ServerLevel level = (ServerLevel) unsafe.allocateInstance(ServerLevel.class);
        set(Level.class, "registryAccess", level, RegistryAccess.EMPTY);

        FakePlayer player = (FakePlayer) unsafe.allocateInstance(type);
        set(ServerPlayer.class, "server", player, server);
        set(Entity.class, "level", player, level);
        set(ServerPlayer.class, "connection", player, unsafe.allocateInstance(Class.forName(FakePlayer.class.getName() + "$FakePlayerNetHandler")));
        Inventory inventory = new Inventory(player);
        set(Player.class, "inventory", player, inventory);
        set(Player.class, "inventoryMenu", player, new InventoryMenu(inventory, true, player));
        player.containerMenu = player.inventoryMenu;
        return player;
    }

    private static void set(Class<?> owner, String name, Object of, Object value) throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(of, value);
    }

    /** A fake player class in a jar and a module of its own, as the loader keeps mods. */
    private static Class<? extends FakePlayer> ownClass(Path dir, String mod) throws Exception {
        String parent = FakePlayer.class.getName().replace('.', '/'), init = "(Lnet/minecraft/server/level/ServerLevel;Lcom/mojang/authlib/GameProfile;)V";
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, mod + "/Worker", null, parent, null);
        var m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", init, null, null);
        m.visitCode();
        for (int i = 0; i < 3; i++) m.visitVarInsn(Opcodes.ALOAD, i);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, "<init>", init, false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();

        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().putValue("Automatic-Module-Name", mod);
        Path jar = Files.createDirectories(dir).resolve(mod + ".jar");
        try (OutputStream file = Files.newOutputStream(jar); JarOutputStream zip = new JarOutputStream(file, manifest)) {
            zip.putNextEntry(new ZipEntry(mod + "/Worker.class"));
            zip.write(w.toByteArray());
            zip.closeEntry();
        }
        ModuleLayer boot = ModuleLayer.boot();
        var found = boot.configuration().resolve(ModuleFinder.of(jar), ModuleFinder.of(), Set.of(mod));
        Class<?> made = boot.defineModulesWithOneLoader(found, FakePlayers1201Run.class.getClassLoader()).findLoader(mod).loadClass(mod + ".Worker");
        if (!mod.equals(made.getModule().getName())) throw new AssertionError(made.getModule());
        return made.asSubclass(FakePlayer.class);
    }
}
