package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The mixins behind the 1.7.10 coremod places at whole methods, put on the game's classes by the real Mixin: each only when a coremod's list names its method. */
class CoremodPlaces1710MixinTest {
    /** Mixin, target class, target method, the handler it calls (none: the mixin adds the method), a key of the hook list that asks for it. */
    private static final String[][] ROWS = {
        {"PlayerDataHook1710Mixin", "net.minecraft.world.entity.player.Player", "addAdditionalSaveData", "coremodWrite", "net/minecraft/entity/player/EntityPlayer.func_70014_b(Lnet/minecraft/nbt/NBTTagCompound;)V#head"},
        {"PlayerDataHook1710Mixin", "net.minecraft.world.entity.player.Player", "readAdditionalSaveData", "coremodRead", "net/minecraft/entity/player/EntityPlayer.func_70037_a(Lnet/minecraft/nbt/NBTTagCompound;)V#head"},
        {"ExplosionStartHook1710Mixin", "net.minecraft.world.level.Explosion", "explode", "coremodExplode", "net/minecraft/world/Explosion.func_77278_a()V#head"},
        {"AnvilResultHook1710Mixin", "net.minecraft.world.inventory.AnvilMenu", "createResult", "coremodResult", "net/minecraft/inventory/ContainerRepair.func_82848_d()V#tail"},
        {"EnchantingLevelsHook1710Mixin", "net.minecraft.world.inventory.EnchantmentMenu", "slotsChanged", "coremodLevels", "net/minecraft/inventory/ContainerEnchantment.func_75130_a(Lnet/minecraft/inventory/IInventory;)V#tail"},
        {"CraftingLookupHook1710Mixin", "net.minecraft.world.inventory.CraftingMenu", "slotChangedCraftingGrid", "coremodLookup", "net/minecraft/item/crafting/CraftingManager.func_82787_a(Lnet/minecraft/inventory/InventoryCrafting;Lnet/minecraft/world/World;)Lnet/minecraft/item/ItemStack;#head"},
        {"LeavesTickHook1710Mixin", "net.minecraft.world.level.block.LeavesBlock", "randomTick", "coremodTick", "net/minecraft/block/BlockLeaves.func_149674_a(Lnet/minecraft/world/World;IIILjava/util/Random;)V#head-cancel"},
        {"LeavesTickHook1710Mixin", "net.minecraft.world.level.block.LeavesBlock", "isRandomlyTicking", "coremodTicks", ""},
        {"TrapDoorNeighborHook1710Mixin", "net.minecraft.world.level.block.TrapDoorBlock", "neighborChanged", "coremodNeighbor", "net/minecraft/block/BlockTrapDoor.func_149695_a(Lnet/minecraft/world/World;IIILnet/minecraft/block/Block;)V#head"},
        {"BlockRemovalHook1710Mixin", "net.minecraft.server.level.ServerPlayerGameMode", "destroyBlock", "coremodRemoval", "net/minecraft/server/management/ItemInWorldManager.removeBlock(IIIZ)Z#after:aload 0"},
        {"BlockRemovalHook1710Mixin", "net.minecraft.server.level.ServerPlayerGameMode", "destroyBlock", "coremodHarvest", "net/minecraft/server/management/ItemInWorldManager.func_73084_b(III)Z#after:iload 7"},
        {"BlockBreakHookClient1710Mixin", "net.minecraft.client.multiplayer.MultiPlayerGameMode", "startDestroyBlock", "coremodClicked", "net/minecraft/client/multiplayer/PlayerControllerMP.func_78743_b(IIII)V#head"},
        {"BlockBreakHookClient1710Mixin", "net.minecraft.client.multiplayer.MultiPlayerGameMode", "destroyBlock", "coremodRemoved", "net/minecraft/client/multiplayer/PlayerControllerMP.func_78751_a(IIII)Z#after:iload 3"},
        {"SlabBoundsHook1710Mixin", "net.minecraft.world.level.block.SlabBlock", "getShape", "coremodBounds", "net/minecraft/block/BlockSlab.func_149719_a(Lnet/minecraft/world/IBlockAccess;III)V#tail"},
        {"BiomeTemperatureHook1710Mixin", "net.minecraft.world.level.biome.Biome", "getTemperature", "coremodTemperature1710", "net/minecraft/world/biome/BiomeGenBase.func_150564_a(III)F#head"},
        {"EntityTrackedHook1710Mixin", "net.minecraft.server.level.ChunkMap", "addEntity", "coremodTracked", "net/minecraft/entity/EntityTracker.func_72786_a(Lnet/minecraft/entity/Entity;)V#head"},
        {"LiquidMixHook1710Mixin", "net.minecraft.world.level.block.LiquidBlock", "onPlace", "coremodMix", "net/minecraft/block/BlockLiquid.func_149805_n(Lnet/minecraft/world/World;III)V#head"},
        {"LiquidMixHook1710Mixin", "net.minecraft.world.level.block.LiquidBlock", "neighborChanged", "coremodMix", ""},
        {"LocalPlayerStepHook1710Mixin", "net.minecraft.client.player.LocalPlayer", "aiStep", "coremodStep", "net/minecraft/client/entity/EntityPlayerSP.func_70636_d()V#after:aload 0"},
        {"ParticleAddedHookMixin", "net.minecraft.client.particle.ParticleEngine", "add", "coremodAdded", "net/minecraft/client/particle/EffectRenderer.func_78873_a(Lnet/minecraft/client/particle/EntityFX;)V#head"},
        {"ParticleFieldsAccess", "net.minecraft.client.particle.Particle", "legacyconnector$gravity", "", ""},
        {"ParticleSizeAccess", "net.minecraft.client.particle.SingleQuadParticle", "legacyconnector$size", "", ""},
    };

