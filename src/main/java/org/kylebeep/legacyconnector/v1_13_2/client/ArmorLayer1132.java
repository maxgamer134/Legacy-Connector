package org.kylebeep.legacyconnector.v1_13_2.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Render1192;

/**
 * 1.13.2's {@code LayerBipedArmor(renderer)}: it made its models itself, in {@code initArmor()} at the end of its constructor (read in 1.13.2: humanoid models
 * 0.5 larger for the leggings and 1 larger for the rest). A mod's armor layer overrides that method and sets the two fields. {@code RenderLayers1132Pass}.
 */
@SuppressWarnings({"rawtypes", "unchecked"}) // raw like the legacy callers
public class ArmorLayer1132 extends HumanoidArmorLayer {
    protected EntityModel innerModel;
    protected EntityModel outerModel;

    public ArmorLayer1132(LivingEntityRenderer renderer) {
        super(renderer, humanoid(0.5F), humanoid(1.0F), Render1192.modelManager(renderer));
        func_177177_a();
    }

    /** {@code initArmor()}. */
    protected void func_177177_a() {
        this.innerModel = humanoid(0.5F);
        this.outerModel = humanoid(1.0F);
    }

    @Override
    public HumanoidModel getArmorModel(EquipmentSlot slot) {
        return pick(slot, this.innerModel, this.outerModel, super.getArmorModel(slot));
    }

    /** 1.13.2's {@code getModelFromSlot}: the leggings' model for the legs. A model that is no humanoid cannot be worn here, the game's own is taken. */
    static HumanoidModel pick(EquipmentSlot slot, EntityModel inner, EntityModel outer, HumanoidModel own) {
        return (slot == EquipmentSlot.LEGS ? inner : outer) instanceof HumanoidModel model ? model : own;
    }

    private static HumanoidModel humanoid(float larger) {
        return new HumanoidModel(Render1165.humanoidRoot(larger));
    }
}
