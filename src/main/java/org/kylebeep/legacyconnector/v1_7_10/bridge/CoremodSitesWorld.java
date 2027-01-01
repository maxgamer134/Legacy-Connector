package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * More 1.7.10 coremod places on the modern game ({@link CoremodSites} holds the catalog's first part): block changes in a chunk, the
 * enderman's mask check, keeping the inventory on death, a potion effect being applied, lava setting fire. Values are legacy views.
 */
public final class CoremodSitesWorld {
    private CoremodSitesWorld() {}

    private static final Class<?> CHUNK = legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk.class;
    private static final Class<?> BLOCK = legacyconnector.v1_7_10.net.minecraft.block.Block.class;
    private static final Class<?> WORLD = legacyconnector.v1_7_10.net.minecraft.world.World.class;
    private static final Class<?> LIVING = legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase.class;
    private static final Class<?> PLAYER = legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class;
    private static final Class<?> EFFECT = legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.class;
    private static final String SET_BLOCK = "net/minecraft/world/chunk/Chunk.func_150807_a(IIILnet/minecraft/block/Block;I)Z";
    private static final String SET_META = "net/minecraft/world/chunk/Chunk.func_76589_b(IIII)Z";

    /** Chunk.func_150807_a / setBlockMetadata, before the change. Values: chunk, x and z in the chunk, y, the new block, its metadata. */
    public static final Site SET_BLOCK_PRE = CoremodSites.site("block about to change in a chunk",
            new Class<?>[] {CHUNK, int.class, int.class, int.class, BLOCK, int.class},
            SET_BLOCK + "#after:iload 3", SET_META + "#after:aload 0");

    /** The same, after the change. Values: chunk, x and z in the chunk, y. */
    public static final Site SET_BLOCK_POST = CoremodSites.site("block changed in a chunk", new Class<?>[] {CHUNK, int.class, int.class, int.class},
            SET_BLOCK + "#after:putfield net/minecraft/world/chunk/Chunk.field_76643_l Z",
            SET_META + "#after:putfield net/minecraft/tileentity/TileEntity.field_145847_g I");

    private static final String HARVEST = "net/minecraft/block/Block.func_149636_a(Lnet/minecraft/world/World;Lnet/minecraft/entity/player/EntityPlayer;IIII)V";

    /**
     * Block.harvestBlock (the base method: blocks that keep it or call it from their own), first thing, where it loads the player to award the mining stat:
     * mods that bracket a player's harvest (vein miners, drop collectors) start here. Also reached by the 1.4.7 to 1.6.4 lists, whose {@code func_71893_a}
     * the loader joins to this id. Values: block, world, player, x, y, z, metadata.
     */
    public static final Site HARVEST_START = CoremodSites.site("block harvested by a player: start",
            new Class<?>[] {BLOCK, WORLD, PLAYER, int.class, int.class, int.class, int.class}, HARVEST + "#after:aload 2");

    /** The same, last thing (after the drops). Values: block, world, player, x, y, z, metadata. */
    public static final Site HARVEST_END = CoremodSites.site("block harvested by a player: end",
            new Class<?>[] {BLOCK, WORLD, PLAYER, int.class, int.class, int.class, int.class}, HARVEST + "#tail");

    /** EntityEnderman.shouldAttackPlayer, where it checks for a pumpkin: true when the player counts as masked. Values: player, enderman. */
    public static final Site ENDER_MASK = CoremodSites.site("enderman: the player is masked", new Class<?>[] {PLAYER, LIVING},
            "net/minecraft/entity/monster/EntityEnderman.func_70821_d(Lnet/minecraft/entity/player/EntityPlayer;)Z#replace:func_77973_b()Lnet/minecraft/item/Item;")
            .returns(boolean.class);

    /** EntityPlayerMP.onDeath, where it reads the keepInventory game rule: true keeps the inventory. Value: player. */
    public static final Site KEEP_INVENTORY = CoremodSites.site("player keeps the inventory on death", new Class<?>[] {PLAYER},
            "net/minecraft/entity/player/EntityPlayerMP.func_70645_a(Lnet/minecraft/util/DamageSource;)V#replace:func_82736_K()Lnet/minecraft/world/GameRules;",
            // the same rule read in EntityPlayer.onDeath (the base class drops the inventory there too; some builds of a coremod patch that one)
            "net/minecraft/entity/player/EntityPlayer.func_70645_a(Lnet/minecraft/util/DamageSource;)V#replace:func_82736_K()Lnet/minecraft/world/GameRules;")
            .returns(boolean.class);

    /** EntityLivingBase.addPotionEffect, first thing: the hook answers the effect to apply. Values: effect, entity. */
    public static final Site APPLY_EFFECT = CoremodSites.site("potion effect applied", new Class<?>[] {EFFECT, LIVING},
            "net/minecraft/entity/EntityLivingBase.func_70690_d(Lnet/minecraft/potion/PotionEffect;)V#after:aload 1");

    /** BlockStaticLiquid.isFlammable: whether lava sets the block at the position on fire. Values: the liquid, world, x, y, z. */
    public static final Site LAVA_FIRE = CoremodSites.site("lava sets a block on fire", new Class<?>[] {BLOCK, WORLD, int.class, int.class, int.class},
            "net/minecraft/block/BlockStaticLiquid.func_149817_o(Lnet/minecraft/world/World;III)Z#replace:func_147439_a(III)Lnet/minecraft/block/Block;")
            .returns(boolean.class);

    private static final String TICK = "#replace:func_149674_a(Lnet/minecraft/world/World;IIILjava/util/Random;)V";

    /** WorldServer's random block ticks: the hook stands in for the block's tick (DragonAPI's block-tick event). Values: block, world, x, y, z, random. */
    public static final Site RANDOM_TICK = CoremodSites.site("random block tick", new Class<?>[] {BLOCK, WORLD, int.class, int.class, int.class, java.util.Random.class},
            "net/minecraft/world/WorldServer.func_147456_g()V" + TICK).named("NATURAL");

    /**
     * WorldServer's scheduled block ticks, the same (legacy and vanilla blocks: a modern mod's block's scheduled tick is no legacy updateTick). 1.7.10's
     * immediate mode ({@code func_147454_a}, generation) has no counterpart: 1.21 queues the tick, which then comes through here.
     */
    public static final Site SCHEDULED_TICK = CoremodSites.site("scheduled block tick", new Class<?>[] {BLOCK, WORLD, int.class, int.class, int.class, java.util.Random.class},
            "net/minecraft/world/WorldServer.func_72955_a(Z)Z" + TICK,
            "net/minecraft/world/WorldServer.func_147454_a(IIILnet/minecraft/block/Block;II)V" + TICK).named("SCHEDULED");

    /** EntityEnderman.attackEntityFrom, where it decides to dodge by teleporting (indirect hits): true dodges. Values: enderman, source, amount. */
    public static final Site ENDER_DODGE = CoremodSites.site("enderman dodges a hit by teleporting",
            new Class<?>[] {LIVING, legacyconnector.v1_7_10.net.minecraft.util.DamageSource.class, float.class},
            "net/minecraft/entity/monster/EntityEnderman.func_70097_a(Lnet/minecraft/util/DamageSource;F)Z#before:ifeq").returns(boolean.class);

    private static final Class<?> SPAWNER = legacyconnector.v1_7_10.net.minecraft.tileentity.MobSpawnerBaseLogic.class;
    private static final Class<?> ENTITY = legacyconnector.v1_7_10.net.minecraft.entity.Entity.class;

    /** ItemHoe.onItemUse, where it sets the tilled farmland: the hook sets it in its place (DragonAPI's till event). Values: world, x, y, z. */
    public static final Site TILL = CoremodSites.site("hoe tills a block", new Class<?>[] {WORLD, int.class, int.class, int.class},
            "net/minecraft/item/ItemHoe.func_77648_a(Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/world/World;IIIIFFF)Z"
                    + "#replace:func_147449_b(IIILnet/minecraft/block/Block;)Z");

    /** MobSpawnerBaseLogic.updateSpawner, the spawned mob's getCanSpawnHere: true lets it spawn. Values: mob, spawner. */
    public static final Site SPAWNER_MOB = CoremodSites.site("spawner: the mob may spawn here", new Class<?>[] {LIVING, SPAWNER},
            "net/minecraft/tileentity/MobSpawnerBaseLogic.func_98278_g()V#replace:func_70601_bi()Z").returns(boolean.class);

    /** MobSpawnerBaseLogic.isActivated, the player range check: true activates the spawner. Value: spawner. */
    public static final Site SPAWNER_PLAYER = CoremodSites.site("spawner: a player is near", new Class<?>[] {SPAWNER},
            // also where the coremod replaced the whole method: the game's own spawner never calls the shim's
            CoremodSites.withSwapped("net/minecraft/tileentity/MobSpawnerBaseLogic.func_98279_f()Z#replace:func_98271_a()Lnet/minecraft/world/World;")).returns(boolean.class);

    /** The places that are game events rather than code (tilling and trampling come with NeoForge events of their own). */
    static void register(net.neoforged.bus.api.IEventBus gameBus) {
        if (SPAWN_LIGHT.listed()) gameBus.addListener(CoremodSitesWorld::spawnLight);
        if (ENTITY_UPDATE.listed()) gameBus.addListener(CoremodSitesWorld::entityUpdate);
        if (VILLAGER_TRADE.listed()) gameBus.addListener(CoremodSitesWorld::villagerTrade);
        if (TRACKING_STARTS.listed()) gameBus.addListener(CoremodSitesWorld::trackingStarts);
        if (FIRE_ASPECT.listed()) gameBus.addListener(CoremodSitesWorld::fireAspect);
        if (LOSES_AIR.listed()) {
            gameBus.addListener((net.neoforged.neoforge.event.entity.living.LivingBreatheEvent e) -> {
                // the hook answers only "is it in water" (1.7.10's check); water breathing, aquatic mobs and invulnerable players still breathe
                LivingEntity entity = e.getEntity();
                Boolean loses = losesAir(entity);
                if (loses == null) return;
                if (!loses) e.setCanBreathe(true);
                else if (!entity.canBreatheUnderwater() && !entity.hasEffect(net.minecraft.world.effect.MobEffects.WATER_BREATHING)
                        && !(entity instanceof net.minecraft.world.entity.player.Player p && p.getAbilities().invulnerable)) e.setCanBreathe(false);
            });
        }
        if (TILL.listed()) {
            gameBus.addListener((net.neoforged.neoforge.event.level.BlockEvent.BlockToolModificationEvent e) -> {
                if (e.isSimulated() || e.getItemAbility() != net.neoforged.neoforge.common.ItemAbilities.HOE_TILL || !(e.getLevel() instanceof ServerLevel level)) return;
                BlockState result = e.getFinalState();
                if (result == null || !result.is(net.minecraft.world.level.block.Blocks.FARMLAND) || !TILL.active()) return;
                BlockPos pos = e.getPos();
                // the hook sets the farmland itself (as it did in place of the game's call); the game's own setBlock then sets the same state
                TILL.stands(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ());
            });
        }
    }

    /** The legacy view of the spawner block at the position, or null (a minecart spawner, or no block entity). */
    private static legacyconnector.v1_7_10.net.minecraft.tileentity.MobSpawnerBaseLogic spawner(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.SpawnerBlockEntity host
                ? new legacyconnector.v1_7_10.net.minecraft.tileentity.MobSpawnerBaseLogic(host) : null;
    }

    /** {@link #SPAWNER_MOB}: the hook's answer, or null to leave it to the game. */
    public static Boolean spawnerMobAllowed(net.minecraft.world.entity.Mob mob, ServerLevel level, BlockPos pos) {
        if (!SPAWNER_MOB.active()) return null;
        var logic = spawner(level, pos);
        if (logic == null) return null;
        Object[] a = SPAWNER_MOB.answer(EntityBridge.wrap(mob), logic);
        return a != null && a[0] instanceof Boolean b ? b : null;
    }

    /** Whether a hook answers for {@code MobSpawnerBaseLogic.isActivated}, at its head or in place of the player check. */
    public static boolean spawnerListed() {
        return SPAWNER_PLAYER.listed() || CoremodSitesEdits.SPAWNER_ACTIVE.listed();
    }

    /** {@link CoremodSitesEdits#SPAWNER_ACTIVE}: what a hook at the head answers, or null. */
    public static Boolean spawnerAnswer(legacyconnector.v1_7_10.net.minecraft.tileentity.MobSpawnerBaseLogic logic) {
        return CoremodSitesEdits.SPAWNER_ACTIVE.active() ? CoremodSitesEdits.SPAWNER_ACTIVE.answers(logic) : null;
    }

    /** {@link #SPAWNER_PLAYER}: the hook's answer, or null to leave it to the game. */
    public static Boolean spawnerActivated(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel sl) || !sl.getServer().isSameThread() || !SPAWNER_PLAYER.active() && !CoremodSitesEdits.SPAWNER_ACTIVE.active()) return null;
        var logic = spawner(level, pos);
        if (logic == null) return null;
        Boolean first = spawnerAnswer(logic);
        if (first != null || !SPAWNER_PLAYER.active()) return first;
        Object[] a = SPAWNER_PLAYER.answer(logic);
        return a != null && a[0] instanceof Boolean b ? b : null;
    }

    private static final Class<?> STACK = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class;
    private static final Class<?> ITEM = legacyconnector.v1_7_10.net.minecraft.item.Item.class;
    private static final Class<?> SOURCE = legacyconnector.v1_7_10.net.minecraft.util.DamageSource.class;

    /** EnchantmentHelper.func_152377_a, last thing: the melee damage bonus of a weapon against a creature type. Values: bonus, weapon, attribute. */
    public static final Site MELEE_BONUS = CoremodSites.site("melee damage bonus of a weapon",
            new Class<?>[] {float.class, STACK, legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureAttribute.class},
            "net/minecraft/enchantment/EnchantmentHelper.func_152377_a(Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/EnumCreatureAttribute;)F#tail")
            .returns(float.class);

    /** EnchantmentHelper.getEnchantmentModifierLiving, last thing: the melee damage bonus against a target. Values: bonus, attacker, target. */
    public static final Site MELEE_BONUS_LIVING = CoremodSites.site("melee damage bonus against a target", new Class<?>[] {float.class, LIVING, LIVING},
            "net/minecraft/enchantment/EnchantmentHelper.func_77512_a(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/entity/EntityLivingBase;)F#tail")
            .returns(float.class);

    /** EnchantmentHelper.getKnockbackModifier, last thing: extra knockback of a melee hit. Values: knockback, attacker, target. */
    public static final Site MELEE_KNOCKBACK = CoremodSites.site("melee knockback bonus", new Class<?>[] {int.class, LIVING, LIVING},
            "net/minecraft/enchantment/EnchantmentHelper.func_77507_b(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/entity/EntityLivingBase;)I#tail")
            .returns(int.class);

    /** EnchantmentHelper.getEnchantmentModifierDamage, last thing: armor's protection points against a source. Values: points, equipment, source. */
    public static final Site ARMOR_PROTECTION = CoremodSites.site("armor protection against a damage source",
            new Class<?>[] {int.class, java.lang.reflect.Array.newInstance(STACK, 0).getClass(), SOURCE},
            "net/minecraft/enchantment/EnchantmentHelper.func_77508_a([Lnet/minecraft/item/ItemStack;Lnet/minecraft/util/DamageSource;)I#tail")
            .returns(int.class);

    /** The melee attacker of a hit (the entity that swung, not a projectile's owner), or null. */
    private static LivingEntity meleeAttacker(net.minecraft.world.damagesource.DamageSource source) {
        return source != null && source.getDirectEntity() instanceof LivingEntity l && source.getEntity() == l ? l : null;
    }

    /** {@link #MELEE_BONUS}/{@link #MELEE_BONUS_LIVING}: the hit's damage with the hooks' bonus (modern total in, modern total out). */
    public static float meleeDamage(net.minecraft.world.entity.Entity target, net.minecraft.world.damagesource.DamageSource source, float base, float total) {
        if (!(MELEE_BONUS.active() || MELEE_BONUS_LIVING.active()) || !(target instanceof LivingEntity victim)) return total;
        LivingEntity attacker = meleeAttacker(source);
        if (attacker == null || !(attacker.level() instanceof ServerLevel)) return total;
        var legacyAttacker = (legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) EntityBridge.wrap(attacker);
        var legacyVictim = (legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) EntityBridge.wrap(victim);
        if (legacyAttacker == null || legacyVictim == null) return total;
        // 1.7.10: getEnchantmentModifierLiving(attacker, target) = func_152377_a(held item, target's creature attribute)
        Object bonus = total - base;
        if (MELEE_BONUS.active()) bonus = MELEE_BONUS.modify(0, bonus, legacyAttacker.getHeldItem(), legacyVictim.getCreatureAttribute());
        if (MELEE_BONUS_LIVING.active()) bonus = MELEE_BONUS_LIVING.modify(0, bonus, legacyAttacker, legacyVictim);
        return bonus instanceof Number n ? base + n.floatValue() : total;
    }

    /** {@link #MELEE_KNOCKBACK}: the knockback with the hooks' extra levels. */
    public static float meleeKnockback(net.minecraft.world.entity.Entity target, net.minecraft.world.damagesource.DamageSource source, float base, float total) {
        if (!MELEE_KNOCKBACK.active() || !(target instanceof LivingEntity victim)) return total;
        LivingEntity attacker = meleeAttacker(source);
        if (attacker == null || !(attacker.level() instanceof ServerLevel)) return total;
        int levels = Math.round(total - base);
        Object r = MELEE_KNOCKBACK.modify(0, levels, EntityBridge.wrap(attacker), EntityBridge.wrap(victim));
        return r instanceof Number n ? total + (n.intValue() - levels) : total;
    }

    /** {@link #ARMOR_PROTECTION}: the protection points with the hooks' (1.7.10 capped them at 25). */
    public static float armorProtection(LivingEntity entity, net.minecraft.world.damagesource.DamageSource source, float total) {
        if (!ARMOR_PROTECTION.active() || !(entity.level() instanceof ServerLevel)) return total;
        var legacy = EntityBridge.wrap(entity);
        if (legacy == null) return total;
        int points = Math.round(total);
        Object r = ARMOR_PROTECTION.modify(0, points, legacy.getLastActiveItems(), legacyconnector.v1_7_10.net.minecraft.util.DamageSource.mcc$wrap(source));
        return r instanceof Number n ? total + (n.intValue() - points) : total;
    }

    /**
     * NetHandlerPlayServer's packet handlers, first thing: the player did something (activity trackers such as an AFK tracker). Values: the
     * player's connection handler, the packet (a legacy packet of the kind the handler takes; movement packets carry their position).
     */
    public static final Site PLAYER_PACKET = CoremodSites.site("player sent an action packet",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer.class, legacyconnector.v1_7_10.net.minecraft.network.Packet.class},
            "net/minecraft/network/NetHandlerPlayServer.func_147358_a(Lnet/minecraft/network/play/client/C0CPacketInput;)V#after:aload 0",
            "net/minecraft/network/NetHandlerPlayServer.func_147347_a(Lnet/minecraft/network/play/client/C03PacketPlayer;)V#after:aload 0",
            "net/minecraft/network/NetHandlerPlayServer.func_147345_a(Lnet/minecraft/network/play/client/C07PacketPlayerDigging;)V#after:aload 0",
            "net/minecraft/network/NetHandlerPlayServer.func_147346_a(Lnet/minecraft/network/play/client/C08PacketPlayerBlockPlacement;)V#after:aload 0",
            "net/minecraft/network/NetHandlerPlayServer.func_147355_a(Lnet/minecraft/network/play/client/C09PacketHeldItemChange;)V#after:aload 1",
            "net/minecraft/network/NetHandlerPlayServer.func_147354_a(Lnet/minecraft/network/play/client/C01PacketChatMessage;)V#after:aload 0",
            "net/minecraft/network/NetHandlerPlayServer.func_147350_a(Lnet/minecraft/network/play/client/C0APacketAnimation;)V#after:aload 0",
            "net/minecraft/network/NetHandlerPlayServer.func_147357_a(Lnet/minecraft/network/play/client/C0BPacketEntityAction;)V#after:aload 0",
            "net/minecraft/network/NetHandlerPlayServer.func_147340_a(Lnet/minecraft/network/play/client/C02PacketUseEntity;)V#after:aload 0",
            "net/minecraft/network/NetHandlerPlayServer.func_147356_a(Lnet/minecraft/network/play/client/C0DPacketCloseWindow;)V#after:aload 0",
            "net/minecraft/network/NetHandlerPlayServer.func_147351_a(Lnet/minecraft/network/play/client/C0EPacketClickWindow;)V#after:aload 0",
            "net/minecraft/network/NetHandlerPlayServer.func_147338_a(Lnet/minecraft/network/play/client/C11PacketEnchantItem;)V#after:aload 0",
            "net/minecraft/network/NetHandlerPlayServer.func_147344_a(Lnet/minecraft/network/play/client/C10PacketCreativeInventoryAction;)V#after:aload 0",
            "net/minecraft/network/NetHandlerPlayServer.func_147339_a(Lnet/minecraft/network/play/client/C0FPacketConfirmTransaction;)V#after:aload 0",
            "net/minecraft/network/NetHandlerPlayServer.func_147343_a(Lnet/minecraft/network/play/client/C12PacketUpdateSign;)V#after:aload 0");

    /** A packet kind the shim has no class for (chat, swing, enchanting button, creative slot): what the hooks ask about it is its kind. */
    private static final class OtherPacket extends legacyconnector.v1_7_10.net.minecraft.network.Packet {
    }

    /** {@link #PLAYER_PACKET} for a packet the server thread handles now; {@code legacyPacket} builds the legacy view (null: a packet of no shim kind). */
    public static void playerPacket(net.minecraft.server.level.ServerPlayer player, java.util.function.Supplier<Object> legacyPacket) {
        if (!PLAYER_PACKET.active() || player == null || !player.server.isSameThread()) return;
        Object legacy = EntityBridge.wrap(player);
        if (!(legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP mp)) return;
        Object packet = legacyPacket == null ? null : legacyPacket.get();
        PLAYER_PACKET.fire(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP.mcc$get$playerNetServerHandler(mp), packet == null ? new OtherPacket() : packet);
    }

    /** The legacy view of a movement packet (C04 position, C05 look, C06 both, C03 on-ground only). */
    public static Object movePacket(net.minecraft.world.entity.Entity player, net.minecraft.network.protocol.game.ServerboundMovePlayerPacket p) {
        double x = p.getX(player.getX()), y = p.getY(player.getY()), z = p.getZ(player.getZ());
        float yaw = p.getYRot(player.getYRot()), pitch = p.getXRot(player.getXRot());
        boolean ground = p.isOnGround();
        if (p.hasPosition() && p.hasRotation())
            return new legacyconnector.v1_7_10.net.minecraft.network.play.client.C03PacketPlayer.C06PacketPlayerPosLook(x, y, y + 1.62D, z, yaw, pitch, ground);
        if (p.hasPosition()) return new legacyconnector.v1_7_10.net.minecraft.network.play.client.C03PacketPlayer.C04PacketPlayerPosition(x, y, y + 1.62D, z, ground);
        if (p.hasRotation()) return new legacyconnector.v1_7_10.net.minecraft.network.play.client.C03PacketPlayer.C05PacketPlayerLook(yaw, pitch, ground);
        return new legacyconnector.v1_7_10.net.minecraft.network.play.client.C03PacketPlayer(ground);
    }

    /** FoodStats.addExhaustion, first thing: changes the exhaustion added (a transformer's arithmetic: food that lasts longer). Value: exhaustion. */
    public static final Site EXHAUSTION = CoremodSites.site("food exhaustion added", new Class<?>[] {float.class},
            "net/minecraft/util/FoodStats.func_75113_a(F)V#head").returns(float.class);

    /** EntityPlayer.canEat, in place of the food stats' needFood: whether the player may eat now. Values: player, ignore hunger. */
    public static final Site CAN_EAT = CoremodSites.site("player may eat", new Class<?>[] {PLAYER, boolean.class},
            "net/minecraft/entity/player/EntityPlayer.func_71043_e(Z)Z#replace:func_75121_c()Z").returns(boolean.class);

    /** EntityLightningBolt, where it sets fire: the hook sets the block itself (or leaves it: no fire). Values: world, x, y, z, block (fire). */
    public static final Site LIGHTNING_FIRE = CoremodSites.site("lightning sets fire", new Class<?>[] {WORLD, int.class, int.class, int.class, BLOCK},
            "net/minecraft/entity/effect/EntityLightningBolt.<init>(Lnet/minecraft/world/World;DDD)V#replace:func_147449_b(IIILnet/minecraft/block/Block;)Z",
            "net/minecraft/entity/effect/EntityLightningBolt.<init>(Lnet/minecraft/world/World;DDD)V#replace:func_147449_b(IIILnet/minecraft/block/Block;)Z@2",
            "net/minecraft/entity/effect/EntityLightningBolt.func_70071_h_()V#replace:func_147449_b(IIILnet/minecraft/block/Block;)Z");

    /** BlockPistonBase's push checks, in place of canPushBlock: whether a piston may move the block. Values: block, world, x, y, z, may destroy. */
    public static final Site PISTON_PUSH = CoremodSites.site("piston may push a block", new Class<?>[] {BLOCK, WORLD, int.class, int.class, int.class, boolean.class},
            "net/minecraft/block/BlockPistonBase.func_149696_a(Lnet/minecraft/world/World;IIIII)Z#replace:func_150080_a(Lnet/minecraft/block/Block;Lnet/minecraft/world/World;IIIZ)Z",
            "net/minecraft/block/BlockPistonBase.func_150077_h(Lnet/minecraft/world/World;IIII)Z#replace:func_150080_a(Lnet/minecraft/block/Block;Lnet/minecraft/world/World;IIIZ)Z",
            "net/minecraft/block/BlockPistonBase.func_150079_i(Lnet/minecraft/world/World;IIII)Z#replace:func_150080_a(Lnet/minecraft/block/Block;Lnet/minecraft/world/World;IIIZ)Z").returns(boolean.class);

    /** {@link #EXHAUSTION}: the exhaustion after the hooks (server players only; the client never adds exhaustion). */
    public static float exhaustion(float exhaustion) {
        if (!EXHAUSTION.active()) return exhaustion;
        Object r = EXHAUSTION.modify(0, exhaustion);
        return r instanceof Number n ? n.floatValue() : exhaustion;
    }

    /** {@link #CAN_EAT}: the hook's answer, or null to leave it to the game. */
    public static Boolean canEat(net.minecraft.world.entity.player.Player player, boolean canAlwaysEat) {
        if (!CAN_EAT.active()) return null;
        Object legacy = EntityBridge.wrap(player);
        if (legacy == null) return null;
        Object[] a = CAN_EAT.answer(legacy, canAlwaysEat);
        return a != null && a[0] instanceof Boolean b ? b : null;
    }

    /** {@link #LIGHTNING_FIRE}: true when a hook stood in for setting the fire (it set it or chose not to). */
    public static boolean lightningFire(Level level, BlockPos pos) {
        if (!LIGHTNING_FIRE.active() || !(level instanceof ServerLevel sl) || !ownThread(sl)) return false;
        return LIGHTNING_FIRE.stands(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ(),
                legacyconnector.v1_7_10.net.minecraft.init.Blocks.fire);
    }

    /** {@link #PISTON_PUSH}: false when a hook refuses a push the game allows (hooks only ever forbid here). */
    public static boolean pistonMayPush(BlockState state, Level level, BlockPos pos, boolean allowDestroy) {
        if (!PISTON_PUSH.active() || !(level instanceof ServerLevel sl) || !ownThread(sl)) return true;
        Object block = BlockBridge.legacyBlock(state);
        if (block == null) return true;
        Object[] a = PISTON_PUSH.answer(block, legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ(), allowDestroy);
        return !(a != null && Boolean.FALSE.equals(a[0]));
    }

    /** ItemBucket.tryPlaceContainedLiquid, in place of setting the liquid: the hook sets it (or refuses). Values: world, x, y, z, block, metadata, flags. */
    public static final Site BUCKET_PLACE = CoremodSites.site("bucket places its liquid",
            new Class<?>[] {WORLD, int.class, int.class, int.class, BLOCK, int.class, int.class}, "net/minecraft/item/ItemBucket.func_77875_a(Lnet/minecraft/world/World;III)Z#replace:func_147465_d(IIILnet/minecraft/block/Block;II)Z").returns(boolean.class);

    /** EntityLivingBase.onEntityUpdate, in place of "is the head in water": true makes the entity lose air. Value: the entity. */
    public static final Site LOSES_AIR = CoremodSites.site("entity loses air", new Class<?>[] {LIVING}, "net/minecraft/entity/EntityLivingBase.func_70030_z()V#replace:func_70055_a(Lnet/minecraft/block/material/Material;)Z").returns(boolean.class);

    /** MobSpawnerBaseLogic.spawnEntity, last thing: a spawner spawned this entity. Values: spawner, entity. */
    public static final Site SPAWNER_SPAWNED = CoremodSites.site("spawner spawned an entity", new Class<?>[] {SPAWNER, ENTITY}, "net/minecraft/tileentity/MobSpawnerBaseLogic.func_98265_a(Lnet/minecraft/entity/Entity;)Lnet/minecraft/entity/Entity;#tail");

    /** SpawnerAnimals.getRandomSpawningPointInChunk: the height a natural spawn tries. Values: world, x, y, z; returns y. */
    public static final Site SPAWN_Y = CoremodSites.site("natural spawn height", new Class<?>[] {WORLD, int.class, int.class, int.class}, "net/minecraft/world/SpawnerAnimals.func_151350_a(Lnet/minecraft/world/World;II)Lnet/minecraft/world/ChunkPosition;#after:istore 6")
            .returns(int.class);

    /** EntityMob.getBlockPathWeight, the light brightness it weighs (monsters seek the dark). Values: brightness, mob; returns brightness. */
    public static final Site MONSTER_PATH_LIGHT = CoremodSites.site("monster path light weight", new Class<?>[] {float.class, LIVING}, "net/minecraft/entity/monster/EntityMob.func_70783_a(III)F#after:invokevirtual net/minecraft/world/World.func_72801_o(III)F")
            .returns(float.class);

    /** EntitySpider.findPlayerToAttack, the brightness above which spiders are passive (0.5). Values: threshold, spider, brightness; returns threshold. */
    public static final Site SPIDER_LIGHT = CoremodSites.site("spider passive above light", new Class<?>[] {float.class, LIVING, float.class}, "net/minecraft/entity/monster/EntitySpider.func_70782_k()Lnet/minecraft/entity/Entity;#after:ldc 0.5")
            .returns(float.class);

    /** {@link #BUCKET_PLACE}: the hook's answer (whether it placed the liquid), or null to leave it to the game. */
    public static Boolean bucketPlace(Level level, BlockPos pos, BlockState state, int flags) {
        if (!BUCKET_PLACE.active() || !(level instanceof ServerLevel sl) || !ownThread(sl)) return null;
        Object block = BlockBridge.legacyBlock(state);
        if (block == null) return null;
        Object[] a = BUCKET_PLACE.answer(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ(), block,
                BlockBridge.legacyMeta(state), flags);
        return a != null && a[0] instanceof Boolean b ? b : null;
    }

    /** {@link #LOSES_AIR}: whether the entity loses air (the hook's answer), or null to leave it to the game. */
    public static Boolean losesAir(LivingEntity entity) {
        if (!LOSES_AIR.active() || !(entity.level() instanceof ServerLevel sl) || !ownThread(sl)) return null;
        Object legacy = EntityBridge.wrap(entity);
        if (legacy == null) return null;
        Object[] a = LOSES_AIR.answer(legacy);
        return a != null && a[0] instanceof Boolean b ? b : null;
    }

    /** {@link #SPAWNER_SPAWNED} for a spawner block. */
    public static void spawnerSpawned(ServerLevel level, BlockPos pos, net.minecraft.world.entity.Entity entity) {
        if (!SPAWNER_SPAWNED.active() || !ownThread(level)) return;
        var logic = spawner(level, pos);
        Object legacy = EntityBridge.wrap(entity);
        if (logic != null && legacy != null) SPAWNER_SPAWNED.fire(logic, legacy);
    }

    /** {@link #SPAWN_Y}: the position with the hooks' height (the column stays). */
    public static BlockPos spawnHeight(Level level, BlockPos pos) {
        if (pos == null || !SPAWN_Y.active() || !(level instanceof ServerLevel sl) || !ownThread(sl)) return pos;
        Object[] a = SPAWN_Y.answer(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ());
        return a != null && a[0] instanceof Number n && n.intValue() != pos.getY() ? new BlockPos(pos.getX(), n.intValue(), pos.getZ()) : pos;
    }

    /** {@link #MONSTER_PATH_LIGHT}: the light cost a monster weighs a position by (1.21's cost is the brightness minus 0.5). */
    public static float monsterPathCost(LivingEntity mob, float cost) {
        if (!MONSTER_PATH_LIGHT.active() || !(mob.level() instanceof ServerLevel sl) || !ownThread(sl)) return cost;
        Object legacy = EntityBridge.wrap(mob);
        if (legacy == null) return cost;
        Object r = MONSTER_PATH_LIGHT.modify(0, cost + 0.5F, legacy);
        return r instanceof Number n ? n.floatValue() - 0.5F : cost;
    }

    /** {@link #SPIDER_LIGHT}: the brightness above which this spider stays passive. */
    public static float spiderThreshold(LivingEntity spider, float threshold) {
        if (!SPIDER_LIGHT.active() || !(spider.level() instanceof ServerLevel sl) || !ownThread(sl)) return threshold;
        Object legacy = EntityBridge.wrap(spider);
        if (legacy == null) return threshold;
        Object r = SPIDER_LIGHT.modify(0, threshold, legacy, spider.getLightLevelDependentMagicValue());
        return r instanceof Number n ? n.floatValue() : threshold;
    }

    /** EntityCreeper's constructor, after its AI tasks: coremods add tasks of their own (or change the creeper). Values: creeper, world. */
    public static final Site CREEPER_CREATED = CoremodSites.site("creeper constructed", new Class<?>[] {LIVING, WORLD}, "net/minecraft/entity/monster/EntityCreeper.<init>(Lnet/minecraft/world/World;)V#after:invokevirtual net/minecraft/entity/ai/EntityAITasks.func_75776_a(ILnet/minecraft/entity/ai/EntityAIBase;)V", "net/minecraft/entity/monster/EntityCreeper.<init>(Lnet/minecraft/world/World;)V#tail");

    /** GameRules' constructor, last thing: coremods add rules of their own. Value: the rules. */
    public static final Site GAME_RULES_CREATED = CoremodSites.site("game rules created",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.world.GameRules.class}, "net/minecraft/world/GameRules.<init>()V#tail");

    /** MapGenNetherBridge's constructor, last thing: coremods add mobs to the fortress spawn list. Value: the generator. */
    public static final Site FORTRESS_SPAWNS = CoremodSites.site("fortress spawn list",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenNetherBridge.class}, "net/minecraft/world/gen/structure/MapGenNetherBridge.<init>()V#tail");

    /** ItemPickaxe.getStrVsBlock, at the start: true makes the pickaxe answer {@link #PICKAXE_SPEED}. Values: pickaxe, stack, block. */
    public static final Site PICKAXE_TAKES = CoremodSites.site("pickaxe dig speed (whether)", new Class<?>[] {ITEM, STACK, BLOCK}, "net/minecraft/item/ItemPickaxe.func_150893_a(Lnet/minecraft/item/ItemStack;Lnet/minecraft/block/Block;)F#after:aload 2")
            .returns(boolean.class);

    /** The speed a pickaxe digs at when {@link #PICKAXE_TAKES} said so. Values: pickaxe, stack, block. */
    public static final Site PICKAXE_SPEED = CoremodSites.site("pickaxe dig speed", new Class<?>[] {ITEM, STACK, BLOCK}, "net/minecraft/item/ItemPickaxe.func_150893_a(Lnet/minecraft/item/ItemStack;Lnet/minecraft/block/Block;)F#after:aload 2")
            .returns(float.class); // the base key lists both hooks of the place; a bare "@2" key never matched (listed keys drop the repeat number), so the speed hook was never bound

    /** {@link #CREEPER_CREATED} for a creeper of a server level (its legacy tasks become goals of the creeper). */
    public static void creeperCreated(net.minecraft.world.entity.Mob creeper) {
        if (!CREEPER_CREATED.active() || creeper.level() == null || creeper.level().isClientSide) return;
        Object legacy = EntityBridge.wrap(creeper);
        if (legacy != null) CREEPER_CREATED.fire(legacy, legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(creeper.level()));
    }

    /** {@link #GAME_RULES_CREATED}. */
    public static void gameRulesCreated(legacyconnector.v1_7_10.net.minecraft.world.GameRules rules) {
        if (GAME_RULES_CREATED.active()) GAME_RULES_CREATED.fire(rules);
    }

    /** {@link #FORTRESS_SPAWNS}. */
    public static void fortressSpawns(legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenNetherBridge generator) {
        if (FORTRESS_SPAWNS.active()) FORTRESS_SPAWNS.fire(generator);
    }

    /** {@link #PICKAXE_TAKES} then {@link #PICKAXE_SPEED}: the hooks' dig speed, or null to leave it to the pickaxe. */
    public static Float pickaxeSpeed(Object pickaxe, Object stack, Object block) {
        if (pickaxe == null || block == null || !PICKAXE_TAKES.active() || !PICKAXE_SPEED.active()) return null;
        Object[] takes = PICKAXE_TAKES.answer(pickaxe, stack, block);
        if (takes == null || !Boolean.TRUE.equals(takes[0])) return null;
        Object[] speed = PICKAXE_SPEED.answer(pickaxe, stack, block);
        return speed != null && speed[0] instanceof Number n ? n.floatValue() : null;
    }

    /** {@link #pickaxeSpeed} for a modern pickaxe (vanilla's, or another mod's) mining a state. */
    public static float pickaxeSpeed(net.minecraft.world.item.ItemStack stack, BlockState state, float speed) {
        if (!PICKAXE_TAKES.active()) return speed;
        Object block = BlockBridge.legacyBlock(state);
        Object item = ItemBridge.legacyItemOf(stack);
        if (block == null || !(item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemPickaxe)) return speed;
        Float f = pickaxeSpeed(item, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack), block);
        return f != null ? f : speed;
    }

    /** EnchantmentHelper.getLootingModifier, last thing: the looting level an entity kills with. Values: level, entity; returns the level. */
    public static final Site LOOTING = CoremodSites.site("looting level", new Class<?>[] {int.class, LIVING}, "net/minecraft/enchantment/EnchantmentHelper.func_77519_f(Lnet/minecraft/entity/EntityLivingBase;)I#tail").returns(int.class);

    /** EnchantmentHelper.getFortuneModifier, last thing: the fortune level an entity mines with. Values: level, entity; returns the level. */
    public static final Site FORTUNE = CoremodSites.site("fortune level", new Class<?>[] {int.class, LIVING}, "net/minecraft/enchantment/EnchantmentHelper.func_77517_e(Lnet/minecraft/entity/EntityLivingBase;)I#tail").returns(int.class);

    /** EnchantmentHelper.getFireAspectModifier, last thing: the fire aspect level of a melee hit. Values: level, attacker; returns the level. */
    public static final Site FIRE_ASPECT = CoremodSites.site("fire aspect level", new Class<?>[] {int.class, LIVING}, "net/minecraft/enchantment/EnchantmentHelper.func_90036_a(Lnet/minecraft/entity/EntityLivingBase;)I#tail").returns(int.class);

    /** ItemStack.attemptDamageItem, in place of unbreaking's check: true spares the item one point of damage. Values: stack, unbreaking level, random. */
    public static final Site SPARES_DAMAGE = CoremodSites.site("unbreaking spares damage", new Class<?>[] {STACK, int.class, java.util.Random.class}, "net/minecraft/item/ItemStack.func_96631_a(ILjava/util/Random;)Z#replace:func_92097_a(Lnet/minecraft/item/ItemStack;ILjava/util/Random;)Z")
            .returns(boolean.class);

    /** BlockFence.canConnectFenceTo: whether a fence connects to the block at a position. Values: world, x, y, z. */
    public static final Site FENCE_CONNECTS = CoremodSites.site("fence connects", new Class<?>[] {WORLD, int.class, int.class, int.class}, "net/minecraft/block/BlockFence.func_149826_e(Lnet/minecraft/world/IBlockAccess;III)Z#replace:func_147439_a(III)Lnet/minecraft/block/Block;")
            .returns(boolean.class);

    /** BlockWall.canConnectWallTo: whether a wall connects to the block at a position. Values: world, x, y, z. */
    public static final Site WALL_CONNECTS = CoremodSites.site("wall connects", new Class<?>[] {WORLD, int.class, int.class, int.class}, "net/minecraft/block/BlockWall.func_150091_e(Lnet/minecraft/world/IBlockAccess;III)Z#replace:func_147439_a(III)Lnet/minecraft/block/Block;")
            .returns(boolean.class);

    /** An enchantment level of an entity, through one of the level sites (null site: the level as it is). */
    private static int enchantLevel(Site site, LivingEntity entity, int level) {
        if (site == null || !site.active() || !(entity.level() instanceof ServerLevel sl) || !ownThread(sl)) return level;
        Object legacy = EntityBridge.wrap(entity);
        if (legacy == null) return level;
        Object r = site.modify(0, level, legacy);
        return r instanceof Number n ? Math.max(0, n.intValue()) : level;
    }

    /** {@link #LOOTING} or {@link #FORTUNE} for a modern level query of that enchantment. */
    public static int enchantLevel(net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment, @javax.annotation.Nullable net.minecraft.world.entity.Entity entity, int level) {
        if (!(entity instanceof LivingEntity living)) return level;
        if (NO_LOOTING.get() && enchantment.is(net.minecraft.world.item.enchantment.Enchantments.LOOTING)) return 0;
        if (enchantment.is(net.minecraft.world.item.enchantment.Enchantments.LOOTING)) return enchantLevel(LOOTING, living, level);
        if (enchantment.is(net.minecraft.world.item.enchantment.Enchantments.FORTUNE)) return enchantLevel(FORTUNE, living, level);
        return level;
    }

    /** {@link #FIRE_ASPECT} after a melee hit landed: more fire sets the target burning longer, less cuts the burning the hit gave. */
    private static void fireAspect(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post e) {
        var source = e.getSource();
        if (!(source.getEntity() instanceof LivingEntity attacker) || source.getDirectEntity() != attacker || !(attacker.level() instanceof ServerLevel sl)) return;
        var holder = sl.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .get(net.minecraft.world.item.enchantment.Enchantments.FIRE_ASPECT).orElse(null);
        if (holder == null) return;
        int level = attacker.getMainHandItem().getEnchantmentLevel(holder);
        int hooked = enchantLevel(FIRE_ASPECT, attacker, level);
        if (hooked == level) return;
        LivingEntity target = e.getEntity();
        if (hooked > level) target.igniteForSeconds(hooked * 4);
        else target.setRemainingFireTicks(Math.min(target.getRemainingFireTicks(), hooked * 80));
    }

    /** {@link #SPARES_DAMAGE}: the damage left after the hooks spared points of it, or -1 to leave it to the game (no hook answered). */
    public static int sparedDamage(ServerLevel level, net.minecraft.world.item.ItemStack stack, int damage) {
        if (!SPARES_DAMAGE.active() || !ownThread(level) || damage <= 0) return -1;
        var holder = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .get(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING).orElse(null);
        int unbreaking = holder == null ? 0 : stack.getEnchantmentLevel(holder);
        // 1.7.10 asked only while the level was above zero; and never for more points than LargeHits.POINTS (huge hits ran this billions of times), the rest fares as those did
        if (unbreaking <= 0) return -1;
        int points = Math.min(damage, org.kylebeep.legacyconnector.core.LargeHits.POINTS);
        Object legacy = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
        java.util.Random random = new java.util.Random(level.getRandom().nextLong());
        int left = 0;
        for (int i = 0; i < points; i++) {
            Object[] a = SPARES_DAMAGE.answer(legacy, unbreaking, random);
            if (a == null || !(a[0] instanceof Boolean spared)) return -1;
            if (!spared) left++;
        }
        int asked = left;
        return org.kylebeep.legacyconnector.core.LargeHits.left(damage, n -> asked);
    }

    /**
     * EnchantmentDurability.negateDamage: whether Unbreaking spares a 1.7.10 stack one point of wear ({@code ItemStack.attemptDamageItem}); a
     * coremod's hook in its place ({@link #SPARES_DAMAGE}) answers instead.
     */
    public static boolean sparesPoint(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, int unbreaking, java.util.Random random) {
        if (SPARES_DAMAGE.active()) {
            Object[] a = SPARES_DAMAGE.answer(stack, unbreaking, random);
            if (a != null && a[0] instanceof Boolean spared) return spared;
        }
        return legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentDurability.negateDamage(stack, unbreaking, random);
    }

    /** The neighbour a fence or wall is about to ask about (set by the sturdy-face check the game runs just before). */
    private static final org.kylebeep.legacyconnector.core.WorldLocal<Object[]> NEIGHBOUR = new org.kylebeep.legacyconnector.core.WorldLocal<>(null, true);

    /** Records the neighbour of the next connection check. */
    public static void neighbour(net.minecraft.world.level.BlockGetter getter, BlockPos pos) {
        NEIGHBOUR.set(getter instanceof Level ? new Object[] {getter, pos} : null);
    }

    /** {@link #FENCE_CONNECTS} / {@link #WALL_CONNECTS}: the game's answer, or true when a hook connects to the recorded neighbour. */
    public static boolean connects(boolean wall, boolean original) {
        Object[] n = NEIGHBOUR.get();
        NEIGHBOUR.remove();
        Site site = wall ? WALL_CONNECTS : FENCE_CONNECTS;
        if (original || n == null || !site.active()) return original;
        Level level = (Level) n[0];
        BlockPos pos = (BlockPos) n[1];
        if (level instanceof ServerLevel sl && !ownThread(sl)) return original;
        Object[] a = site.answer(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ());
        return a != null && Boolean.TRUE.equals(a[0]);
    }

    /** EnchantmentHelper.getSilkTouchModifier, last thing: whether an entity mines with silk touch. Values: answer, entity; returns the answer. */
    public static final Site SILK_TOUCH = CoremodSites.site("silk touch", new Class<?>[] {boolean.class, LIVING}, "net/minecraft/enchantment/EnchantmentHelper.func_77502_d(Lnet/minecraft/entity/EntityLivingBase;)Z#tail").returns(boolean.class);

    /** EnchantmentProtection.getFireTimeForEntity: the fire protection level that shortens burning. Values: level, entity; returns the level. */
    public static final Site FIRE_PROTECTION = CoremodSites.site("fire protection level", new Class<?>[] {int.class, ENTITY}, "net/minecraft/enchantment/EnchantmentProtection.func_92093_a(Lnet/minecraft/entity/Entity;I)I#after:invokestatic net/minecraft/enchantment/EnchantmentHelper.func_77511_a(I[Lnet/minecraft/item/ItemStack;)I").returns(int.class);

    /** Entity.isInvisibleToPlayer, in place of "is it invisible". Values: entity, player; returns whether it is invisible to the player. */
    public static final Site INVISIBLE_TO = CoremodSites.site("invisible to player", new Class<?>[] {ENTITY, PLAYER}, CoremodSites.withSwapped("net/minecraft/entity/Entity.func_98034_c(Lnet/minecraft/entity/player/EntityPlayer;)Z#replace:func_82150_aj()Z")).returns(boolean.class);

    /** EntityHorse.moveEntityWithHeading, at the start: false leaves the horse without the rider's steering. Value: the horse. */
    public static final Site RIDER_CONTROLS = CoremodSites.site("rider controls the mount", new Class<?>[] {LIVING}, "net/minecraft/entity/passive/EntityHorse.func_70612_e(FF)V#after:aload 0").returns(boolean.class);

    /** EntityTrackerEntry.tryStartWachingThis: a player starts seeing an entity. Value: the entity. */
    public static final Site TRACKING_STARTS = CoremodSites.site("player starts tracking", new Class<?>[] {ENTITY}, "net/minecraft/entity/EntityTrackerEntry.func_73117_b(Lnet/minecraft/entity/player/EntityPlayerMP;)V#after:aload 6");

    /** World.updateEntityWithOptionalForce, before the entity's update: the hook builds an event; posted and canceled, the update is left out. Value: entity. */
    public static final Site ENTITY_UPDATE = CoremodSites.site("entity update event", new Class<?>[] {ENTITY}, "net/minecraft/world/World.func_72866_a(Lnet/minecraft/entity/Entity;Z)V#after:aload 1", "net/minecraft/world/World.func_72866_a(Lnet/minecraft/entity/Entity;Z)V#after:aload 1@2").returns(Object.class);

    /** The same method, after the update: markers with nothing to do (listed so the start report counts them). */
    public static final Site ENTITY_UPDATED = CoremodSites.site("entity update event (after)", new Class<?>[0], "net/minecraft/world/World.func_72866_a(Lnet/minecraft/entity/Entity;Z)V#after:invokevirtual net/minecraft/entity/Entity.func_70071_h_()V", "net/minecraft/world/World.func_72866_a(Lnet/minecraft/entity/Entity;Z)V#after:invokevirtual net/minecraft/entity/Entity.func_70098_U()V");

    /** EntityDamageSource's constructor, last thing. Values: source, type, entity. */
    public static final Site DAMAGE_SOURCE = CoremodSites.site("entity damage source created",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.util.EntityDamageSource.class, String.class, ENTITY}, "net/minecraft/util/EntityDamageSource.<init>(Ljava/lang/String;Lnet/minecraft/entity/Entity;)V#tail");

    /** EntityDamageSourceIndirect's constructor, last thing. Values: source, type, direct entity, indirect entity. */
    public static final Site DAMAGE_SOURCE_INDIRECT = CoremodSites.site("indirect damage source created",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.util.EntityDamageSourceIndirect.class, String.class, ENTITY, ENTITY}, "net/minecraft/util/EntityDamageSourceIndirect.<init>(Ljava/lang/String;Lnet/minecraft/entity/Entity;Lnet/minecraft/entity/Entity;)V#tail");

    /** SlotMerchantResult.onPickupFromSlot: a player took a trade. Values: merchant, player, recipe. */
    public static final Site VILLAGER_TRADE = CoremodSites.site("villager trade",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.entity.IMerchant.class, PLAYER, legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipe.class}, "net/minecraft/inventory/SlotMerchantResult.func_82870_a(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/item/ItemStack;)V#after:aload 3");

    /** SpawnerAnimals.findChunksForSpawning, in place of "can this creature type spawn here". Values: creature type, world, x, y, z; returns the answer. */
    public static final Site CAN_SPAWN_HERE = CoremodSites.site("natural spawn position check",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType.class, WORLD, int.class, int.class, int.class}, "net/minecraft/world/SpawnerAnimals.func_77192_a(Lnet/minecraft/world/WorldServer;ZZZ)I#replace:func_77190_a(Lnet/minecraft/entity/EnumCreatureType;Lnet/minecraft/world/World;III)Z").returns(boolean.class);

    /** EntityMob.getCanSpawnHere, after the light check. Values: dark enough, mob; returns dark enough. */
    public static final Site SPAWN_LIGHT = CoremodSites.site("monster spawn light check", new Class<?>[] {boolean.class, LIVING}, "net/minecraft/entity/monster/EntityMob.func_70601_bi()Z#after:invokevirtual net/minecraft/entity/monster/EntityMob.func_70814_o()Z")
            .returns(boolean.class);

    /** Potion.affectEntity, in place of the damage of an instant harm (or heal on undead) splash. Values: potion, thrower, target, amplifier, strength. */
    public static final Site SPLASH_DAMAGE = CoremodSites.site("instant potion damage",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.potion.Potion.class, LIVING, LIVING, int.class, double.class}, "net/minecraft/potion/Potion.func_76402_a(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/entity/EntityLivingBase;ID)V#replace:func_70097_a(Lnet/minecraft/util/DamageSource;F)Z",
            // the same replacement on Forge's Potion (the scan names it by the call the hook left in place)
            "net/minecraft/potion/Potion.func_76402_a(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/entity/EntityLivingBase;ID)V#replace:func_70691_i(F)V");

    /** BlockSnow.canPlaceBlockAt, the block below: whether snow can lie at a position. Values: world, x, y, z. */
    public static final Site SNOW_STAYS = CoremodSites.site("snow layer can stay", new Class<?>[] {WORLD, int.class, int.class, int.class}, "net/minecraft/block/BlockSnow.func_149742_c(Lnet/minecraft/world/World;III)Z#replace:func_147439_a(III)Lnet/minecraft/block/Block;")
            .returns(boolean.class);

    /** EntityLightningBolt's constructor, at the start. Value: the bolt. */
    public static final Site LIGHTNING_CREATED = CoremodSites.site("lightning bolt created", new Class<?>[] {ENTITY}, "net/minecraft/entity/effect/EntityLightningBolt.<init>(Lnet/minecraft/world/World;DDD)V#after:aload 0");

    /** {@link #SILK_TOUCH}: the tool a block's drops are rolled with (a copy with silk touch added or taken off when a hook says so). */
    public static net.minecraft.world.item.ItemStack silkTool(ServerLevel level, @javax.annotation.Nullable net.minecraft.world.entity.Entity entity,
            net.minecraft.world.item.ItemStack tool) {
        if (!SILK_TOUCH.active() || !(entity instanceof LivingEntity living) || tool == null || !ownThread(level)) return tool;
        var silk = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .get(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH).orElse(null);
        Object legacy = EntityBridge.wrap(living);
        if (silk == null || legacy == null) return tool;
        boolean has = tool.getEnchantmentLevel(silk) > 0;
        if (!(SILK_TOUCH.modify(0, has, legacy) instanceof Boolean wants) || wants == has) return tool;
        net.minecraft.world.item.ItemStack copy = tool.copy();
        net.minecraft.world.item.enchantment.EnchantmentHelper.updateEnchantments(copy, m -> m.set(silk, wants ? 1 : 0));
        return copy;
    }

    /** {@link #FIRE_PROTECTION}: the burning-time factor of an entity (1.7.10 took 15% per level off). */
    public static double burningFactor(LivingEntity entity, double factor) {
        if (!FIRE_PROTECTION.active() || !(entity.level() instanceof ServerLevel sl) || !ownThread(sl)) return factor;
        var fp = sl.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .get(net.minecraft.world.item.enchantment.Enchantments.FIRE_PROTECTION).orElse(null);
        Object legacy = EntityBridge.wrap(entity);
        if (fp == null || legacy == null) return factor;
        int level = 0;
        for (net.minecraft.world.item.ItemStack armor : entity.getArmorSlots()) level = Math.max(level, armor.getEnchantmentLevel(fp));
        if (!(FIRE_PROTECTION.modify(0, level, legacy) instanceof Number n) || n.intValue() == level) return factor;
        double before = Math.max(0.05, 1 - 0.15 * level);
        return Math.max(0, factor * Math.max(0, 1 - 0.15 * n.intValue()) / before);
    }

    /** {@link #INVISIBLE_TO}: the hooks' answer, or the game's. */
    public static boolean invisibleTo(net.minecraft.world.entity.Entity entity, net.minecraft.world.entity.player.Player player, boolean invisible) {
        if (!INVISIBLE_TO.active() || !sameThread(entity.level())) return invisible;
        Object e = EntityBridge.wrap(entity);
        Object p = EntityBridge.wrap(player);
        if (e == null || p == null) return invisible;
        Object[] a = INVISIBLE_TO.answer(e, p);
        return a != null && a[0] instanceof Boolean b ? b : invisible;
    }

    /** {@link #RIDER_CONTROLS}: whether a mount takes its rider's steering. */
    public static boolean riderControls(LivingEntity mount) {
        if (!RIDER_CONTROLS.active() || !sameThread(mount.level())) return true;
        Object legacy = EntityBridge.wrap(mount);
        if (legacy == null) return true;
        Object[] a = RIDER_CONTROLS.answer(legacy);
        return a == null || !Boolean.FALSE.equals(a[0]);
    }

    /** Server levels on their own thread, client levels on the client thread (the only thread that touches them). */
    private static boolean sameThread(Level level) {
        if (level instanceof ServerLevel sl) return ownThread(sl);
        return level != null && level.isClientSide;
    }

    /** {@link #CAN_SPAWN_HERE}: the hooks' answer for a natural spawn position, or the game's. */
    public static boolean canSpawnHere(ServerLevel level, net.minecraft.world.entity.MobCategory category, BlockPos pos, boolean ok) {
        if (!CAN_SPAWN_HERE.active() || !ownThread(level)) return ok;
        legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType type = null;
        for (legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType t : legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType.values()) if (t.mcc$modern() == category) type = t;
        if (type == null) return ok;
        Object[] a = CAN_SPAWN_HERE.answer(type, legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ());
        return a != null && a[0] instanceof Boolean b ? b : ok;
    }

    /** {@link #SPAWN_LIGHT}: a monster's spawn position check with the hooks' light answer (null: the game decides). */
    private static void spawnLight(net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck e) {
        if (!org.kylebeep.legacyconnector.core.SpawnAsk.due(e.getSpawnType()) || !(e.getEntity() instanceof net.minecraft.world.entity.monster.Monster mob) || !SPAWN_LIGHT.active() || !(e.getLevel() instanceof ServerLevel sl)
                || !ownThread(sl)) return;
        Object legacy = EntityBridge.wrap(mob);
        if (legacy == null) return;
        BlockPos pos = mob.blockPosition();
        boolean dark = net.minecraft.world.entity.monster.Monster.isDarkEnoughToSpawn(sl, pos, mob.getRandom());
        if (!(SPAWN_LIGHT.modify(0, dark, legacy) instanceof Boolean hooked) || hooked == dark) return;
        if (!hooked) {
            e.setResult(net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck.Result.FAIL);
        } else if (sl.getDifficulty() != net.minecraft.world.Difficulty.PEACEFUL
                && net.minecraft.world.entity.Mob.checkMobSpawnRules(mobType(mob), sl, e.getSpawnType(), pos, mob.getRandom())
                && mob.checkSpawnObstruction(sl)) {
            e.setResult(net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck.Result.SUCCEED);
        }
    }

    @SuppressWarnings("unchecked")
    private static net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.Mob> mobType(net.minecraft.world.entity.Mob mob) {
        return (net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.Mob>) mob.getType();
    }

    /** {@link #SPLASH_DAMAGE}: true when a hook dealt the damage of an instant potion itself. */
    public static boolean splashDamage(net.minecraft.world.effect.MobEffect effect, @javax.annotation.Nullable net.minecraft.world.entity.Entity thrower,
            LivingEntity target, int amplifier, double strength) {
        if (!SPLASH_DAMAGE.active() || !(target.level() instanceof ServerLevel sl) || !ownThread(sl)) return false;
        Object potion = PotionBridge.legacyOf(effect);
        Object t = EntityBridge.wrap(target);
        Object by = thrower instanceof LivingEntity l ? EntityBridge.wrap(l) : null;
        return potion != null && t != null && SPLASH_DAMAGE.stands(potion, by, t, amplifier, strength);
    }

    /** {@link #SNOW_STAYS}: true when a hook lets snow lie where the game would not (additive). */
    public static boolean snowStays(net.minecraft.world.level.LevelReader reader, BlockPos pos) {
        if (!SNOW_STAYS.active() || !(reader instanceof Level level) || !sameThread(level)) return false;
        Object[] a = SNOW_STAYS.answer(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ());
        return a != null && Boolean.TRUE.equals(a[0]);
    }

    /** {@link #LIGHTNING_CREATED}. */
    public static void lightningCreated(net.minecraft.world.entity.Entity bolt) {
        if (!LIGHTNING_CREATED.active() || !(bolt.level() instanceof ServerLevel sl) || !ownThread(sl)) return;
        Object legacy = EntityBridge.wrap(bolt);
        if (legacy != null) LIGHTNING_CREATED.fire(legacy);
    }

    /** {@link #DAMAGE_SOURCE} (the shim's constructor). */
    public static void damageSource(legacyconnector.v1_7_10.net.minecraft.util.EntityDamageSource source, String type, Object entity) {
        if (DAMAGE_SOURCE.active()) DAMAGE_SOURCE.fire(source, type, entity);
    }

    /** {@link #DAMAGE_SOURCE_INDIRECT} (the shim's constructor). */
    public static void damageSourceIndirect(legacyconnector.v1_7_10.net.minecraft.util.EntityDamageSourceIndirect source, String type, Object direct, Object indirect) {
        if (DAMAGE_SOURCE_INDIRECT.active()) DAMAGE_SOURCE_INDIRECT.fire(source, type, direct, indirect);
    }

    /** {@link #ENTITY_UPDATE}: the hook's event posted on the legacy bus before an entity ticks; canceled, the tick is left out. */
    private static void entityUpdate(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre e) {
        var entity = e.getEntity();
        if (!ENTITY_UPDATE.active() || !sameThread(entity.level())) return;
        Object legacy = EntityBridge.wrap(entity);
        if (legacy == null) return;
        Object[] a = ENTITY_UPDATE.answer(legacy);
        if (a != null && a[0] instanceof legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event event
                && legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event)) e.setCanceled(true);
    }

    /** {@link #VILLAGER_TRADE} after a player traded with a villager (or a wandering trader). */
    private static void villagerTrade(net.neoforged.neoforge.event.entity.player.TradeWithVillagerEvent e) {
        if (!VILLAGER_TRADE.active() || !(e.getEntity().level() instanceof ServerLevel sl) || !ownThread(sl)) return;
        Object merchant = EntityBridge.wrap(e.getAbstractVillager());
        Object player = EntityBridge.wrap(e.getEntity());
        var offer = e.getMerchantOffer();
        if (!(merchant instanceof legacyconnector.v1_7_10.net.minecraft.entity.IMerchant) || player == null) return;
        var cost = offer.getCostB();
        var recipe = new legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipe(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(offer.getCostA()),
                cost.isEmpty() ? null : legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(cost), legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(offer.getResult()));
        VILLAGER_TRADE.fire(merchant, player, recipe);
    }

    /** {@link #TRACKING_STARTS}. */
    private static void trackingStarts(net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking e) {
        if (!TRACKING_STARTS.active() || !(e.getTarget().level() instanceof ServerLevel sl) || !ownThread(sl)) return;
        Object legacy = EntityBridge.wrap(e.getTarget());
        if (legacy != null) TRACKING_STARTS.fire(legacy);
    }

    /** After a dungeon or structure chest was filled: coremods add to (or change) the chest. Values: the structure (generator or piece), the chest. */
    public static final Site CHEST_FILLED = CoremodSites.site("structure chest filled",
            new Class<?>[] {Object.class, legacyconnector.v1_7_10.net.minecraft.inventory.IInventory.class}, "net/minecraft/world/gen/feature/WorldGenDungeons.func_76484_a(Lnet/minecraft/world/World;Ljava/util/Random;III)Z#after:invokestatic net/minecraft/util/WeightedRandomChestContent.func_76293_a(Ljava/util/Random;[Lnet/minecraft/util/WeightedRandomChestContent;Lnet/minecraft/inventory/IInventory;I)V", "net/minecraft/world/gen/structure/StructureComponent.func_74879_a(Lnet/minecraft/world/World;Lnet/minecraft/world/gen/structure/StructureBoundingBox;Ljava/util/Random;III[Lnet/minecraft/util/WeightedRandomChestContent;I)Z#after:invokestatic net/minecraft/util/WeightedRandomChestContent.func_76293_a(Ljava/util/Random;[Lnet/minecraft/util/WeightedRandomChestContent;Lnet/minecraft/inventory/IInventory;I)V", "net/minecraft/world/gen/structure/StructureMineshaftPieces$Corridor.func_74879_a(Lnet/minecraft/world/World;Lnet/minecraft/world/gen/structure/StructureBoundingBox;Ljava/util/Random;III[Lnet/minecraft/util/WeightedRandomChestContent;I)Z#after:invokestatic net/minecraft/util/WeightedRandomChestContent.func_76293_a(Ljava/util/Random;[Lnet/minecraft/util/WeightedRandomChestContent;Lnet/minecraft/inventory/IInventory;I)V");

    /** EntityMob.attackEntityFrom: whether a hurt monster turns on its attacker. Values: mob, damage source, amount; returns the answer. */
    public static final Site AGGRO = CoremodSites.site("monster turns on its attacker",
            new Class<?>[] {LIVING, legacyconnector.v1_7_10.net.minecraft.util.DamageSource.class, float.class}, "net/minecraft/entity/monster/EntityMob.func_70097_a(Lnet/minecraft/util/DamageSource;F)Z#after:aload 0", "net/minecraft/entity/monster/EntityPigZombie.func_70097_a(Lnet/minecraft/util/DamageSource;F)Z#before:ifeq").returns(boolean.class);

    /** {@link #AGGRO}: false when a hook keeps a hurt monster from taking its attacker as target. */
    public static boolean aggro(LivingEntity mob, net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (!AGGRO.active() || !(mob instanceof net.minecraft.world.entity.monster.Monster) || !(mob.level() instanceof ServerLevel sl) || !ownThread(sl)) return true;
        Object legacy = EntityBridge.wrap(mob);
        if (legacy == null) return true;
        return turnsOn(legacy, legacyconnector.v1_7_10.net.minecraft.util.DamageSource.mcc$wrap(source), amount);
    }

    /** The attacker is recorded at the end of the method: a hook after which it returned, whatever it returned, or which jumps over that answers no. */
    static boolean turnsOn(Object mob, Object source, float amount) {
        return AGGRO.answersOr(said -> said ? null : false, mob, source, amount) == null;
    }

    /** Container.slotClick, at the start: true cancels the click. Values: container, slot, button, mode, player. */
    public static final Site SLOT_CLICK = CoremodSites.site("container click", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.inventory.Container.class, int.class, int.class, int.class, PLAYER},
            "net/minecraft/inventory/Container.func_75144_a(IIILnet/minecraft/entity/player/EntityPlayer;)Lnet/minecraft/item/ItemStack;#head").returns(boolean.class);

    /** Container.slotClick, in place of "may the player take from the slot". Values: slot, player, button; returns the answer. */
    public static final Site SLOT_TAKE = CoremodSites.site("slot can be taken from", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.inventory.Slot.class, PLAYER, int.class},
            "net/minecraft/inventory/Container.func_75144_a(IIILnet/minecraft/entity/player/EntityPlayer;)Lnet/minecraft/item/ItemStack;#replace:func_82869_a(Lnet/minecraft/entity/player/EntityPlayer;)Z").returns(boolean.class);

    /** Slot.putStack, at the start. Values: slot, stack. */
    public static final Site SLOT_PUT = CoremodSites.site("stack put in slot", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.inventory.Slot.class, STACK}, "net/minecraft/inventory/Slot.func_75215_d(Lnet/minecraft/item/ItemStack;)V#after:aload 0");

    /** EntityVillager.getRecipes, last thing: the trades a player is offered. Values: trades, player; returns the trades. */
    public static final Site TRADE_LIST = CoremodSites.site("trades offered to a player", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipeList.class, PLAYER},
            "net/minecraft/entity/passive/EntityVillager.func_70934_b(Lnet/minecraft/entity/player/EntityPlayer;)Lnet/minecraft/village/MerchantRecipeList;#tail").returns(legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipeList.class);

    /** MerchantRecipeList.canRecipeBeUsed: the trade the offered items match. Values: trades, item, second item, index; returns the trade (or null). */
    public static final Site TRADE_MATCH = CoremodSites.site("trade matching", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipeList.class, STACK, STACK, int.class},
            "net/minecraft/village/MerchantRecipeList.func_77203_a(Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemStack;I)Lnet/minecraft/village/MerchantRecipe;#replace:func_77398_c()Z").returns(legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipe.class);

    /** EntityPlayer.dropOneItem, at the start: true keeps the held stack. Values: player, whether the whole stack is meant. */
    public static final Site DROP_HELD = CoremodSites.site("held stack thrown", new Class<?>[] {PLAYER, boolean.class},
            "net/minecraft/entity/player/EntityPlayer.func_71040_bB(Z)Lnet/minecraft/entity/item/EntityItem;#head",
            "net/minecraft/entity/player/EntityPlayer.func_71040_bB(Z)Lnet/minecraft/entity/item/EntityItem;#after:aload 0").returns(boolean.class);

    /** {@link #DROP_HELD} (the drop key and the shim's dropOneItem). */
    public static boolean dropRefused(Object player, boolean all) {
        return DROP_HELD.listed() && DROP_HELD.active() && DROP_HELD.cancels(player, all);
    }

    /** {@link #SLOT_CLICK}: true when a hook canceled the click. */
    public static boolean slotClickCanceled(legacyconnector.v1_7_10.net.minecraft.inventory.Container container, int slot, int button, int mode, net.minecraft.world.entity.player.Player player) {
        if (!SLOT_CLICK.active()) return false;
        Object p = EntityBridge.wrap(player);
        return p != null && SLOT_CLICK.cancels(container, slot, button, mode, p);
    }

    /** {@link #SLOT_TAKE}: the hooks' answer, or null to ask the slot. */
    public static Boolean slotTake(legacyconnector.v1_7_10.net.minecraft.inventory.Slot slot, net.minecraft.world.entity.player.Player player) {
        if (!SLOT_TAKE.active()) return null;
        Object p = EntityBridge.wrap(player);
        if (p == null) return null;
        Object[] a = SLOT_TAKE.answer(slot, p, 0);
        return a != null && a[0] instanceof Boolean b ? b : null;
    }

    /** {@link #SLOT_PUT} (the shim's putStack). */
    public static void slotPut(legacyconnector.v1_7_10.net.minecraft.inventory.Slot slot, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        if (SLOT_PUT.active()) SLOT_PUT.fire(slot, stack);
    }

    /** {@link #TRADE_LIST} (the shim's getRecipes). */
    public static legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipeList tradeList(legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipeList list, Object player) {
        if (!TRADE_LIST.active() || player == null) return list;
        Object r = TRADE_LIST.modify(0, list, player);
        return r instanceof legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipeList l ? l : list;
    }

    /** {@link #TRADE_MATCH}: the hooks' answer (an array holding the trade or null), or null to match as the game does. */
    public static Object[] tradeMatch(legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipeList list, legacyconnector.v1_7_10.net.minecraft.item.ItemStack buy, legacyconnector.v1_7_10.net.minecraft.item.ItemStack secondBuy, int index) {
        return TRADE_MATCH.active() ? TRADE_MATCH.answer(list, buy, secondBuy, index) : null;
    }

    /** PathFinder / EntityAIDoorInteract: whether a block is a wooden door (mobs path through and open it). Value: block; returns the answer. */
    public static final Site WOODEN_DOOR = CoremodSites.site("block is a wooden door", new Class<?>[] {BLOCK}, "=net/minecraft/pathfinding/PathFinder.func_82565_a(Lnet/minecraft/entity/Entity;IIILnet/minecraft/pathfinding/PathPoint;ZZZ)I#after:aload 12", "=net/minecraft/pathfinding/PathFinder.func_82565_a(Lnet/minecraft/entity/Entity;IIILnet/minecraft/pathfinding/PathPoint;ZZZ)I#after:aload 12@2", "net/minecraft/entity/ai/EntityAIDoorInteract.func_151503_a(III)Lnet/minecraft/block/BlockDoor;#after:aload 4").returns(boolean.class);

    /** PathFinder: whether a block is a fence gate (passable while open). Value: block; returns the answer. */
    public static final Site FENCE_GATE = CoremodSites.site("block is a fence gate", new Class<?>[] {BLOCK}, "=net/minecraft/pathfinding/PathFinder.func_82565_a(Lnet/minecraft/entity/Entity;IIILnet/minecraft/pathfinding/PathPoint;ZZZ)I#after:aload 12@3").returns(boolean.class);

    /** EntityAINearestAttackableTarget's selector, last thing: whether a candidate may be targeted. Values: answer, task, candidate; returns the answer. */
    public static final Site TARGET_CANDIDATE = CoremodSites.site("target candidate allowed",
            new Class<?>[] {boolean.class, legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAINearestAttackableTarget.class, ENTITY}, "net/minecraft/entity/ai/EntityAINearestAttackableTarget$1.func_82704_a(Lnet/minecraft/entity/Entity;)Z#tail").returns(boolean.class);

    /** EntityAINearestAttackableTarget.shouldExecute, the chosen target. Values: target, task; returns the target. */
    public static final Site TARGET_CHOSEN = CoremodSites.site("target chosen",
            new Class<?>[] {LIVING, legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAINearestAttackableTarget.class}, "net/minecraft/entity/ai/EntityAINearestAttackableTarget.func_75250_a()Z#after:checkcast net/minecraft/entity/EntityLivingBase").returns(LIVING);

    /** EntityPigZombie.attackEntityFrom: whether the pigmen around join in. Values: pigman, attacker, damage source, amount; returns the answer. */
    public static final Site PIGMEN_JOIN = CoremodSites.site("pigmen anger spreads",
            new Class<?>[] {LIVING, ENTITY, legacyconnector.v1_7_10.net.minecraft.util.DamageSource.class, float.class}, "net/minecraft/entity/monster/EntityPigZombie.func_70097_a(Lnet/minecraft/util/DamageSource;F)Z#before:ifeq").returns(boolean.class);

    /** {@link #PIGMEN_JOIN}: false when a hook keeps an angry pigman from calling the pigmen around (its last hurt is the attack). */
    public static boolean pigmenJoin(LivingEntity pigman, float amount) {
        if (!PIGMEN_JOIN.active() || !(pigman.level() instanceof ServerLevel sl) || !ownThread(sl)) return true;
        var source = pigman.getLastDamageSource();
        LivingEntity attacker = pigman.getLastHurtByMob();
        Object legacy = EntityBridge.wrap(pigman);
        Object by = attacker == null ? null : EntityBridge.wrap(attacker);
        if (legacy == null || by == null || source == null) return true;
        Object[] a = PIGMEN_JOIN.answer(legacy, by, legacyconnector.v1_7_10.net.minecraft.util.DamageSource.mcc$wrap(source), amount);
        return a == null || !Boolean.FALSE.equals(a[0]);
    }

    /** Enchantment.canApply: whether an enchantment fits an item. Values: enchantment, stack; returns the answer. Asked for legacy items only. */
    public static final Site ENCHANT_VALID = CoremodSites.site("enchantment fits item", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment.class, STACK}, "net/minecraft/enchantment/Enchantment.func_92089_a(Lnet/minecraft/item/ItemStack;)Z#replace:func_77973_b()Lnet/minecraft/item/Item;").returns(boolean.class);

    /** EntityLivingBase.getTotalArmorValue: the armor points of one worn legacy armor piece. Value: stack; returns the points. */
    public static final Site ARMOR_PIECE = CoremodSites.site("armor points of a piece", new Class<?>[] {STACK}, "net/minecraft/entity/EntityLivingBase.func_70658_aO()I#replace:func_77973_b()Lnet/minecraft/item/Item;").returns(int.class);

    /** EntityLivingBase.onDeath: whether the kill counts as a player's (looting applies). Values: attacker, damage source; returns the answer. */
    public static final Site PLAYER_KILL = CoremodSites.site("kill counts for looting", new Class<?>[] {ENTITY, legacyconnector.v1_7_10.net.minecraft.util.DamageSource.class}, "net/minecraft/entity/EntityLivingBase.func_70645_a(Lnet/minecraft/util/DamageSource;)V#before:ifeq").returns(boolean.class);

    /** Entity.handleLavaMovement: whether an entity is in lava. Value: entity; returns the answer. Asked when a mod block is around the entity. */
    public static final Site IN_LAVA = CoremodSites.site("entity in lava", new Class<?>[] {ENTITY}, "net/minecraft/entity/Entity.func_70058_J()Z#replace:func_72314_b(DDD)Lnet/minecraft/util/AxisAlignedBB;").returns(boolean.class);

    /** EntityArrow.onUpdate: the collision box an arrow sticks in. Values: arrow, world, x, y, z; returns the box (or null). */
    public static final Site ARROW_BOX = CoremodSites.site("arrow block box", new Class<?>[] {ENTITY, WORLD, int.class, int.class, int.class}, "net/minecraft/entity/projectile/EntityArrow.func_70071_h_()V#replace:func_149668_a(Lnet/minecraft/world/World;III)Lnet/minecraft/util/AxisAlignedBB;")
            .returns(legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.class);

    /** EntityFireball / EntityThrowable.onUpdate: the block a projectile's move hits. Values: projectile, from, to; returns the hit (or null). */
    public static final Site PROJECTILE_TRACE = CoremodSites.site("projectile block trace", new Class<?>[] {ENTITY, legacyconnector.v1_7_10.net.minecraft.util.Vec3.class, legacyconnector.v1_7_10.net.minecraft.util.Vec3.class}, "net/minecraft/entity/projectile/EntityFireball.func_70071_h_()V#replace:func_72933_a(Lnet/minecraft/util/Vec3;Lnet/minecraft/util/Vec3;)Lnet/minecraft/util/MovingObjectPosition;", "net/minecraft/entity/projectile/EntityThrowable.func_70071_h_()V#replace:func_72933_a(Lnet/minecraft/util/Vec3;Lnet/minecraft/util/Vec3;)Lnet/minecraft/util/MovingObjectPosition;")
            .returns(legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition.class);

    /** EntityArrow.onUpdate: the block an arrow's move hits. Values: arrow, from, to, liquids, ignore boxless blocks, last uncollidable; returns the hit. */
    public static final Site ARROW_TRACE = CoremodSites.site("arrow block trace",
            new Class<?>[] {ENTITY, legacyconnector.v1_7_10.net.minecraft.util.Vec3.class, legacyconnector.v1_7_10.net.minecraft.util.Vec3.class, boolean.class, boolean.class, boolean.class}, "net/minecraft/entity/projectile/EntityArrow.func_70071_h_()V#replace:func_147447_a(Lnet/minecraft/util/Vec3;Lnet/minecraft/util/Vec3;ZZZ)Lnet/minecraft/util/MovingObjectPosition;")
            .returns(legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition.class);

    /** 1.7.10 ids of the vanilla enchantments, by their 1.21 names. */
    private static final java.util.Map<String, Integer> VANILLA_ENCHANT_IDS = java.util.Map.ofEntries(java.util.Map.entry("protection", 0),
            java.util.Map.entry("fire_protection", 1), java.util.Map.entry("feather_falling", 2), java.util.Map.entry("blast_protection", 3),
            java.util.Map.entry("projectile_protection", 4), java.util.Map.entry("respiration", 5), java.util.Map.entry("aqua_affinity", 6),
            java.util.Map.entry("thorns", 7), java.util.Map.entry("sharpness", 16), java.util.Map.entry("smite", 17), java.util.Map.entry("bane_of_arthropods", 18),
            java.util.Map.entry("knockback", 19), java.util.Map.entry("fire_aspect", 20), java.util.Map.entry("looting", 21), java.util.Map.entry("efficiency", 32),
            java.util.Map.entry("silk_touch", 33), java.util.Map.entry("unbreaking", 34), java.util.Map.entry("fortune", 35), java.util.Map.entry("power", 48),
            java.util.Map.entry("punch", 49), java.util.Map.entry("flame", 50), java.util.Map.entry("infinity", 51), java.util.Map.entry("luck_of_the_sea", 61),
            java.util.Map.entry("lure", 62));

    /** {@link #ENCHANT_VALID} for a legacy item and a vanilla enchantment: the hooks' answer, or null to leave it to the game. */
    public static Boolean enchantValid(net.minecraft.world.item.ItemStack stack, net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment) {
        if (!ENCHANT_VALID.active()) return null;
        var key = enchantment.unwrapKey().orElse(null);
        if (key == null || !"minecraft".equals(key.location().getNamespace())) return null;
        Integer id = VANILLA_ENCHANT_IDS.get(key.location().getPath());
        var legacy = id == null ? null : legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment.enchantmentsList[id];
        if (legacy == null) return null;
        Object[] a = ENCHANT_VALID.answer(legacy, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack));
        return a != null && a[0] instanceof Boolean b ? b : null;
    }

    /** {@link #ARMOR_PIECE}: the armor value with each worn legacy armor piece counted at the hooks' points instead of its own. */
    public static int armorValue(LivingEntity entity, int value) {
        if (!ARMOR_PIECE.active() || !(entity.level() instanceof ServerLevel sl) || !ownThread(sl)) return value;
        double delta = 0;
        for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) {
            if (!slot.isArmor()) continue;
            var stack = entity.getItemBySlot(slot);
            if (stack.isEmpty()) continue;
            var legacy = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
            if (!(legacy.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemArmor)) continue;
            Object[] a = ARMOR_PIECE.answer(legacy);
            if (a == null || !(a[0] instanceof Number n)) continue;
            double[] own = {0};
            stack.forEachModifier(slot, (attribute, modifier) -> {
                if (attribute.is(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR)
                        && modifier.operation() == net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE) own[0] += modifier.amount();
            });
            delta += n.intValue() - own[0];
        }
        return delta == 0 ? value : Math.max(0, (int) Math.floor(value + delta));
    }

    /** Set while a death's loot drops after {@link #PLAYER_KILL} said the kill does not count: looting is 0 then. */
    public static final ThreadLocal<Boolean> NO_LOOTING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /** {@link #PLAYER_KILL}: false when a hook says a player's kill does not count for looting (1.7.10 gave looting to player kills only). */
    public static boolean playerKill(LivingEntity victim, net.minecraft.world.damagesource.DamageSource source) {
        if (!PLAYER_KILL.active() || !(source.getEntity() instanceof net.minecraft.world.entity.player.Player player)
                || !(victim.level() instanceof ServerLevel sl) || !ownThread(sl)) return true;
        Object legacy = EntityBridge.wrap(player);
        if (legacy == null) return true;
        Object[] a = PLAYER_KILL.answer(legacy, legacyconnector.v1_7_10.net.minecraft.util.DamageSource.mcc$wrap(source));
        return a == null || !Boolean.FALSE.equals(a[0]);
    }

    /** {@link #IN_LAVA}: true when a hook counts an entity among mod blocks as in lava (asked once a tick, only next to mod blocks). */
    public static boolean inLava(net.minecraft.world.entity.Entity entity) {
        if (!IN_LAVA.active() || !(entity.level() instanceof ServerLevel sl) || !ownThread(sl)) return false;
        var box = entity.getBoundingBox().inflate(-0.1, -0.4, -0.1);
        int x0 = net.minecraft.util.Mth.floor(box.minX), x1 = net.minecraft.util.Mth.floor(box.maxX + 1), y0 = net.minecraft.util.Mth.floor(box.minY),
                y1 = net.minecraft.util.Mth.floor(box.maxY + 1), z0 = net.minecraft.util.Mth.floor(box.minZ), z1 = net.minecraft.util.Mth.floor(box.maxZ + 1);
        if ((long) (x1 - x0) * (y1 - y0) * (z1 - z0) > 64) return false;
        var cursor = new net.minecraft.core.BlockPos.MutableBlockPos();
        boolean modBlock = false;
        for (int x = x0; x < x1 && !modBlock; x++) for (int y = y0; y < y1 && !modBlock; y++) for (int z = z0; z < z1 && !modBlock; z++) {
            if (!sl.isLoaded(cursor.set(x, y, z))) return false;
            modBlock = sl.getBlockState(cursor).getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
        }
        if (!modBlock) return false;
        Object legacy = EntityBridge.wrap(entity);
        if (legacy == null) return false;
        Object[] a = IN_LAVA.answer(legacy);
        return a != null && Boolean.TRUE.equals(a[0]);
    }

    /**
     * 1.7.10 places whose coremod hooks were performance replacements or fixes of 1.7.10's own bugs and limits, which 1.21 (or the shim, where it
     * stands in for the 1.7.10 class) already handles: the game's own behaviour runs there, and the start report lists them as handled, not missing.
     * Keyed to the vanilla place, with what handles it.
     */
    public static final java.util.Map<String, String> NATIVE = java.util.Map.ofEntries(
            java.util.Map.entry("net/minecraft/world/gen/structure/StructureStrongholdPieces$Stairs2.func_151553_a()Lnet/minecraft/world/ChunkPosition;#replace:func_151553_a()Lnet/minecraft/world/ChunkPosition;", "1.21's eyes of ender fly to the stronghold's portal room"),
            java.util.Map.entry("net/minecraft/block/BlockDirt.func_149643_k(Lnet/minecraft/world/World;III)I#replace:func_72805_g(III)I", "coarse dirt is a 1.21 block with its own drop, item and creative entry"),
            java.util.Map.entry("net/minecraft/block/BlockDirt.func_149644_j(I)Lnet/minecraft/item/ItemStack;#replace:func_149644_j(I)Lnet/minecraft/item/ItemStack;", "coarse dirt is a 1.21 block with its own drop, item and creative entry"),
            java.util.Map.entry("net/minecraft/block/BlockDirt.func_149666_a(Lnet/minecraft/item/Item;Lnet/minecraft/creativetab/CreativeTabs;Ljava/util/List;)V#replace:<init>(Lnet/minecraft/block/Block;II)V", "coarse dirt is a 1.21 block with its own drop, item and creative entry"),
            java.util.Map.entry("net/minecraft/block/BlockDirt.func_149692_a(I)I#const:0", "coarse dirt is a 1.21 block with its own drop, item and creative entry"),
            java.util.Map.entry("net/minecraft/block/BlockFence.func_149825_a(Lnet/minecraft/block/Block;)Z#const:1", "pressure plates stand on fence posts in 1.21"),
            java.util.Map.entry("net/minecraft/block/BlockTrapDoor.func_149707_d(Lnet/minecraft/world/World;IIII)Z#replace:func_147439_a(III)Lnet/minecraft/block/Block;", "trapdoors need no supporting block in 1.21"),
            java.util.Map.entry("net/minecraft/block/BlockTrapDoor.func_150119_a(Lnet/minecraft/block/Block;)Z#replace:func_76218_k()Z", "trapdoors need no supporting block in 1.21"),
            java.util.Map.entry("net/minecraft/block/BlockStaticLiquid.func_149674_a(Lnet/minecraft/world/World;IIILjava/util/Random;)V#replace:nextInt(I)I", "lava and water ticks in 1.21 never load chunks"),
            java.util.Map.entry("net/minecraft/entity/monster/EntityEnderman.<clinit>()V#head", "endermen pick up what the enderman_holdable tag holds"),
            java.util.Map.entry("net/minecraft/init/Bootstrap$11.func_82487_b(Lnet/minecraft/dispenser/IBlockSource;Lnet/minecraft/item/ItemStack;)Lnet/minecraft/item/ItemStack;#replace:equals(Ljava/lang/Object;)Z", "1.21's dispenser behaviours"),
            java.util.Map.entry("net/minecraft/inventory/ContainerEnchantment.<init>(Lnet/minecraft/entity/player/InventoryPlayer;Lnet/minecraft/world/World;III)V#tail", "the enchanting slot holds a single item, as 1.21's enchanting table does"),
            java.util.Map.entry("net/minecraft/nbt/NBTTagByteArray.toString()Ljava/lang/String;#head", "a byte array prints only its size, as 1.7.10 wrote it"),
            java.util.Map.entry("net/minecraft/util/EntityDamageSource.func_151519_b(Lnet/minecraft/entity/EntityLivingBase;)Lnet/minecraft/util/IChatComponent;#after:aload 0", "1.21's death messages name the weapon"),
            java.util.Map.entry("net/minecraft/stats/StatList.<clinit>()V#tail", "an optional switch that leaves statistics out for speed; 1.21 keeps its statistics registry"),
            java.util.Map.entry("net/minecraft/stats/StatList.func_151176_b(Lnet/minecraft/entity/EntityList$EntityEggInfo;)Lnet/minecraft/stats/StatBase;#after:aload 0", "an optional switch that leaves statistics out for speed; 1.21 keeps its statistics registry"),
            java.util.Map.entry("net/minecraft/stats/StatList.func_151177_a(Ljava/lang/String;)Lnet/minecraft/stats/StatBase;#after:checkcast net/minecraft/stats/StatBase", "an optional switch that leaves statistics out for speed; 1.21 keeps its statistics registry"),
            java.util.Map.entry("net/minecraft/stats/StatList.func_151178_a()V#head", "an optional switch that leaves statistics out for speed; 1.21 keeps its statistics registry"),
            java.util.Map.entry("net/minecraft/stats/StatList.func_151182_a(Lnet/minecraft/entity/EntityList$EntityEggInfo;)Lnet/minecraft/stats/StatBase;#after:aload 0", "an optional switch that leaves statistics out for speed; 1.21 keeps its statistics registry"),
            java.util.Map.entry("net/minecraft/entity/item/EntityItem.func_85054_d()V#replace:func_72314_b(DDD)Lnet/minecraft/util/AxisAlignedBB;", "1.21 merges nearby dropped items itself"),
            java.util.Map.entry("net/minecraft/inventory/Container.func_75135_a(Lnet/minecraft/item/ItemStack;IIZ)Z#const:1", "legacy containers' shift-click follows 1.21's rules (slot limits and validity)"),
            java.util.Map.entry("net/minecraft/item/crafting/FurnaceRecipes.<init>()V#tail", "furnace recipes go through the shim's list into 1.21's recipe manager"),
            java.util.Map.entry("net/minecraft/item/crafting/FurnaceRecipes.func_151394_a(Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemStack;F)V#replace:put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", "furnace recipes go through the shim's list into 1.21's recipe manager"),
            java.util.Map.entry("net/minecraft/item/crafting/FurnaceRecipes.func_151395_a(Lnet/minecraft/item/ItemStack;)Lnet/minecraft/item/ItemStack;#replace:entrySet()Ljava/util/Set;", "furnace recipes go through the shim's list into 1.21's recipe manager"),
            java.util.Map.entry("net/minecraft/item/crafting/FurnaceRecipes.func_151395_a(Lnet/minecraft/item/ItemStack;)Lnet/minecraft/item/ItemStack;#replace:next()Ljava/lang/Object;", "furnace recipes go through the shim's list into 1.21's recipe manager"),
            java.util.Map.entry("net/minecraft/item/crafting/FurnaceRecipes.func_151398_b(Lnet/minecraft/item/ItemStack;)F#replace:entrySet()Ljava/util/Set;", "furnace recipes go through the shim's list into 1.21's recipe manager"),
            java.util.Map.entry("net/minecraft/item/crafting/FurnaceRecipes.func_151398_b(Lnet/minecraft/item/ItemStack;)F#replace:next()Ljava/lang/Object;", "furnace recipes go through the shim's list into 1.21's recipe manager"),
            java.util.Map.entry("net/minecraft/item/crafting/FurnaceRecipes.func_151395_a(Lnet/minecraft/item/ItemStack;)Lnet/minecraft/item/ItemStack;#head", "furnace recipes go through the shim's list into 1.21's recipe manager"),
            java.util.Map.entry("net/minecraft/item/crafting/FurnaceRecipes.func_151395_a(Lnet/minecraft/item/ItemStack;)Lnet/minecraft/item/ItemStack;#head@2", "furnace recipes go through the shim's list into 1.21's recipe manager"),
            java.util.Map.entry("net/minecraft/item/crafting/FurnaceRecipes.func_151398_b(Lnet/minecraft/item/ItemStack;)F#head", "furnace recipes go through the shim's list into 1.21's recipe manager"),
            java.util.Map.entry("net/minecraft/item/crafting/FurnaceRecipes.func_151398_b(Lnet/minecraft/item/ItemStack;)F#replace:func_77973_b()Lnet/minecraft/item/Item;", "furnace recipes go through the shim's list into 1.21's recipe manager"),
            java.util.Map.entry("net/minecraft/item/crafting/FurnaceRecipes.func_77599_b()Ljava/util/Map;#head", "furnace recipes go through the shim's list into 1.21's recipe manager"),
            java.util.Map.entry("net/minecraft/item/crafting/FurnaceRecipes.func_77599_b()Ljava/util/Map;#head@2", "furnace recipes go through the shim's list into 1.21's recipe manager"),
            java.util.Map.entry("net/minecraft/util/ChunkCoordinates.hashCode()I#const:8", "the shim's coordinate hash spreads well"),
            java.util.Map.entry("net/minecraft/world/chunk/Chunk.func_150807_a(IIILnet/minecraft/block/Block;I)Z#replace:func_76615_h(III)V", "1.21's light engine relights changed blocks"),
            java.util.Map.entry("net/minecraft/world/chunk/Chunk.func_150807_a(IIILnet/minecraft/block/Block;I)Z#replace:func_76615_h(III)V@2", "1.21's light engine relights changed blocks"),
            java.util.Map.entry("net/minecraft/world/biome/BiomeGenBase.func_150560_b(Lnet/minecraft/world/World;Ljava/util/Random;[Lnet/minecraft/block/Block;[BIID)V#head", "1.21 profiles generation itself (JFR, /debug)"),
            java.util.Map.entry("net/minecraft/world/biome/BiomeGenBase.func_150560_b(Lnet/minecraft/world/World;Ljava/util/Random;[Lnet/minecraft/block/Block;[BIID)V#tail", "1.21 profiles generation itself (JFR, /debug)"),
            // gameplay round 7
            java.util.Map.entry("net/minecraft/entity/Entity.func_70091_d(DDD)V#replace:func_72945_a(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/AxisAlignedBB;)Ljava/util/List;", "speed patch: a copy of the block-box gathering of moveEntity that leaves out entity boxes for entities that cannot be pushed; 1.21 movement asks only for entities that are solid to others"),
            // client round 7
            java.util.Map.entry("net/minecraft/client/gui/GuiChat.<clinit>()V#tail", "1.21 chat opens local files through its own open_file click action; untrusted links stay http(s) on purpose"),
            java.util.Map.entry("net/minecraft/client/renderer/InventoryEffectRenderer.func_147044_g()V#after:aload 0", "GL blend state fix for the effect list; 1.21's effect list sets its own blend state"),
            java.util.Map.entry("net/minecraft/client/network/NetHandlerPlayClient.func_147275_a(Lnet/minecraft/network/play/server/S18PacketEntityTeleport;)V#replace:func_149451_c()I", "1.21's client skips server teleports of entities it controls itself (isControlledByLocalInstance, ridden mounts)"),
            java.util.Map.entry("net/minecraft/client/network/NetHandlerPlayClient.func_147259_a(Lnet/minecraft/network/play/server/S14PacketEntity;)V#replace:func_149062_c()B", "1.21's client skips server moves of entities it controls itself (isControlledByLocalInstance, ridden mounts)"),
            java.util.Map.entry("net/minecraft/client/entity/EntityClientPlayerMP.func_110318_g()V#replace:func_110319_bJ()F", "1.21 sends the riding jump for any PlayerRideableJumping vehicle (no horse cast to crash on)"),
            java.util.Map.entry("net/minecraft/client/audio/SoundManager.<init>(Lnet/minecraft/client/audio/SoundHandler;Lnet/minecraft/client/settings/GameSettings;)V#replace:newArrayList()Ljava/util/ArrayList;", "1.21's sound engine skips unknown and empty sounds instead of failing on null"),
            // pre-1.7 only (1.4.7 to 1.6.4 lists, classes renamed to 1.7.10's): a numeric-id clash reporter in the id-taking Block constructor
            java.util.Map.entry("net/minecraft/block/Block.<init>(ILnet/minecraft/block/material/Material;)V#replace:<init>()V", "blocks are registered by name in 1.21; the layer's numeric-id facade hands out ids that never clash"));

    /** Whether a 1.7.10 place (its key, without an {@code @n} suffix) is one 1.21 handles itself. */
    public static boolean handledNatively(String site) {
        return nativeReason(site) != null;
    }

    /** What handles a place natively (1.7.10 places here, 1.12.2 places in {@code CoremodNative1122}), or null. */
    public static String nativeReason(String site) {
        String reason = NATIVE.get(site);
        if (reason != null) return reason;
        for (java.util.Map.Entry<String, String> e : NATIVE.entrySet()) if (e.getKey().replaceFirst("@\\d+$", "").equals(site)) return e.getValue();
        return org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodNative1122.reason(site);
    }

    /**
     * ServerConfigurationManager.serverUpdateMountedMovingPlayer, in place of the player's chunk update: hooks may skip it (stop loading chunks
     * around a player). Values: player manager, player. The modern game does the update; the hook only decides whether it happens.
     */
    public static final Site PLAYER_CHUNKS = CoremodSites.site("player chunk view update",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.server.management.PlayerManager.class, PLAYER}, "net/minecraft/server/management/ServerConfigurationManager.func_72358_d(Lnet/minecraft/entity/player/EntityPlayerMP;)V#replace:func_72685_d(Lnet/minecraft/entity/player/EntityPlayerMP;)V");

    /** {@link #PLAYER_CHUNKS}: false when a hook skipped the update it replaced. */
    public static boolean playerChunksUpdate(ServerLevel level, net.minecraft.server.level.ServerPlayer player) {
        if (!PLAYER_CHUNKS.active() || !ownThread(level)) return true;
        Object legacy = EntityBridge.wrap(player);
        if (legacy == null) return true;
        var updated = legacyconnector.v1_7_10.net.minecraft.server.management.PlayerManager.MCC_UPDATED;
        updated.set(Boolean.FALSE);
        Object[] a = PLAYER_CHUNKS.answer(((legacyconnector.v1_7_10.net.minecraft.world.WorldServer) legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level)).getPlayerManager(), legacy);
        boolean ran = updated.get();
        updated.set(Boolean.FALSE);
        return a == null || ran;
    }

    /**
     * MapGenVillage.Start, in place of the village's piece list: the weighted buildings a village may get (DragonAPI filters mods' buildings by a
     * per-village chance). Values: random, size, the village's start; returns the list.
     */
    public static final Site VILLAGE_PIECES = CoremodSites.site("village piece list",
            new Class<?>[] {java.util.Random.class, int.class, legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenVillage.Start.class}, "net/minecraft/world/gen/structure/MapGenVillage$Start.<init>(Lnet/minecraft/world/World;Ljava/util/Random;III)V#replace:func_75084_a(Ljava/util/Random;I)Ljava/util/List;").returns(java.util.List.class);

    /** The hooked piece list of the village being decorated (computed once per village: the buildings of one village ask in turn). */
    private static final org.kylebeep.legacyconnector.core.WorldLocal<Object[]> VILLAGE_LIST = new org.kylebeep.legacyconnector.core.WorldLocal<>();

    /** {@link #VILLAGE_PIECES} for the village whose start is at that chunk, or null without an answer. */
    public static java.util.List<?> villagePieces(java.util.Random rand, int chunkX, int chunkZ) {
        if (!VILLAGE_PIECES.active()) return null;
        long started = VILLAGE_LIST.generation();
        long key = net.minecraft.world.level.ChunkPos.asLong(chunkX, chunkZ);
        Object[] cached = VILLAGE_LIST.get();
        if (cached != null && (long) cached[0] == key && cached[1] == rand) return (java.util.List<?>) cached[2];
        Object[] a = VILLAGE_PIECES.answer(rand, 0, new legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenVillage.Start(null, rand, chunkX, chunkZ, 0));
        java.util.List<?> list = a != null && a[0] instanceof java.util.List<?> l ? l : null;
        VILLAGE_LIST.setIfCurrent(started, new Object[] {key, rand, list});
        return list;
    }

    /** EntityMinecart.updateOnTrack: whether the track boosts the cart (a powered rail). Values: cart, x, y, z, block, flag; returns the flag. */
    public static final Site RAIL_POWERED = CoremodSites.site("track boosts the cart",
            new Class<?>[] {ENTITY, int.class, int.class, int.class, BLOCK, boolean.class}, "=net/minecraft/entity/item/EntityMinecart.func_145821_a(IIIDDLnet/minecraft/block/Block;I)V#after:aload 8").returns(boolean.class);

    /** EntityMinecart.updateOnTrack: whether the track brakes the cart (an unpowered powered rail). Values as {@link #RAIL_POWERED}. */
    public static final Site RAIL_DEPOWERED = CoremodSites.site("track brakes the cart",
            new Class<?>[] {ENTITY, int.class, int.class, int.class, BLOCK, boolean.class}, "=net/minecraft/entity/item/EntityMinecart.func_145821_a(IIIDDLnet/minecraft/block/Block;I)V#after:aload 8@2").returns(boolean.class);

    /** Initialises the class (the start report counts these places). */
    public static void touch() {}

    /** Legacy code runs on the thread that owns the level only (chunk loading and C2ME's workers change chunks too). */
    static boolean ownThread(Level level) {
        if (level instanceof ServerLevel sl) return sl.getServer().isSameThread();
        return level.isClientSide() && Client.onRenderThread();
    }

    private static final class Client {
        static boolean onRenderThread() {
            return com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread();
        }
    }

    /**
     * The legacy view of the chunk a set-block site fires for, reused while consecutive changes stay in one chunk (a block update packet of the server
     * changes hundreds of blocks of one section; each view allocates the 1.7.10 chunk's arrays). Views of one chunk are equal, so mods see no difference.
     */
    private static final ThreadLocal<java.lang.ref.WeakReference<legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk>> LAST_VIEW = new ThreadLocal<>();

    static legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk view(LevelChunk chunk) {
        var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(chunk.getLevel());
        var ref = LAST_VIEW.get();
        var last = ref == null ? null : ref.get();
        if (last != null && last.mcc$modern() == chunk && last.worldObj == world) return last;
        // kept with the chunk while a collision coremod is listed (see ChunkViewAnchor): the same object World.getChunkFromChunkCoords hands out
        boolean anchor = chunk instanceof org.kylebeep.legacyconnector.core.ChunkViewAnchor && CoremodSitesCollision.CHANGE_ALLOWED.listed();
        if (anchor && ((org.kylebeep.legacyconnector.core.ChunkViewAnchor) chunk).mcc$anchoredView() instanceof legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk kept
                && kept.worldObj == world) return kept;
        var c = new legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk(world, chunk);
        if (anchor) ((org.kylebeep.legacyconnector.core.ChunkViewAnchor) chunk).mcc$anchorView(c);
        LAST_VIEW.set(new java.lang.ref.WeakReference<>(c));
        return c;
    }

    /** {@link #SET_BLOCK_PRE} for a write of what already stands there: the chunk was asked, and the hook told, before it compared the two. */
    public static void sameAgain(net.minecraft.world.level.LevelAccessor accessor, BlockPos pos, BlockState state) {
        if (accessor instanceof Level level && SET_BLOCK_PRE.active() && ownThread(level)) blockChanging(level.getChunkAt(pos), pos, state);
    }

    /** {@link #SET_BLOCK_PRE}. */
    public static void blockChanging(LevelChunk chunk, BlockPos pos, BlockState state) {
        Level level = chunk.getLevel();
        if (!SET_BLOCK_PRE.active() || !ownThread(level)) return;
        SET_BLOCK_PRE.fire(view(chunk), pos.getX() & 15, pos.getY(), pos.getZ() & 15,
                BlockBridge.legacyBlock(state), BlockBridge.legacyMeta(state));
    }

    /** {@link #SET_BLOCK_POST}. */
    public static void blockChanged(LevelChunk chunk, BlockPos pos) {
        Level level = chunk.getLevel();
        if (!SET_BLOCK_POST.active() || !ownThread(level)) return;
        SET_BLOCK_POST.fire(view(chunk), pos.getX() & 15, pos.getY(), pos.getZ() & 15);
    }

    /** {@link #ENDER_MASK}: whether a hook says the player is masked (the enderman then leaves them alone). */
    public static boolean enderMasked(LivingEntity enderman, Player player) {
        if (!ENDER_MASK.active()) return false;
        Object[] a = ENDER_MASK.answer(EntityBridge.wrap(player), EntityBridge.wrap(enderman));
        return a != null && Boolean.TRUE.equals(a[0]);
    }

    /** Players a hook let keep their inventory at their last death, until they respawn. */
    private static final Set<UUID> KEPT = ConcurrentHashMap.newKeySet();

    /** {@link #KEEP_INVENTORY}, asked once per death (when the inventory would drop); the answer holds for the experience and the respawn. */
    public static boolean keepsInventoryOnDeath(Player player) {
        if (player.level().isClientSide || !KEEP_INVENTORY.active()) return false;
        Object[] a = KEEP_INVENTORY.answer(EntityBridge.wrap(player));
        boolean keep = a != null && Boolean.TRUE.equals(a[0]);
        if (keep) KEPT.add(player.getUUID());
        else KEPT.remove(player.getUUID());
        return keep;
    }

    /** Whether a hook let the player keep the inventory at this death (experience drop). */
    public static boolean keptAtDeath(Player player) {
        return KEPT.contains(player.getUUID());
    }

    /** The respawned player takes the inventory over from the dead one: once. */
    public static boolean takeKept(Player dead) {
        return KEPT.remove(dead.getUUID());
    }

    /** {@link #APPLY_EFFECT}: the effect to apply (the given one when no hook changed it). */
    public static MobEffectInstance applyingEffect(LivingEntity entity, MobEffectInstance effect) {
        if (effect == null || !APPLY_EFFECT.active()) return effect;
        var legacy = legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.mcc$wrap(effect);
        if (legacy == null) return effect;
        Object r = APPLY_EFFECT.modify(0, legacy, EntityBridge.wrap(entity));
        if (r == legacy || !(r instanceof legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect changed)) return effect;
        return changed.mcc$modern();
    }

    /** {@link #RANDOM_TICK} / {@link #SCHEDULED_TICK}: true when a hook ran the tick (the game's own call is then left out). */
    public static boolean blockTick(boolean scheduled, ServerLevel level, BlockPos pos, BlockState state) {
        Site site = scheduled ? SCHEDULED_TICK : RANDOM_TICK;
        if (!site.active()) return false;
        // legacy blocks (their updateTick is the tick), and vanilla blocks' random and scheduled ticks (1.7.10 ran both through updateTick; the
        // view's updateTick runs randomTick, or tick while mcc$SCHEDULED is set); a modern mod's block keeps the game's own call
        boolean legacy = state.getBlock() instanceof LegacyBlockAdapter;
        Object block = BlockBridge.legacyBlock(state);
        if (!(block instanceof legacyconnector.v1_7_10.net.minecraft.block.Block b)) return false;
        if (!legacy && (b.mcc$vanilla == null || !BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("minecraft"))) return false;
        var flag = legacyconnector.v1_7_10.net.minecraft.block.Block.mcc$SCHEDULED;
        Boolean outer = flag.get();
        flag.set(scheduled);
        try {
            return site.stands(b, legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ(),
                    new java.util.Random(level.random.nextLong()));
        } finally {
            flag.set(outer);
        }
    }

    /** {@link #ENDER_DODGE}: the hook's answer (dodge or not), or null to leave it to the game. */
    public static Boolean enderDodges(LivingEntity enderman, net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (!ENDER_DODGE.active()) return null;
        Object[] a = ENDER_DODGE.answer(EntityBridge.wrap(enderman), legacyconnector.v1_7_10.net.minecraft.util.DamageSource.mcc$wrap(source), amount);
        return a != null && a[0] instanceof Boolean b ? b : null;
    }

    /** {@link #HARVEST_START} / {@link #HARVEST_END} from the modern game's {@code Block.playerDestroy} (vanilla blocks, legacy blocks that keep the base harvest). */
    public static void harvest(boolean end, Level level, Player player, BlockPos pos, BlockState state) {
        Site site = end ? HARVEST_END : HARVEST_START;
        if (!site.active() || !(level instanceof ServerLevel)) return;
        Object block = BlockBridge.legacyBlock(state);
        if (!(block instanceof legacyconnector.v1_7_10.net.minecraft.block.Block b)) return;
        legacyconnector.v1_7_10.net.minecraft.world.World world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        harvest(end, b, world, (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer) EntityBridge.wrap(player), pos.getX(), pos.getY(), pos.getZ(),
                BlockBridge.legacyMeta(state)); // the block is already gone from the world here: its metadata comes from the broken state
    }

    /** The same from the shim's {@code Block.harvestBlock} (a legacy block's own harvest that calls the base one). */
    public static void harvest(boolean end, legacyconnector.v1_7_10.net.minecraft.block.Block block, legacyconnector.v1_7_10.net.minecraft.world.World world,
            legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int x, int y, int z, int meta) {
        Site site = end ? HARVEST_END : HARVEST_START;
        if (site.active()) site.fire(block, world, player, x, y, z, meta);
    }

    /** {@link #LAVA_FIRE}: the hook's answer, or null to leave it to the game. */
    public static Boolean lavaIgnites(LevelReader reader, BlockPos pos) {
        if (!(reader instanceof Level level) || !LAVA_FIRE.active() || !ownThread(level)) return null;
        Object[] a = LAVA_FIRE.answer(BlockBridge.legacyBlock(net.minecraft.world.level.block.Blocks.LAVA.defaultBlockState()),
                legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ());
        return a != null && a[0] instanceof Boolean b ? b : null;
    }
}
