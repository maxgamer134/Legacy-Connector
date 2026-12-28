package legacyconnector.v1_20_1.net.minecraftforge.event.entity.living;

import net.minecraft.world.entity.monster.zombie.Zombie;
import net.neoforged.neoforge.event.entity.EntityEvent;

/**
 * Forge 1.20.1's zombie event base ({@code ZombieEvent}) and its reinforcement request ({@code ZombieEvent.SummonAidEvent}, a result event a mod answers
 * with ALLOW or DENY). NeoForge 1.21.1 dropped the hook; {@code ZombieAid1201} posts the request in the middle of {@code Zombie.hurt}, where Forge did.
 */
public class ZombieEvent extends EntityEvent {
    public ZombieEvent(Zombie zombie) {
        super(zombie);
    }

    public Zombie getEntity() {
        return (Zombie) super.getEntity();
    }
}
