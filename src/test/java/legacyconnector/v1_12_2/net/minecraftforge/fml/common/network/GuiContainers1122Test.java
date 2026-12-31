package legacyconnector.v1_12_2.net.minecraftforge.fml.common.network;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.DummyModContainer;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModMetadata;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code NetworkRegistry} asks the mod's GUI handler for the client's screen and the server's container. */
class GuiContainers1122Test {
    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    private static final class Box extends Container {
        @Override public boolean canInteractWith(EntityPlayer player) {
            return true;
        }
    }

    private static final class WithScreens {
    }

    private static final class WithoutScreens {
    }

    private static DummyModContainer container(String id, Object mod) {
        var metadata = new ModMetadata();
        metadata.modId = id;
        return new DummyModContainer(metadata) {
            @Override public Object getMod() {
                return mod;
            }
        };
    }

    @Test
    void theHandlersScreenAndContainerAreHandedOn() throws Exception {
        var box = Allocated.of(Box.class);
        var screen = new Object();
        var asked = new int[4];
        var mod = new WithScreens();
        NetworkRegistry.INSTANCE.registerGuiHandler(mod, new IGuiHandler() {
            @Override public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
                return box;
            }

            @Override public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
                asked[0] = id;
                asked[1] = x;
                asked[2] = y;
                asked[3] = z;
                return screen;
            }
        });
        var container = container("answers_screens", mod);

        assertSame(screen, NetworkRegistry.INSTANCE.getLocalGuiContainer(container, null, 7, null, 1, 2, 3));
        assertArrayEquals(new int[] {7, 1, 2, 3}, asked);
        assertSame(box, NetworkRegistry.INSTANCE.getRemoteGuiContainer(container, null, 7, null, 1, 2, 3));
    }

    @Test
    void aModWithoutAHandlerHasNoServerContainer() {
        var container = container("answers_no_screens", new WithoutScreens());
        assertNull(NetworkRegistry.INSTANCE.getRemoteGuiContainer(container, null, 7, null, 1, 2, 3));
    }
}