    @Test
    void eachIsPutWhereItsPlaceIs(@TempDir Path dir) throws Exception {
        List<String> lines = new ArrayList<>();
        for (String[] row : ROWS) if (!row[4].isEmpty()) lines.add(row[4] + "\tmod/Hooks\thook\t()V");
        assertEquals(List.of(), missing(dir, lines));
    }

    /** Without such a coremod the game's methods stay as they are, also when another place of the leaves' tick is hooked. */
    @Test
    void noneIsThereWithoutAHook(@TempDir Path dir) throws Exception {
        List<String> all = new ArrayList<>();
        for (String[] row : ROWS) all.add(row[1] + "." + row[2] + " " + row[3]);
        assertEquals(all, missing(dir, List.of("net/minecraft/block/BlockLeaves.func_149674_a(Lnet/minecraft/world/World;IIILjava/util/Random;)V"
                + "#replace:canSustainLeaves(Lnet/minecraft/world/IBlockAccess;III)Z\tmod/Hooks\thook\t()V")));
    }

    /** The rows whose handler is not called in the target method. */
    private static List<String> missing(Path dir, List<String> hooks) throws Exception {
        Path root = dir.resolve("root"), log = dir.resolve("log.txt"), argFile = dir.resolve("args"), list = dir.resolve("coremod-hooks-1.7.10.txt");
        put(root, "META-INF/services/org.spongepowered.asm.service.IGlobalPropertyService", FixtureMixinService.Properties.class.getName());
        String layer;
        try (InputStream in = CoremodPlaces1710MixinTest.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            layer = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        List<String> mixins = new ArrayList<>(), targets = new ArrayList<>();
        for (String[] row : ROWS) {
            assertTrue(layer.contains("\"" + row[0] + "\""), row[0] + " is registered");
            if (!mixins.contains("\"" + row[0] + "\"")) mixins.add("\"" + row[0] + "\"");
            if (!targets.contains(row[1])) targets.add(row[1]);
        }
        put(root, "places.json", "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"plugin\":\"org.kylebeep.legacyconnector.mixinplugin.LegacyMixinPlugin\","
                + "\"compatibilityLevel\":\"JAVA_21\",\"mixins\":" + mixins + ",\"injectors\":{\"defaultRequire\":1}}");
        Files.write(list, hooks);
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx768m\n-Dmixin.service=" + FixtureMixinService.class.getName() + "\n\"-Dlegacyconnector.coremodHooks=" + list.toString().replace('\\', '/')
                + "\"\n-cp\n\"" + cp + "\"\n");
        List<String> command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile, GameMixinRun.class.getName(),
                dir.resolve(simple(targets.getFirst())).toString(), "places.json"));
        command.addAll(targets);
        Process p = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(180, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        assertEquals(0, p.exitValue(), Files.readString(log));
        List<String> out = new ArrayList<>();
        for (String[] row : ROWS) {
            ClassNode c = new ClassNode();
            new ClassReader(Files.readAllBytes(dir.resolve(simple(row[1])))).accept(c, 0);
            boolean there = row[3].isEmpty() ? c.methods.stream().anyMatch(m -> m.name.equals(row[2])) : calls(c, row[2], "$legacyconnector$" + row[3]);
            if (!there) out.add(row[1] + "." + row[2] + " " + row[3]);
        }
        return out;
    }

    private static String simple(String name) {
        return name.substring(name.lastIndexOf('.') + 1) + ".class";
    }

    private static boolean calls(ClassNode c, String method, String handler) {
        for (MethodNode m : c.methods) {
            if (!m.name.equals(method)) continue;
            for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode call && call.name.endsWith(handler)) return true;
        }
        return false;
    }

    private static void put(Path root, String name, String text) throws Exception {
        Path file = root.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }
}
