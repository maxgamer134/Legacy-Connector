package testmod1122;

/** A mod entity (outside the layer's packages) for HostHookForwards1122Test. */
public class HookEntity extends legacyconnector.v1_12_2.net.minecraft.entity.Entity {
    public boolean attackable = true;
    public boolean immune;
    public int attackCalls;
    public int explosionCalls;

    public HookEntity(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    @Override
    public boolean canBeAttackedWithItem() {
        attackCalls++;
        return attackable && super.canBeAttackedWithItem();
    }

    @Override
    public boolean isImmuneToExplosions() {
        explosionCalls++;
        return immune || super.isImmuneToExplosions();
    }

    public boolean godMode;
    public boolean immovable;

    @Override
    public boolean getIsInvulnerable() {
        return godMode || super.getIsInvulnerable();
    }

    public boolean ridesNothing;
    public boolean steersHere;
    public legacyconnector.v1_12_2.net.minecraft.entity.Entity part;

    @Override
    public boolean canPassengerSteer() {
        return steersHere;
    }

    @Override
    public boolean isEntityEqual(legacyconnector.v1_12_2.net.minecraft.entity.Entity other) {
        return other == part || super.isEntityEqual(other);
    }

    @Override
    public boolean canBeRidden(legacyconnector.v1_12_2.net.minecraft.entity.Entity vehicle) {
        return !ridesNothing && super.canBeRidden(vehicle);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction getPushReaction() {
        return immovable ? legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction.BLOCK : super.getPushReaction();
    }
}
