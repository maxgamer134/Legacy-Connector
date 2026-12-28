package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.List;
import java.util.Map;
import net.minecraft.client.model.object.boat.BoatModel;
import net.minecraft.client.model.ChestBoatModel;
import net.minecraft.client.model.ChestRaftModel;
import net.minecraft.client.model.object.boat.RaftModel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** {@code new BoatModel(root, chest)} of 1.19.2 code given the raft layer of the bamboo type (ATM8 client run 25) still builds a boat. */
class BoatModel1192Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aBoatLayerBuildsItsBoat() {
        assertInstanceOf(BoatModel.class, Render1192.boatModel(BoatModel.createBoatModel().bakeRoot(), false));
        assertInstanceOf(ChestBoatModel.class, Render1192.boatModel(ChestBoatModel.createBodyModel().bakeRoot(), true));
    }

    @Test
    void aRaftLayerStillBuildsABoat() {
        assertNotNull(Render1192.boatModel(RaftModel.createRaftModel().bakeRoot(), false));
        assertInstanceOf(ChestBoatModel.class, Render1192.boatModel(ChestRaftModel.createBodyModel().bakeRoot(), true));
    }
}
