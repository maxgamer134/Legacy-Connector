package legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.client.entity.EntityOtherPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EnumPlayerModelParts;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** LayerElytra.doRenderLayer's choice of texture: own elytra, else the shown cape, else textures/entity/elytra.png. */
class ElytraTexture1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    static class Stub extends EntityOtherPlayerMP {
        boolean listed, showsCape;
        ResourceLocation elytra, cape;

        Stub() {
            super((net.minecraft.world.entity.player.Player) null); // never called: made by Allocated
        }

        @Override
        public boolean hasPlayerInfo() {
            return listed;
        }

        @Override
        public ResourceLocation getLocationElytra() {
            return elytra;
        }

        @Override
        public ResourceLocation getLocationCape() {
            return cape;
        }

        @Override
        public boolean isWearing(EnumPlayerModelParts part) {
            return showsCape && part == EnumPlayerModelParts.CAPE;
        }
    }

    private static String path(Stub player) {
        return LayerElytra.mcc$texture(player).getPath();
    }

    @Test
    void ownElytraThenShownCapeThenPlain() throws Exception {
        var player = Allocated.of(Stub.class);
        player.listed = true;
        player.showsCape = true;
        player.elytra = new ResourceLocation("test", "elytra_of_mine");
        player.cape = new ResourceLocation("test", "cape_of_mine");
        assertEquals("elytra_of_mine", path(player));
        player.elytra = null;
        assertEquals("cape_of_mine", path(player));
        player.showsCape = false;
        assertEquals("textures/entity/elytra.png", path(player));
        player.showsCape = true;
        player.cape = null;
        assertEquals("textures/entity/elytra.png", path(player));
        player.listed = false; // not in the tab list: no cape either
        player.cape = new ResourceLocation("test", "cape_of_mine");
        assertEquals("textures/entity/elytra.png", path(player));
    }
}
