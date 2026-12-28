package org.kylebeep.legacyconnector.v1_16_5.client;

import net.minecraft.client.model.object.skull.SkullModel;
import net.minecraft.client.model.geom.ModelPart;

/**
 * 1.16's {@code HumanoidHeadModel} (MCP {@code HumanoidHeadModel}): the player and zombie head block's model, a skull model with the hat layer over
 * it. 1.17 folded it into {@code SkullModel}, which bakes the same head and hat from {@code createHumanoidHeadLayer()} (64 x 64, hat at 32, 0
 * inflated by 0.25). Mods build it with {@code new} for their own head-shaped block entity renderers.
 */
public class HumanoidHeadModel1165 extends SkullModel {
    /** 1.16's {@code hat}: the overlay layer over the head (1.17's humanoid head layer has it as the head's child). */
    public final ModelPart hat;

    public HumanoidHeadModel1165() {
        this(SkullModel.createHumanoidHeadLayer().bakeRoot());
    }

    private HumanoidHeadModel1165(ModelPart root) {
        super(root);
        this.hat = root.getChild("head").getChild("hat");
    }
}
