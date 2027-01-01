package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Mob;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * 1.7.10 coremod places of mobs, villager and item sounds, legacy path requests and pane connections (round 7). Generic: keyed by the vanilla method
 * a coremod patched, never by mod. Each place is a no-op unless the loader listed a hook for its key.
 */
public final class CoremodSitesMobs {
    private static final Class<?> BLOCK = legacyconnector.v1_7_10.net.minecraft.block.Block.class;
    private static final Class<?> WORLD = legacyconnector.v1_7_10.net.minecraft.world.World.class;
    private static final Class<?> ENTITY = legacyconnector.v1_7_10.net.minecraft.entity.Entity.class;
    private static final Class<?> LIVING = legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving.class;
    private static final Class<?> LIVING_DATA = legacyconnector.v1_7_10.net.minecraft.entity.IEntityLivingData.class;
    private static final Class<?> VILLAGER = legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityVillager.class;
    private static final Class<?> PATH = legacyconnector.v1_7_10.net.minecraft.pathfinding.PathEntity.class;

    private CoremodSitesMobs() {}

    /** A mob class of 1.7.10 and the 1.21.1 class whose instances ran its method (subclasses included, as the legacy super calls did). */
    public record ForClass(Class<?> modern, Site site) {}

    /** Whole keys at the places below, not joined at run time: the loader's list of places is read from the compiled constants. */
    private static final String ATTRIBUTES_SET = ".func_110147_ax()V#tail";
    private static final String SPAWNED_WITH = ".func_110161_a(Lnet/minecraft/entity/IEntityLivingData;)Lnet/minecraft/entity/IEntityLivingData;#tail";

    private static String nameOf(String key) {
        String type = key.substring(0, key.indexOf('.'));
        return type.substring(type.lastIndexOf('/') + 1);
    }

    private static ForClass attributes(String key, Class<?> modern) {
        return new ForClass(modern, CoremodSites.site("mob attributes set up (" + nameOf(key) + ")", new Class<?>[] {LIVING}, key));
    }

