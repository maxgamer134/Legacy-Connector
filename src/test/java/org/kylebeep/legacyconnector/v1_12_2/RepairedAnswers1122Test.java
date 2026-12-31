package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldServer;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader;
import legacyconnector.v1_12_2.net.minecraftforge.event.RegistryEvent;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistry;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** Answers of 1.12.2 and its Forge that were empty in the layer, as read from the original's bytecode. */
class RepairedAnswers1122Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    /** A world of one height with the living things a test puts there; the sky is seen from {@code roof} up. */
    public static final class Storm extends WorldServer {
        int ground, roof;
        List<?> living;
        AxisAlignedBB asked;

        private Storm() {
            super((net.minecraft.world.level.LevelAccessor) null);
        }

        static Storm of(int ground, int roof, List<?> living) throws ReflectiveOperationException {
            Storm storm = Allocated.of(Storm.class);
            storm.ground = ground;
            storm.roof = roof;
            storm.living = living;
            Allocated.set(storm, World.class, "rand", new Random(1));
            return storm;
        }

        BlockPos strike(int x, int z) {
            return adjustPosToNearbyEntity(new BlockPos(x, 0, z));
        }

        @Override
        public BlockPos getPrecipitationHeight(BlockPos pos) {
            return new BlockPos(pos.getX(), ground, pos.getZ());
        }

        @Override
        public int getHeight() {
            return 256;
        }

        @Override
        public boolean canSeeSky(BlockPos pos) {
            return pos.getY() >= roof;
        }

        @Override
        public List getEntitiesWithinAABB(Class type, AxisAlignedBB box) {
            asked = box;
            return living;
        }
    }

    @Test
    void lightningGoesForWhoStandsUnderTheSky() throws ReflectiveOperationException {
        var player = new EntityPlayerMP(AServerPlayer.of(BlocksLevel.of(Map.of()), GameType.SURVIVAL));
        player.setPosition(12.5D, 65.0D, 9.5D);
        var open = Storm.of(64, 60, List.of(player));
        assertEquals(player.getPosition(), open.strike(10, 10));
        assertEquals(7.0D, open.asked.minX, "three blocks around the column");
        assertEquals(61.0D, open.asked.minY);
        assertEquals(259.0D, open.asked.maxY);
        assertEquals(new BlockPos(10, 64, 10), Storm.of(64, 80, List.of(player)).strike(10, 10), "under a roof");
        assertEquals(new BlockPos(10, 64, 10), Storm.of(64, 60, List.of()).strike(10, 10));
        assertEquals(new BlockPos(10, 1, 10), Storm.of(-1, 60, List.of()).strike(10, 10), "two up from a column without ground");
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aRegisterEventKeepsTheNameItWasMadeWith() {
        var registry = (IForgeRegistry) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {IForgeRegistry.class},
                (proxy, method, args) -> method.getName().equals("getRegistrySuperType") ? Item.class : null);
        var name = new ResourceLocation("testmod", "machines");
        var event = new RegistryEvent.Register(name, registry);
        assertSame(name, event.getName());
        assertSame(registry, event.getRegistry());
        assertEquals("minecraft:items", new RegistryEvent.Register(registry).getName().toString(), "without a name: the kind of the registry");
    }

    @Test
    void anItemsModelsAreNamed() throws ReflectiveOperationException {
        Item item = new Item();
        ModelLoader.setCustomModelResourceLocation(item, 0, new ModelResourceLocation("testmod:gem", "inventory"));
        ModelLoader.setCustomModelResourceLocation(item, 1, new ModelResourceLocation("testmod:gem", "inventory"));
        ModelLoader.setCustomModelResourceLocation(item, 3, new ModelResourceLocation("testmod:gem_cut", "inventory"));
        assertEquals(List.of("testmod:gem#inventory", "testmod:gem_cut#inventory"), Allocated.of(ModelLoader.class).getVariantNames(item));
    }
}
