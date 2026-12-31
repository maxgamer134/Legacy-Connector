package legacyconnector.v1_12_2.net.minecraftforge.common.util;

import com.mojang.authlib.GameProfile;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;

/**
 * Forge's fake player (machines that place, break and use as a player): a view of a NeoForge fake player. Mods constructing one get
 * a NeoForge fake player of their own, of the given profile in that world.
 */
public class FakePlayer extends EntityPlayerMP {
    public FakePlayer(legacyconnector.v1_12_2.net.minecraft.world.World world, GameProfile profile) {
        super(mcc$create(world, profile));
        org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.bind(this, mcc$entity); // what the game answers for it is this object
        mcc$fireConstructing(); // the original posted it for every entity constructed; the bridge does for the views it makes
    }

    /** The 1.12.2 constructor (a server world). */
    public FakePlayer(legacyconnector.v1_12_2.net.minecraft.world.WorldServer world, GameProfile profile) {
        super(mcc$create(world, profile));
        org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.bind(this, mcc$entity); // what the game answers for it is this object
        mcc$fireConstructing(); // the original posted it for every entity constructed; the bridge does for the views it makes
    }

    public FakePlayer(net.neoforged.neoforge.common.util.FakePlayer modern) {
        super(modern);
    }

    /** The view of the player {@link FakePlayerFactory} keeps, where another object of a mod stood for it. */
    static FakePlayer mcc$kept(net.neoforged.neoforge.common.util.FakePlayer modern) {
        var view = new FakePlayer(modern);
        org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.bind(view, modern);
        view.mcc$fireConstructing();
        return view;
    }

    private static net.neoforged.neoforge.common.util.FakePlayer mcc$create(legacyconnector.v1_12_2.net.minecraft.world.World world, GameProfile profile) {
        var level = world == null ? null : world.mcc$level();
        if (!(level instanceof net.minecraft.server.level.ServerLevel sl)) {
            throw new IllegalStateException("A fake player needs a server world");
        }
        return org.kylebeep.legacyconnector.core.LegacyFakePlayers.made(sl, profile);
    }

    @Override
    public boolean canUseCommand(int permLevel, String commandName) {
        return false;
    }

    @Override
    public void sendStatusMessage(legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent message, boolean actionBar) {
    }

    @Override
    public void sendMessage(legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent component) {
    }

    @Override
    public boolean isEntityInvulnerable(legacyconnector.v1_12_2.net.minecraft.util.DamageSource source) {
        return true;
    }

    @Override
    public boolean canAttackPlayer(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        return false;
    }

    @Override
    public void onDeath(legacyconnector.v1_12_2.net.minecraft.util.DamageSource source) {
    }

    /** A fake player never holds an item in use. */
    @Override
    protected void updateItemUse(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack, int eatingParticleCount) {
    }

    @Override
    public void onUpdate() {
    }
}
