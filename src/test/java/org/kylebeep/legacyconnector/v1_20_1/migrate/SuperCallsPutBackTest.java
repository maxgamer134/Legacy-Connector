package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.File;
import java.lang.invoke.MethodType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.IShearable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.v1_16_5.migrate.FolderPackResources1165;
import org.kylebeep.legacyconnector.v1_18_2.migrate.PackListing1182;
import org.kylebeep.legacyconnector.v1_19_2.migrate.PackResources1192;

/** A mod overrides an old method and calls super, and the super class answers the game's method of today by asking the object for its old one. */
class SuperCallsPutBackTest {
    private static final String SHEARED = "onSheared" + MethodType.methodType(List.class, Player.class, ItemStack.class, Level.class, BlockPos.class, int.class).toMethodDescriptorString();
    private static final String BY_DEPTH = "getResources"
            + MethodType.methodType(Collection.class, PackType.class, String.class, String.class, int.class, Predicate.class).toMethodDescriptorString();
    private static final String BY_LOCATION = "getResources"
            + MethodType.methodType(Collection.class, PackType.class, String.class, String.class, Predicate.class).toMethodDescriptorString();

    /** The sheep with the two methods the mixin gives it, one of them hooked. */
    public static class PutBack implements IShearable {
        final List<String> ran = new ArrayList<>();

        @Override
        public List<ItemStack> onSheared(Player player, ItemStack shears, Level level, BlockPos pos) {
            return onSheared(player, shears, level, pos, 3);
        }

        public List<ItemStack> onSheared(Player player, ItemStack shears, Level level, BlockPos pos, int fortune) {
            ran.add("sheep " + fortune);
            return new ArrayList<>();
        }
    }

    /** What the loader makes of a mod's sheep: the bridge, and the marked super call. */
    public static class ModSheep extends PutBack {
        private static final String ME = ModSheep.class.getName().replace('.', '/');

        @Override
        public List<ItemStack> onSheared(Player player, ItemStack shears, Level level, BlockPos pos) {
            if (SuperCalls.forward(this, SHEARED, ME)) return super.onSheared(player, shears, level, pos);
            return onSheared(player, shears, level, pos, 3);
        }

        @Override
        public List<ItemStack> onSheared(Player player, ItemStack shears, Level level, BlockPos pos, int fortune) {
            ran.add("mod");
            SuperCalls.enter(this, SHEARED, ME);
            try {
                return RoundCompat.onSheared(this, player, shears, level, pos, fortune, true);
            } finally {
                SuperCalls.exit();
            }
        }
    }

    @Test
    void aModsSheep() {
        var sheep = new ModSheep();
        sheep.onSheared(null, null, null, null);
        assertEquals(List.of("mod", "sheep 3"), sheep.ran);
    }

    /** Where nothing asks the old method, the super call goes to today's as before. */
    @Test
    void withoutThePutBackTodaysMethodIsAsked() {
        var asked = new ArrayList<String>();
        IShearable target = new PutBack() {
            @Override
            public List<ItemStack> onSheared(Player player, ItemStack shears, Level level, BlockPos pos) {
                asked.add("today");
                return List.of();
            }
        };
        SuperCalls.enter(target, SHEARED, target.getClass().getName().replace('.', '/'));
        try {
            RoundCompat.onSheared(target, null, null, null, null, 0, false);
        } finally {
            SuperCalls.exit();
        }
        assertEquals(List.of("today"), asked);
        assertNull(SuperCalls.oldSuper(target, "onSheared", MethodType.methodType(void.class)), "no such call is pending");
    }

    public static class ByDepth extends FolderPackResources1165 {
        private static final String ME = ByDepth.class.getName().replace('.', '/');
        int entries;

        public ByDepth(File folder) {
            super(folder);
        }

        @Override
        public Collection<ResourceLocation> getResources(PackType type, String namespace, String path, int depth, Predicate<String> filter) {
            entries++;
            SuperCalls.enter(this, BY_DEPTH, ME);
            try {
                return PackListing1182.getResources(this, type, namespace, path, depth, filter);
            } finally {
                SuperCalls.exit();
            }
        }

        @Override
        public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
            if (SuperCalls.forward(this, BY_DEPTH, ME)) super.listResources(type, namespace, path, output);
            else PackResources1192.list1182(this, type, namespace, path, output);
        }
    }

    public static class ByLocation extends FolderPackResources1165 {
        private static final String ME = ByLocation.class.getName().replace('.', '/');
        int entries;

        public ByLocation(File folder) {
            super(folder);
        }

        @Override
        public Collection<ResourceLocation> getResources(PackType type, String namespace, String path, Predicate<ResourceLocation> filter) {
            entries++;
            SuperCalls.enter(this, BY_LOCATION, ME);
            try {
                return PackListing1182.getResources(this, type, namespace, path, filter);
            } finally {
                SuperCalls.exit();
            }
        }

        @Override
        public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
            if (SuperCalls.forward(this, BY_LOCATION, ME)) super.listResources(type, namespace, path, output);
            else for (ResourceLocation id : getResources(type, namespace, path, id -> true)) output.accept(id, null);
        }
    }

    @Test
    void aModsFolderPack(@TempDir Path folder) throws Exception {
        var file = folder.resolve("assets/m/textures/block/stone.png");
        Files.createDirectories(file.getParent());
        Files.write(file, new byte[] {1});
        var found = new ArrayList<String>();
        var byDepth = new ByDepth(folder.toFile());
        byDepth.listResources(PackType.CLIENT_RESOURCES, "m", "textures", (id, in) -> found.add(id.toString()));
        var byLocation = new ByLocation(folder.toFile());
        byLocation.listResources(PackType.CLIENT_RESOURCES, "m", "textures", (id, in) -> found.add(id.toString()));
        assertEquals(List.of("m:textures/block/stone.png", "m:textures/block/stone.png"), found);
        assertEquals(1, byDepth.entries);
        assertEquals(1, byLocation.entries);
    }
}