    /**
     * EntityXxx.applyEntityAttributes, last thing (1.7.10 ran it in the constructor, before a saved mob's NBT was read): the hook sets attribute base
     * values or modifiers. Replayed when a mob that was not loaded from disk joins a server level (a loaded mob's saved attributes win, as in 1.7.10).
     * Ordered from the base class down, as the super calls ran. Value: the mob.
     */
    private static final List<ForClass> ATTRIBUTES = List.of(
            attributes("net/minecraft/entity/EntityLiving" + ATTRIBUTES_SET, Mob.class),
            attributes("net/minecraft/entity/monster/EntityMob" + ATTRIBUTES_SET, net.minecraft.world.entity.monster.Monster.class),
            attributes("net/minecraft/entity/monster/EntityZombie" + ATTRIBUTES_SET, net.minecraft.world.entity.monster.Zombie.class),
            attributes("net/minecraft/entity/monster/EntityPigZombie" + ATTRIBUTES_SET, net.minecraft.world.entity.monster.ZombifiedPiglin.class),
            attributes("net/minecraft/entity/monster/EntitySkeleton" + ATTRIBUTES_SET, net.minecraft.world.entity.monster.AbstractSkeleton.class),
            attributes("net/minecraft/entity/monster/EntitySpider" + ATTRIBUTES_SET, net.minecraft.world.entity.monster.Spider.class),
            attributes("net/minecraft/entity/monster/EntityCaveSpider" + ATTRIBUTES_SET, net.minecraft.world.entity.monster.CaveSpider.class),
            attributes("net/minecraft/entity/monster/EntityCreeper" + ATTRIBUTES_SET, net.minecraft.world.entity.monster.Creeper.class),
            attributes("net/minecraft/entity/monster/EntityEnderman" + ATTRIBUTES_SET, net.minecraft.world.entity.monster.EnderMan.class),
            attributes("net/minecraft/entity/monster/EntityBlaze" + ATTRIBUTES_SET, net.minecraft.world.entity.monster.Blaze.class),
            attributes("net/minecraft/entity/monster/EntityGiantZombie" + ATTRIBUTES_SET, net.minecraft.world.entity.monster.Giant.class),
            attributes("net/minecraft/entity/monster/EntitySilverfish" + ATTRIBUTES_SET, net.minecraft.world.entity.monster.Silverfish.class),
            attributes("net/minecraft/entity/monster/EntityWitch" + ATTRIBUTES_SET, net.minecraft.world.entity.monster.Witch.class),
            attributes("net/minecraft/entity/monster/EntitySlime" + ATTRIBUTES_SET, net.minecraft.world.entity.monster.Slime.class),
            attributes("net/minecraft/entity/monster/EntityGhast" + ATTRIBUTES_SET, net.minecraft.world.entity.monster.Ghast.class),
            attributes("net/minecraft/entity/monster/EntityIronGolem" + ATTRIBUTES_SET, net.minecraft.world.entity.animal.IronGolem.class),
            attributes("net/minecraft/entity/monster/EntitySnowman" + ATTRIBUTES_SET, net.minecraft.world.entity.animal.SnowGolem.class),
            attributes("net/minecraft/entity/boss/EntityWither" + ATTRIBUTES_SET, net.minecraft.world.entity.boss.wither.WitherBoss.class),
            attributes("net/minecraft/entity/boss/EntityDragon" + ATTRIBUTES_SET, net.minecraft.world.entity.boss.enderdragon.EnderDragon.class),
            attributes("net/minecraft/entity/passive/EntityPig" + ATTRIBUTES_SET, net.minecraft.world.entity.animal.Pig.class),
            attributes("net/minecraft/entity/passive/EntityCow" + ATTRIBUTES_SET, net.minecraft.world.entity.animal.Cow.class),
            attributes("net/minecraft/entity/passive/EntitySheep" + ATTRIBUTES_SET, net.minecraft.world.entity.animal.Sheep.class),
            attributes("net/minecraft/entity/passive/EntityChicken" + ATTRIBUTES_SET, net.minecraft.world.entity.animal.Chicken.class),
            attributes("net/minecraft/entity/passive/EntityWolf" + ATTRIBUTES_SET, net.minecraft.world.entity.animal.Wolf.class),
            attributes("net/minecraft/entity/passive/EntityHorse" + ATTRIBUTES_SET, net.minecraft.world.entity.animal.horse.AbstractHorse.class),
            attributes("net/minecraft/entity/passive/EntityVillager" + ATTRIBUTES_SET, net.minecraft.world.entity.npc.Villager.class),
            attributes("net/minecraft/entity/passive/EntitySquid" + ATTRIBUTES_SET, net.minecraft.world.entity.animal.Squid.class),
            attributes("net/minecraft/entity/passive/EntityBat" + ATTRIBUTES_SET, net.minecraft.world.entity.ambient.Bat.class));

    private static ForClass spawned(String key, Class<?> modern) {
        return new ForClass(modern, CoremodSites.site("mob spawned with its data (" + nameOf(key) + ")", new Class<?>[] {LIVING, LIVING_DATA}, key));
    }

    /**
     * EntityXxx.onSpawnWithEgg, last thing: the hook adjusts a freshly spawned mob (child, equipment, attribute bonuses). Its 1.21.1 place is the end of the
     * matching {@code finalizeSpawn} (the hook runs after the class's own spawn setup, as at the tail in 1.7.10). The 1.7.10 group data has no modern
     * counterpart (zombie data is a baby/jockey record now, villager zombies are their own type): the hook gets null and its result is not used.
     * Only for mobs spawned into a server level (structure mobs placed during generation are not: legacy code must not touch the real level there).
     * Values: mob, data (null).
     */
    public static final ForClass SPAWNED_LIVING = spawned("net/minecraft/entity/EntityLiving" + SPAWNED_WITH, Mob.class);
    public static final ForClass SPAWNED_ZOMBIE = spawned("net/minecraft/entity/monster/EntityZombie" + SPAWNED_WITH, net.minecraft.world.entity.monster.Zombie.class);
    public static final ForClass SPAWNED_SKELETON = spawned("net/minecraft/entity/monster/EntitySkeleton" + SPAWNED_WITH, net.minecraft.world.entity.monster.AbstractSkeleton.class);
    public static final ForClass SPAWNED_SPIDER = spawned("net/minecraft/entity/monster/EntitySpider" + SPAWNED_WITH, net.minecraft.world.entity.monster.Spider.class);

