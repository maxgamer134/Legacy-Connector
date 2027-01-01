package legacyconnector.v1_7_10.net.minecraft.entity.ai;

import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityVillager;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;

/** A villager that is trading looks at its customer: {@link EntityAIWatchClosest} with another choice of whom to watch. */
public class EntityAILookAtTradePlayer extends EntityAIWatchClosest {
    private final EntityVillager theMerchant;

    public EntityAILookAtTradePlayer(EntityVillager villager) {
        super(villager, EntityPlayer.class, 8.0F);
        this.theMerchant = villager;
    }

    @Override
    public boolean shouldExecute() {
        if (!theMerchant.isTrading()) return false;
        closestEntity = theMerchant.getCustomer();
        return closestEntity != null;
    }
}
