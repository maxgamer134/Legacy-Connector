package legacyconnector.v1_20_1.net.minecraftforge.event.entity.living;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;

/** Forge 1.20.1's reinforcement event; posted by {@code ZombieAid1201} (see {@link ZombieEvent}). */
public class ZombieEvent$SummonAidEvent extends ZombieEvent {
    private Zombie customSummonedAid;
    private final Level level;
    private final int x;
    private final int y;
    private final int z;
    private final LivingEntity attacker;
    private final double summonChance;

    public ZombieEvent$SummonAidEvent(Zombie zombie, Level level, int x, int y, int z, LivingEntity attacker, double summonChance) {
        super(zombie);
        this.customSummonedAid = null;
        this.level = level;
        this.x = x;
        this.y = y;
        this.z = z;
        this.attacker = attacker;
        this.summonChance = summonChance;
    }

    public Zombie getSummoned() {
        return customSummonedAid;
    }

    /** Forge 47's name for the zombie a listener supplied as reinforcement (null: the game spawns its own). */
    public Zombie getCustomSummonedAid() {
        return customSummonedAid;
    }

    public void setCustomSummonedAid(Zombie customSummonedAid) {
        this.customSummonedAid = customSummonedAid;
    }

    public Level getLevel() {
        return level;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getZ() {
        return z;
    }

    public LivingEntity getAttacker() {
        return attacker;
    }

    public double getSummonChance() {
        return summonChance;
    }
}