    /**
     * EntityVillager.getLivingSound / getHurtSound / getDeathSound, last thing: the hook changes the sound name (null: silent). Values: name, villager;
     * returns the name. The modern place is the end of {@code Villager.getAmbientSound/getHurtSound/getDeathSound}.
     */
    public static final Site VILLAGER_SOUND = CoremodSites.site("villager sound", new Class<?>[] {String.class, VILLAGER},
            CoremodSites.withSwapped("net/minecraft/entity/passive/EntityVillager.func_70639_aQ()Ljava/lang/String;#tail",
            "net/minecraft/entity/passive/EntityVillager.func_70621_aR()Ljava/lang/String;#tail",
            "net/minecraft/entity/passive/EntityVillager.func_70673_aS()Ljava/lang/String;#tail")).returns(String.class);

    private static final Class<?> CREEPER = legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityCreeper.class;
    /**
     * EntityCreeper.onUpdate: stands in for {@code playSound("creeper.primed", 1, 0.5)} when the fuse is lit. Values: the creeper, name, volume, pitch, the
     * creeper again (a mixin's handler that uses {@code this}). Places: {@code Creeper.tick} and the tick of mods' own creepers.
     */
    public static final Site CREEPER_PRIMED = CoremodSites.site("creeper fuse sound", new Class<?>[] {CREEPER, String.class, float.class, float.class, CREEPER},
            "net/minecraft/entity/monster/EntityCreeper.func_70071_h_()V#replace:func_85030_a(Ljava/lang/String;FF)V").returns(void.class);

    /** {@link #CREEPER_PRIMED}: whether a hook ran instead of the sound. {@code creeper}: the legacy one, or null. */
    public static boolean creeperPrimed(Object creeper, float volume, float pitch) {
        return creeper != null && CREEPER_PRIMED.listed() && CREEPER_PRIMED.stands(creeper, "creeper.primed", volume, pitch, creeper);
    }

    /** ItemFlintAndSteel.onItemUse: the hook stands in for the "fire.ignite" sound name. Returns the name. Place: the sounds of {@code FlintAndSteelItem.useOn}. */
    public static final Site FLINT_SOUND = CoremodSites.site("flint and steel sound", new Class<?>[0],
            "net/minecraft/item/ItemFlintAndSteel.func_77648_a(Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/world/World;IIIIFFF)Z#const:\"fire.ignite\"")
            .returns(String.class);

    /**
     * World.getEntityPathToXYZ / getPathEntityToEntity, taken over by the hook (the transformer emptied the method and returns the hook's path). The modern
     * game never asks the world for a path; legacy code does, through the shim's {@code World}, which is the place. Values: world, entity, x, y, z,
     * distance, pass open doors, open doors, avoid water, swim (to an entity: world, entity, target, distance, the four flags); returns the path.
     */
    public static final Site PATH_TO_XYZ = CoremodSites.site("legacy path to a block", new Class<?>[] {WORLD, ENTITY, int.class, int.class, int.class, float.class,
                    boolean.class, boolean.class, boolean.class, boolean.class},
            "net/minecraft/world/World.func_72844_a(Lnet/minecraft/entity/Entity;IIIFZZZZ)Lnet/minecraft/pathfinding/PathEntity;#replace:<init>(Lnet/minecraft/world/IBlockAccess;ZZZZ)V")
            .returns(PATH);
    public static final Site PATH_TO_ENTITY = CoremodSites.site("legacy path to an entity", new Class<?>[] {WORLD, ENTITY, ENTITY, float.class,
                    boolean.class, boolean.class, boolean.class, boolean.class},
            "net/minecraft/world/World.func_72865_a(Lnet/minecraft/entity/Entity;Lnet/minecraft/entity/Entity;FZZZZ)Lnet/minecraft/pathfinding/PathEntity;#replace:<init>(Lnet/minecraft/world/IBlockAccess;ZZZZ)V")
            .returns(PATH);

