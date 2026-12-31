package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockGrass;
import legacyconnector.v1_7_10.net.minecraft.block.BlockMycelium;
import legacyconnector.v1_7_10.net.minecraft.block.BlockSnow;
import legacyconnector.v1_7_10.net.minecraft.block.BlockTrapDoor;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's grass or mycelium that inherits {@code getIcon(world, x, y, z, side)}: 1.7.10's BlockGrass and BlockMycelium give the sides another icon under snow. */
class SnowySides1710Test {
    private static boolean noMods;

    @BeforeAll
    static void boot(@TempDir Path dir) {
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(dir);
        GameForTests.boot();
        // the dirt under grass looks for its picture in the mods' files
        noMods = ModList.get() == null;
        if (noMods) ModList.of(List.of(), List.of());
    }

    /** Other tests ask whether there is a mod list. */
    @AfterAll
    static void forget() throws ReflectiveOperationException {
        if (!noMods) return;
        var list = ModList.class.getDeclaredField("INSTANCE");
        list.setAccessible(true);
        list.set(null, null);
    }

    private static final class Grass extends BlockGrass {
    }

    private static final class Mycelium extends BlockMycelium {
    }

    private static final class Snow extends BlockSnow {
    }

    private static final class Trapdoor extends BlockTrapDoor {
        Trapdoor() {
            super(Material.wood);
        }
    }

    private static final class Plain extends Block {
        Plain() {
            super(Material.rock);
        }
    }

    private static <T extends Block> T withIcons(T block) {
        block.setBlockTextureName("shapes:ground");
        block.registerBlockIcons(name -> (IIcon) Proxy.newProxyInstance(SnowySides1710Test.class.getClassLoader(), new Class<?>[] {IIcon.class},
                (self, method, args) -> switch (method.getName()) {
                    case "getIconName", "toString" -> name;
                    case "equals" -> self == args[0];
                    case "hashCode" -> name.hashCode();
                    default -> method.getReturnType() == int.class ? (Object) 16 : (Object) 0F;
                }));
        return block;
    }

    /** The block at y 64 with another on top. */
    private static IBlockAccess under(Block block, Block above) {
        return (IBlockAccess) Proxy.newProxyInstance(SnowySides1710Test.class.getClassLoader(), new Class<?>[] {IBlockAccess.class}, (self, method, args) ->
                switch (method.getName()) {
                    case "getBlock" -> (int) args[1] == 64 ? block : above;
                    case "getBlockMetadata" -> 0;
                    default -> throw new AssertionError(method.getName());
                });
    }

    @Test
    void onlyThePlacesUnderSnowAreDrawnAnew() {
        for (Block ground : new Block[] {withIcons(new Grass()), withIcons(new Mycelium())}) {
            String what = ground.getClass().getSimpleName();
            assertSame(VanillaBlockRenderers.OTHER_ICONS, VanillaBlockRenderers.inFront(ground, 0), what);
            assertNull(VanillaBlockRenderers.forBlock(ground, 0), what + " keeps its model");
            assertTrue(StateShapes1710.otherIcons(ground, under(ground, new Snow()), 0, 64, 0), what + " under snow");
            assertFalse(StateShapes1710.otherIcons(ground, under(ground, new Plain()), 0, 64, 0), what + " under stone");
        }
        assertNull(VanillaBlockRenderers.inFront(new Trapdoor(), 0));
        assertNull(VanillaBlockRenderers.inFront(new Plain(), 0));
    }
}
