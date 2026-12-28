package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.client.model.object.boat.BoatModel;
import net.minecraft.client.model.ListModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.BoatRenderer;
import net.minecraft.world.entity.vehicle.boat.Boat;

/**
 * 1.16's {@code BoatRenderer.model}: the one {@code BoatModel} every boat was drawn with. 1.21.1's renderer holds a model per boat type, so a read gets the
 * model of the boat the renderer is drawing ({@code BoatRendererLegacyModelMixin}), else an oak boat's model (the shape 1.16 drew every boat with).
 * A raft is no {@code BoatModel}: during its draw the read gets the oak model too.
 */
public final class BoatModels1165 {
    private BoatModels1165() {}

    /** The model of the boat the renderer draws now (null outside a draw). */
    public interface Drawing {
        ListModel<Boat> legacyconnector$drawing();
    }

    private static BoatModel oak;

    public static BoatModel model(BoatRenderer renderer) {
        ListModel<Boat> now = renderer instanceof Drawing d ? d.legacyconnector$drawing() : null;
        if (now instanceof BoatModel b) return b;
        if (oak == null) {
            oak = new BoatModel(net.minecraft.client.Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.createBoatModelName(Boat.Type.OAK)));
        }
        return oak;
    }
}