    /**
     * BlockPane.canPaneConnectToBlock, taken over by the hook (pane, other block; returns whether the pane connects). Place: the end of
     * {@code IronBarsBlock.attachsTo}; the hook can only add connections (1.7.10's own answer is a subset of what such hooks return, and Forge joined it
     * with the solid side test the modern method keeps).
     */
    public static final Site PANE_CONNECTS = CoremodSites.site("pane connects to a block", new Class<?>[] {BLOCK, BLOCK},
            "net/minecraft/block/BlockPane.func_150098_a(Lnet/minecraft/block/Block;)Z#const:1").returns(boolean.class);

    /**
     * BlockPane.canPaneConnectTo (Forge's method: the block world, the neighbour's x, y, z and the side from the pane to it), whose whole rule a hook
     * replaced (the value it returns is the method's). Place: every {@code attachsTo} call of 1.21's {@code IronBarsBlock} (placement, the four sides;
     * neighbour updates, the side that changed), where the neighbour and side are known; like {@link #PANE_CONNECTS} it can only add connections
     * (1.21's rule already joins panes to panes and solid sides, which is what 1.7.10's was, so a hook's "no" only repeats it).
     * A coremod that replaced the method is swapped in place on the shim's BlockPane too ({@link CoremodSites#SWAPPED}); 1.21's IronBarsBlock never calls
     * that method, so this place takes the hook under its swapped key as well.
     */
    private static final String PANE_CONNECTS_AT_KEY =
            "net/minecraft/block/BlockPane.canPaneConnectTo(Lnet/minecraft/world/IBlockAccess;IIILnet/minecraftforge/common/util/ForgeDirection;)Z"
                    + "#replace:getOpposite()Lnet/minecraftforge/common/util/ForgeDirection;";
    public static final Site PANE_CONNECTS_AT = CoremodSites.site("pane connects to the neighbour at a side",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class,
                    legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.class},
            PANE_CONNECTS_AT_KEY, CoremodSites.SWAPPED + PANE_CONNECTS_AT_KEY).returns(boolean.class);

    /** {@link #PANE_CONNECTS_AT}: whether a hook joins the pane to its neighbour at {@code neighbour}, which lies on {@code side} of it. */
    public static boolean paneConnectsAt(net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos neighbour, net.minecraft.core.Direction side) {
        if (!PANE_CONNECTS_AT.active() || level == null || side.getAxis().isVertical()) return false;
        Object world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        if (world == null) return false;
        Object[] answer = PANE_CONNECTS_AT.answer(world, neighbour.getX(), neighbour.getY(), neighbour.getZ(),
                legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.getOrientation(side.get3DDataValue()));
        return answer != null && Boolean.TRUE.equals(answer[0]);
    }

    /**
     * PotionAttackDamage.func_111183_a (the attack damage amount of Strength and Weakness at an amplifier), taken over by the hook. Place: the attack
     * damage template of 1.21's Strength and Weakness, which gets the hook as its amount curve and the operation of the potion's 1.7.10 modifier
     * (Strength multiplies the total, Weakness adds). Values: the legacy potion, amplifier, its 1.7.10 modifier; returns the amount.
     */
    public static final Site ATTACK_DAMAGE_AMOUNT = CoremodSites.site("strength and weakness attack damage amount",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.potion.Potion.class, int.class,
                    legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier.class},
            "net/minecraft/potion/PotionAttackDamage.func_111183_a(ILnet/minecraft/entity/ai/attributes/AttributeModifier;)D#const:1").returns(double.class);

    /**
     * EntityList's static initialiser, last thing: the hook adds to the entity tables (eggs for vanilla mobs, name mappings). Run once when every mod
     * is constructed (the tables are the shim's, filled at its own class initialisation); an egg put there for a vanilla mob 1.21 has no egg for
     * becomes one ({@code EntityList.mcc$egg}). Value: none (a static initialiser has no instance).
     */
    public static final Site ENTITY_TABLES = CoremodSites.site("entity tables set up",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.entity.EntityList.class}, "net/minecraft/entity/EntityList.<clinit>()V#tail");

    private static boolean entityTablesDone;
    private static boolean damageCurvesDone;

    /** After the mods' postInit, registries still open: the places that change what 1.21 registered. Each runs once, both sides. */
    public static synchronized void afterPostInit() {
        if (!entityTablesDone && ENTITY_TABLES.listed() && ENTITY_TABLES.active()) {
            entityTablesDone = true;
            ENTITY_TABLES.fire((Object) null);
        }
        damageCurves();
    }

    /** Strength and Weakness get the hook's amounts (also asked at server start: the hooks may not have been callable after postInit). */
    public static synchronized void damageCurves() {
        if (!damageCurvesDone && ATTACK_DAMAGE_AMOUNT.listed() && ATTACK_DAMAGE_AMOUNT.active()) {
            damageCurvesDone = true;
            damageCurve(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST, legacyconnector.v1_7_10.net.minecraft.potion.Potion.damageBoost);
            damageCurve(net.minecraft.world.effect.MobEffects.WEAKNESS, legacyconnector.v1_7_10.net.minecraft.potion.Potion.weakness);
        }
    }

    private static void damageCurve(net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect, legacyconnector.v1_7_10.net.minecraft.potion.Potion potion) {
        var attackDamage = net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE;
        legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier legacy = null;
        for (var m : potion.func_111186_k().values()) legacy = m;
        net.minecraft.resources.ResourceLocation[] id = new net.minecraft.resources.ResourceLocation[1];
        effect.value().createModifiers(0, (attribute, modifier) -> {
            if (attribute.value() == attackDamage.value()) id[0] = modifier.id();
        });
        if (legacy == null || id[0] == null) return;
        var operation = switch (legacy.getOperation()) {
            case 1 -> net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
            case 2 -> net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
            default -> net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE;
        };
        var modifier = legacy;
        effect.value().addAttributeModifier(attackDamage, id[0], operation, amplifier -> {
            Object[] a = ATTACK_DAMAGE_AMOUNT.answer(potion, amplifier, modifier);
            return a != null && a[0] instanceof Number n ? n.doubleValue() : potion.func_111183_a(amplifier, modifier);
        });
    }

    /** Initialises the class (the start report counts these places). */
    public static void touch() {}

    static void register(net.neoforged.bus.api.IEventBus gameBus) {
        boolean any = false;
        for (ForClass f : ATTRIBUTES) any |= f.site().listed();
        if (any) gameBus.addListener(CoremodSitesMobs::attributesSetUp);
    }

    private static void attributesSetUp(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent e) {
        if (!e.loadedFromDisk() && e.getLevel() instanceof ServerLevel) joined(e.getEntity());
    }

    /** A new entity in a server level: the attribute hooks that are active for its class. */
    static void joined(net.minecraft.world.entity.Entity entity) {
        if (!(entity instanceof Mob mob)) return;
        Object legacy = null;
        for (ForClass f : ATTRIBUTES) {
            if (!f.modern().isInstance(mob) || !f.site().active()) continue;
            if (legacy == null && (legacy = EntityBridge.wrap(mob)) == null) return;
            f.site().fire(legacy);
        }
    }

    /** The end of {@code finalizeSpawn} of the mixin's class: the spawn hooks of that 1.7.10 class. */
    public static void spawned(ForClass at, Mob mob, net.minecraft.world.level.ServerLevelAccessor level) {
        if (!at.site().active() || !at.modern().isInstance(mob) || !(level instanceof ServerLevel)) return;
        Object legacy = EntityBridge.wrap(mob);
        if (legacy != null) at.site().fire(legacy, null);
    }

    /** {@link #VILLAGER_SOUND}: the sound the villager makes after the hooks, or {@code sound} itself when they leave it. */
    public static SoundEvent villagerSound(net.minecraft.world.entity.npc.Villager villager, SoundEvent sound) {
        if (sound == null || !VILLAGER_SOUND.active()) return sound;
        String name = sound == SoundEvents.VILLAGER_TRADE ? "mob.villager.haggle" : sound == SoundEvents.VILLAGER_AMBIENT ? "mob.villager.idle"
                : sound == SoundEvents.VILLAGER_HURT ? "mob.villager.hit" : sound == SoundEvents.VILLAGER_DEATH ? "mob.villager.death" : null;
        if (name == null) return sound; // a sound 1.7.10 villagers did not make (the "no" of a declined trade)
        Object legacy = EntityBridge.wrap(villager);
        if (legacy == null) return sound;
        Object[] answer = VILLAGER_SOUND.answer(name, legacy); // answer, not modify: a hook's null means "silent", which modify would skip
        if (answer == null) return sound;
        if (answer[0] == null) return null;
        return name.equals(answer[0]) ? sound : soundOr((String) answer[0], sound);
    }

    /** {@link #FLINT_SOUND}: the sound of lighting a fire. */
    public static SoundEvent flintSound(SoundEvent sound) {
        if (!FLINT_SOUND.active()) return sound;
        Object result = FLINT_SOUND.modify(0, "fire.ignite");
        return result instanceof String name && !"fire.ignite".equals(name) ? soundOr(name, sound) : sound;
    }

    private static SoundEvent soundOr(String legacyName, SoundEvent fallback) {
        SoundEvent s = SoundBridge.soundOrSilence(legacyName);
        // an unknown vanilla-style name falls back to a guessed id that no sound has: keep the game's sound then
        return s != null && (BuiltInRegistries.SOUND_EVENT.containsKey(s.getLocation()) || !"minecraft".equals(s.getLocation().getNamespace())) ? s : fallback;
    }

    /** {@link #PATH_TO_XYZ}: the hooks' path, or null when none answered (the shim then finds its own). Holds the answer in an array (null: "no path"). */
    public static Object[] pathToXYZ(Object world, Object entity, int x, int y, int z, float distance, boolean passOpenDoors, boolean openDoors,
            boolean avoidWater, boolean swim) {
        return PATH_TO_XYZ.active() ? PATH_TO_XYZ.answer(world, entity, x, y, z, distance, passOpenDoors, openDoors, avoidWater, swim) : null;
    }

    /** {@link #PATH_TO_ENTITY}, as {@link #pathToXYZ}. */
    public static Object[] pathToEntity(Object world, Object entity, Object target, float distance, boolean passOpenDoors, boolean openDoors,
            boolean avoidWater, boolean swim) {
        return PATH_TO_ENTITY.active() ? PATH_TO_ENTITY.answer(world, entity, target, distance, passOpenDoors, openDoors, avoidWater, swim) : null;
    }

    /** {@link #PANE_CONNECTS}: whether a hook joins the pane to the block next to it. */
    public static boolean paneConnects(net.minecraft.world.level.block.state.BlockState pane, net.minecraft.world.level.block.state.BlockState other) {
        if (!PANE_CONNECTS.active()) return false;
        Object a = BlockBridge.legacyBlock(pane), b = BlockBridge.legacyBlock(other);
        if (a == null || b == null) return false;
        Object[] answer = PANE_CONNECTS.answer(a, b);
        return answer != null && Boolean.TRUE.equals(answer[0]);
    }
}
