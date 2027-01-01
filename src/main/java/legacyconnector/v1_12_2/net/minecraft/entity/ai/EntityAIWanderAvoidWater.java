package legacyconnector.v1_12_2.net.minecraft.entity.ai;

import legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;

/** Wanders to places on land, seldom to any other. */
public class EntityAIWanderAvoidWater extends EntityAIWander {
    protected final float probability;

    public EntityAIWanderAvoidWater(EntityCreature creature, double speed) {
        this(creature, speed, 0.001F);
    }

    public EntityAIWanderAvoidWater(EntityCreature creature, double speed, float probability) {
        super(creature, speed);
        this.probability = probability;
    }

    @Override
    protected Vec3d getPosition() {
        if (entity.isInWater()) {
            Vec3d land = RandomPositionGenerator.getLandPos(entity, 15, 7);
            return land == null ? super.getPosition() : land;
        }
        return entity.getRNG().nextFloat() >= probability ? RandomPositionGenerator.getLandPos(entity, 10, 7) : super.getPosition();
    }
}
