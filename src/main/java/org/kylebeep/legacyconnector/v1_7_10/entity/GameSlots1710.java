package org.kylebeep.legacyconnector.v1_7_10.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityAgeable;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityMinecartCommandBlock;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityWither;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityBoat;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFireworkRocket;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItemFrame;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecartFurnace;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityBlaze;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityCreeper;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityEnderman;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityGhast;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityIronGolem;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySkeleton;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySlime;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySpider;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityWitch;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityBat;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityHorse;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityOcelot;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityPig;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntitySheep;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityTameable;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityVillager;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityWolf;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityWitherSkull;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Ocelot;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.horse.AbstractChestedHorse;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.WitherSkull;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.MinecartCommandBlock;
import net.minecraft.world.entity.vehicle.MinecartFurnace;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.Items;
import org.kylebeep.legacyconnector.core.EntityKinds;
import org.kylebeep.legacyconnector.core.entity.ArmourByNumber;
import org.kylebeep.legacyconnector.core.entity.GameData;
import org.kylebeep.legacyconnector.core.itemdata.PlainItemData;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VillagerBridge;

/**
 * The data watcher slots 1.7.10's own entity classes register in {@code entityInit}, each with what holds the same in the game's entity today. Ids, types and
 * first values are those of the original classes, and so is what a value means (their getters: a zombie is a child at 1, a creeper lit at anything but 0).
 * The slots every entity or mob has (0 flags, 1 air, 6 health, 10 and 11 the name) are {@code DataWatcher}'s own.
 */
public final class GameSlots1710 {
    /** What the game's entity says, as a value of the slot's type. */
    interface Read<V, M> {
        Object of(V view, M modern);
    }

    interface Write<V, M> {
        void of(V view, M modern, Object value);
    }

    /**
     * @param view   1.7.10's class that registered the slot
     * @param start  its first value; null for a stack
     * @param holds  whether the game's entity holds it; for one that does not the watcher keeps what is written
     * @param known  the bits the game knows of a slot of flags, 0 when the value is one thing
     * @param hosts  whether a mod's own entity has the value in the game's too
     * @param fleeting whether 1.7.10 overwrote the slot every tick, so that a written value is not worth keeping
     */
    public record Row(Class<? extends Entity> view, int id, Object start, java.util.function.Predicate<net.minecraft.world.entity.Entity> holds, int known,
            boolean hosts, boolean fleeting, Read<Entity, net.minecraft.world.entity.Entity> read, Write<Entity, net.minecraft.world.entity.Entity> write) {
        public int type() {
            return start == null ? 5 : start instanceof Byte ? 0 : start instanceof Integer ? 2 : start instanceof Float ? 3 : 4;
        }
    }

    private GameSlots1710() {}

    /** The slots of a 1.7.10 entity class; of two classes with the same slot the nearer one counts. */
    public static List<Row> of(Class<?> view) {
        return BY_CLASS.get(view);
    }

    private static final ClassValue<List<Row>> BY_CLASS = new ClassValue<>() {
        @Override
        protected List<Row> computeValue(Class<?> view) {
            var found = new TreeMap<Integer, Row>();
            for (Row row : Table.ROWS) if (row.view().isAssignableFrom(view)) found.put(row.id(), row);
            return List.copyOf(found.values());
        }
    };

    static List<Row> all() {
        return Table.ROWS;
    }

    static Object number(int type, Number value) {
        return switch (type) {
            case 0 -> (Object) value.byteValue();
            case 2 -> value.intValue();
            default -> value.floatValue();
        };
    }

    /** Whether a tame animal sits: its order, which only the server has, or the pose the clients see. */
    public static boolean sits(TamableAnimal animal) {
        return animal.isOrderedToSit() || animal.level() != null && animal.level().isClientSide() && animal.isInSittingPose();
    }

    /** General classes before the special ones. */
    private static final class Table {
        private static final List<Row> TABLE = new ArrayList<>();
        static final List<Row> ROWS = rows();

        @SuppressWarnings("unchecked")
        private static <V extends Entity, M extends net.minecraft.world.entity.Entity> void add(Class<V> view, int id, Object start, Class<M> modern, int known,
                boolean hosts, boolean fleeting, Read<V, M> read, Write<V, M> write) {
            TABLE.add(new Row(view, id, start, modern::isInstance, known, hosts, fleeting, (Read<Entity, net.minecraft.world.entity.Entity>) read,
                    (Write<Entity, net.minecraft.world.entity.Entity>) write));
        }

        private static <V extends Entity, M extends net.minecraft.world.entity.Entity> void value(Class<V> view, int id, Object start, Class<M> modern,
                Read<V, M> read, Write<V, M> write) {
            add(view, id, start, modern, 0, false, false, read, write);
        }

        private static <V extends Entity, M extends net.minecraft.world.entity.Entity> void flags(Class<V> view, int id, Object start, Class<M> modern, int known,
                Read<V, M> read, Write<V, M> write) {
            add(view, id, start, modern, known, false, false, read, write);
        }

        /** Flags the game still keeps in the same bits of a byte. */
        private static <M extends net.minecraft.world.entity.Entity> void sameBits(Class<? extends Entity> view, int id, Class<M> modern, int known, String name) {
            var data = new GameData<Byte>(modern, name);
            flags(view, id, (byte) 0, modern, known, (v, m) -> data.get(m), (v, m, value) -> data.set(m, (byte) (data.get(m) & ~known | integer(value) & known)));
        }

        /** A value the game still keeps as the same number. */
        private static <M extends net.minecraft.world.entity.Entity> void same(Class<? extends Entity> view, int id, Object start, Class<M> modern, String name) {
            var data = new GameData<Object>(modern, name);
            value(view, id, start, modern, (v, m) -> data.get(m), (v, m, value) -> data.set(m, value));
        }

        /** A byte that is a yes or no today; {@code one}: 1.7.10 asked for the 1, otherwise for anything but 0. */
        private static <M extends net.minecraft.world.entity.Entity> void yes(Class<? extends Entity> view, int id, Class<M> modern, String name, boolean one) {
            var data = new GameData<Boolean>(modern, name);
            value(view, id, (byte) 0, modern, (v, m) -> bit(data.get(m)), (v, m, value) -> data.set(m, one ? integer(value) == 1 : integer(value) != 0));
        }

        private static byte bit(boolean value) {
            return (byte) (value ? 1 : 0);
        }

        private static int integer(Object value) {
            return ((Number) value).intValue();
        }

        private static List<Row> rows() {
            living();
            animals();
            monsters();
            players();
            others();
            return List.copyOf(TABLE);
        }

        private static void living() {
            var particles = new GameData<List<ParticleOptions>>(LivingEntity.class, "DATA_EFFECT_PARTICLES");
            var ambient = new GameData<Boolean>(LivingEntity.class, "DATA_EFFECT_AMBIENCE_ID");
            // the colour of the potion bubbles; written once whenever the effects changed, so a mod's colour stays until then
            add(EntityLivingBase.class, 7, 0, LivingEntity.class, 0, true, false, (v, m) -> {
                Integer effects = effectColour(m);
                return effects != null ? effects : particleColour(particles.get(m));
            }, (v, m, value) -> particles.set(m, integer(value) == 0 ? List.of()
                    : List.of(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xFF000000 | integer(value)))));
            // whether every effect is a beacon's
            add(EntityLivingBase.class, 8, (byte) 0, LivingEntity.class, 0, true, false, (v, m) -> {
                var active = m.getActiveEffects();
                if (active.isEmpty()) return bit(!particles.get(m).isEmpty() && ambient.get(m));
                for (var effect : active) if (!effect.isAmbient()) return (byte) 0;
                return (byte) 1;
            }, (v, m, value) -> ambient.set(m, integer(value) != 0));
            add(EntityLivingBase.class, 9, (byte) 0, LivingEntity.class, 0, true, false, (v, m) -> (byte) m.getArrowCount(), (v, m, value) -> m.setArrowCount(integer(value)));
            value(EntityAgeable.class, 12, 0, AgeableMob.class, (v, m) -> m.getAge(), (v, m, value) -> m.setAge(integer(value)));
        }

        /** The average colour of the active effects, each counted as often as it is strong (PotionHelper.calcPotionLiquidColor); null without any. */
        private static Integer effectColour(LivingEntity living) {
            float r = 0, g = 0, b = 0, total = 0;
            for (var effect : living.getActiveEffects()) {
                int color = effect.getEffect().value().getColor();
                for (int i = 0; i <= effect.getAmplifier(); i++) {
                    r += (color >> 16 & 255) / 255.0F;
                    g += (color >> 8 & 255) / 255.0F;
                    b += (color & 255) / 255.0F;
                    total++;
                }
            }
            return total == 0 ? null : (int) (r / total * 255.0F) << 16 | (int) (g / total * 255.0F) << 8 | (int) (b / total * 255.0F);
        }

        /** Clients know the effects of others by their bubbles only. */
        private static int particleColour(List<ParticleOptions> particles) {
            float r = 0, g = 0, b = 0, total = 0;
            for (var particle : particles) {
                if (!(particle instanceof ColorParticleOption colour)) continue;
                r += colour.getRed();
                g += colour.getGreen();
                b += colour.getBlue();
                total++;
            }
            return total == 0 ? 0 : Math.round(r / total * 255.0F) << 16 | Math.round(g / total * 255.0F) << 8 | Math.round(b / total * 255.0F);
        }

        private static void animals() {
            flags(EntityTameable.class, 16, (byte) 0, TamableAnimal.class, 5, (v, m) -> (byte) tameFlags(m), (v, m, value) -> tame(m, integer(value)));
            value(EntityTameable.class, 17, "", TamableAnimal.class, (v, m) -> text(m.getOwnerUUID()), (v, m, value) -> {
                if (((String) value).isEmpty()) m.setOwnerUUID(null);
                else if (uuid((String) value) != null) m.setOwnerUUID(uuid((String) value));
            });
            flags(EntityWolf.class, 16, (byte) 0, Wolf.class, 7, (v, m) -> (byte) (tameFlags(m) | (m.isAngry() ? 2 : 0)), (v, m, value) -> {
                tame(m, integer(value));
                boolean angry = (integer(value) & 2) != 0;
                if (angry == m.isAngry()) return;
                if (angry) m.startPersistentAngerTimer();
                else m.stopBeingAngry();
            });
            // the health its tail shows: the wolf writes it anew every tick
            add(EntityWolf.class, 18, 0.0F, Wolf.class, 0, false, true, (v, m) -> m.getHealth(), (v, m, value) -> {});
            yes(EntityWolf.class, 19, Wolf.class, "DATA_INTERESTED_ID", true);
            var collar = new GameData<Integer>(Wolf.class, "DATA_COLLAR_COLOR");
            flags(EntityWolf.class, 20, (byte) 14, Wolf.class, 15, (v, m) -> collar.get(m).byteValue(), (v, m, value) -> collar.set(m, integer(value) & 15));
            // two animals today, the wild one and the cat
            TABLE.add(new Row(EntityOcelot.class, 18, (byte) 0, m -> m instanceof Cat || m instanceof Ocelot, 0, false, false,
                    (v, m) -> (byte) ((EntityOcelot) v).getTameSkin(), (v, m, value) -> ((EntityOcelot) v).setTameSkin(integer(value))));
            sameBits(EntityBat.class, 16, Bat.class, 1, "DATA_ID_FLAGS");
            sameBits(EntitySheep.class, 16, Sheep.class, 31, "DATA_WOOL_ID");
            var saddle = new GameData<Boolean>(Pig.class, "DATA_SADDLE_ID");
            flags(EntityPig.class, 16, (byte) 0, Pig.class, 1, (v, m) -> bit(saddle.get(m)), (v, m, value) -> saddle.set(m, (integer(value) & 1) != 0));
            horses();
            value(EntityVillager.class, 16, 0, Villager.class, (v, m) -> VillagerBridge.idOf(m.getVillagerData().getProfession()), (v, m, value) -> EntityVillager.mcc$employ(m, integer(value)));
        }

        private static int tameFlags(TamableAnimal animal) {
            return (animal.isTame() ? 4 : 0) | (sits(animal) ? 1 : 0);
        }

        /** The flags alone: what taming does beside them (a wolf's health) is setTamed's. */
        private static void tame(TamableAnimal animal, int flags) {
            int changed = tameFlags(animal) ^ flags;
            if ((changed & 4) != 0) animal.setTame((flags & 4) != 0, false);
            if ((changed & 1) == 0) return;
            animal.setOrderedToSit((flags & 1) != 0);
            animal.setInSittingPose((flags & 1) != 0);
        }

        private static String text(UUID owner) {
            return owner == null ? "" : owner.toString();
        }

        private static UUID uuid(String text) {
            try {
                return UUID.fromString(text);
            } catch (IllegalArgumentException e) {
                return null; // worlds before 1.7.6 had names
            }
        }

        private static void horses() {
            var flags = new GameData<Byte>(AbstractHorse.class, "DATA_ID_FLAGS");
            // 1.7.10: 2 tame, 4 saddled, 8 with a chest, 16 bred, 32 eating, 64 rearing, 128 mouth open; the game has the last four one bit lower
            flags(EntityHorse.class, 16, 0, AbstractHorse.class, 254, (v, m) -> flags.get(m) & 6 | (flags.get(m) & 120) << 1
                    | (m instanceof AbstractChestedHorse c && c.hasChest() ? 8 : 0), (v, m, value) -> {
                int all = integer(value);
                flags.set(m, (byte) (flags.get(m) & ~126 | all & 6 | (all & 240) >> 1));
                if (m instanceof AbstractChestedHorse c && c.hasChest() != ((all & 8) != 0)) v.setChested((all & 8) != 0);
            });
            value(EntityHorse.class, 19, (byte) 0, AbstractHorse.class, (v, m) -> (byte) EntityHorse.mcc$typeOf(m), (v, m, value) -> v.mcc$become(m, integer(value)));
            same(EntityHorse.class, 20, 0, Horse.class, "DATA_ID_TYPE_VARIANT");
            value(EntityHorse.class, 21, "", AbstractHorse.class, (v, m) -> text(m.getOwnerUUID()), (v, m, value) -> {
                if (((String) value).isEmpty()) m.setOwnerUUID(null);
                else if (uuid((String) value) != null) m.setOwnerUUID(uuid((String) value));
            });
            value(EntityHorse.class, 22, 0, AbstractHorse.class, (v, m) -> armour(m), (v, m, value) -> {
                // the number beside the item in its chest: over an item it wears the number stays in the watcher
                if (m instanceof Horse horse) ArmourByNumber.horse(horse, integer(value));
            });
        }

        private static int armour(AbstractHorse horse) {
            var armour = horse.getBodyArmorItem().getItem();
            return armour == Items.IRON_HORSE_ARMOR ? 1 : armour == Items.GOLDEN_HORSE_ARMOR ? 2 : armour == Items.DIAMOND_HORSE_ARMOR ? 3 : 0;
        }

        private static void monsters() {
            sameBits(EntityBlaze.class, 16, Blaze.class, 1, "DATA_FLAGS_ID");
            sameBits(EntitySpider.class, 16, Spider.class, 1, "DATA_FLAGS_ID");
            sameBits(EntityIronGolem.class, 16, IronGolem.class, 1, "DATA_FLAGS_ID");
            yes(EntityGhast.class, 16, Ghast.class, "DATA_IS_CHARGING", false);
            yes(EntityWitch.class, 21, Witch.class, "DATA_USING_ITEM", true);
            var swell = new GameData<Integer>(Creeper.class, "DATA_SWELL_DIR");
            value(EntityCreeper.class, 16, (byte) -1, Creeper.class, (v, m) -> swell.get(m).byteValue(), (v, m, value) -> swell.set(m, integer(value)));
            yes(EntityCreeper.class, 17, Creeper.class, "DATA_IS_POWERED", true);
            yes(EntityCreeper.class, 18, Creeper.class, "DATA_IS_IGNITED", false);
            value(EntityEnderman.class, 16, (byte) 0, EnderMan.class, (v, m) -> (byte) carriedId(m), (v, m, value) -> {
                if (carriedId(m) == (integer(value) & 255)) return;
                var block = Block.getBlockById(integer(value) & 255);
                m.setCarriedBlock(block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.air ? null
                        : BlockBridge.toModern(block, v.mcc$dataWatcher().getWatchableObjectByte(17) & 255));
            });
            value(EntityEnderman.class, 17, (byte) 0, EnderMan.class, (v, m) -> (byte) carriedMeta(m), (v, m, value) -> {
                if (m.getCarriedBlock() != null && carriedMeta(m) != (integer(value) & 255))
                    m.setCarriedBlock(BlockBridge.toModern(BlockBridge.legacyBlock(m.getCarriedBlock()), integer(value) & 255));
            });
            yes(EntityEnderman.class, 18, EnderMan.class, "DATA_CREEPY", false);
            var size = new GameData<Integer>(Slime.class, "ID_SIZE");
            // its size is also what it hits with; health and experience are setSlimeSize's
            value(EntitySlime.class, 16, (byte) 1, Slime.class, (v, m) -> size.get(m).byteValue(), (v, m, value) -> {
                size.set(m, Math.max(0, integer(value)));
                var damage = m.getAttribute(Attributes.ATTACK_DAMAGE);
                if (damage != null) damage.setBaseValue(integer(value));
            });
            value(EntitySkeleton.class, 13, (byte) 0, AbstractSkeleton.class, (v, m) -> bit(EntityKinds.typeOf(m) == EntityType.WITHER_SKELETON), (v, m, value) -> {
                boolean wither = integer(value) == 1;
                if (wither != (EntityKinds.typeOf(m) == EntityType.WITHER_SKELETON))
                    EntityKinds.become(m, wither ? EntityType.WITHER_SKELETON : EntityType.SKELETON, e -> EntityBridge.bind(v, e));
            });
            yes(EntityZombie.class, 12, Zombie.class, "DATA_BABY_ID", true);
            value(EntityZombie.class, 13, (byte) 0, Zombie.class, (v, m) -> bit(EntityKinds.typeOf(m) == EntityType.ZOMBIE_VILLAGER), (v, m, value) -> {
                boolean villager = integer(value) == 1;
                if (villager != (EntityKinds.typeOf(m) == EntityType.ZOMBIE_VILLAGER))
                    EntityKinds.become(m, villager ? EntityType.ZOMBIE_VILLAGER : EntityType.ZOMBIE, e -> EntityBridge.bind(v, e));
            });
            yes(EntityZombie.class, 14, ZombieVillager.class, "DATA_CONVERTING_ID", true);
            for (int head = 0; head < 3; head++) {
                int which = head;
                value(EntityWither.class, 17 + head, 0, WitherBoss.class, (v, m) -> m.getAlternativeTarget(which), (v, m, value) -> m.setAlternativeTarget(which, integer(value)));
            }
            value(EntityWither.class, 20, 0, WitherBoss.class, (v, m) -> m.getInvulnerableTicks(), (v, m, value) -> m.setInvulnerableTicks(integer(value)));
        }

        private static int carriedId(EnderMan enderman) {
            var state = enderman.getCarriedBlock();
            return state == null ? 0 : Block.getIdFromBlock(BlockBridge.legacyBlock(state)) & 255;
        }

        private static int carriedMeta(EnderMan enderman) {
            var state = enderman.getCarriedBlock();
            return state == null ? 0 : BlockBridge.legacyMeta(state) & 255;
        }

        private static void players() {
            var parts = new GameData<Byte>(Player.class, "DATA_PLAYER_MODE_CUSTOMISATION");
            int cape = PlayerModelPart.CAPE.getMask();
            // 1.7.10 kept which parts are hidden, and knew the cape (bit 1) only
            flags(EntityPlayer.class, 16, (byte) 0, Player.class, 2, (v, m) -> (byte) ((parts.get(m) & cape) == 0 ? 2 : 0),
                    (v, m, value) -> parts.set(m, (byte) ((integer(value) & 2) == 0 ? parts.get(m) | cape : parts.get(m) & ~cape)));
            value(EntityPlayer.class, 17, 0.0F, Player.class, (v, m) -> m.getAbsorptionAmount(),
                    (v, m, value) -> org.kylebeep.legacyconnector.core.LegacyAbsorption.set(m, (Float) value));
            value(EntityPlayer.class, 18, 0, Player.class, (v, m) -> m.getScore(), (v, m, value) -> m.setScore(integer(value)));
        }

        private static void others() {
            for (var vehicle : List.of(EntityBoat.class, EntityMinecart.class)) {
                same(vehicle, 17, 0, VehicleEntity.class, "DATA_ID_HURT");
                same(vehicle, 18, 1, VehicleEntity.class, "DATA_ID_HURTDIR");
                same(vehicle, 19, 0.0F, VehicleEntity.class, "DATA_ID_DAMAGE");
            }
            var shown = new GameData<Integer>(AbstractMinecart.class, "DATA_ID_DISPLAY_BLOCK");
            value(EntityMinecart.class, 20, 0, AbstractMinecart.class, (v, m) -> tile(shown.get(m)), (v, m, value) -> {
                if (tile(shown.get(m)) != integer(value)) shown.set(m,
                        net.minecraft.world.level.block.Block.getId(BlockBridge.toModern(Block.getBlockById(integer(value) & 0xFFFF), integer(value) >> 16)));
            });
            same(EntityMinecart.class, 21, 6, AbstractMinecart.class, "DATA_ID_DISPLAY_OFFSET");
            yes(EntityMinecart.class, 22, AbstractMinecart.class, "DATA_ID_CUSTOM_DISPLAY", true);
            var fuel = new GameData<Boolean>(MinecartFurnace.class, "DATA_ID_FUEL");
            flags(EntityMinecartFurnace.class, 16, (byte) 0, MinecartFurnace.class, 1, (v, m) -> bit(fuel.get(m)), (v, m, value) -> fuel.set(m, (integer(value) & 1) != 0));
            same(EntityMinecartCommandBlock.class, 23, "", MinecartCommandBlock.class, "DATA_ID_COMMAND_NAME");
            var output = new GameData<Component>(MinecartCommandBlock.class, "DATA_ID_LAST_OUTPUT");
            value(EntityMinecartCommandBlock.class, 24, "", MinecartCommandBlock.class, (v, m) -> Component.Serializer.toJson(output.get(m), m.registryAccess()),
                    (v, m, value) -> {
                        try {
                            var said = Component.Serializer.fromJson((String) value, m.registryAccess());
                            if (said != null) output.set(m, said);
                        } catch (RuntimeException e) {
                            // no answer of a command: the last one stays, as in 1.7.10
                        }
                    });
            value(EntityItemFrame.class, 2, null, ItemFrame.class, (v, m) -> m.getItem().isEmpty() ? null : ItemStack.mcc$wrap(m.getItem()),
                    (v, m, value) -> m.setItem(ItemStack.mcc$toModern((ItemStack) value), false));
            var turned = new GameData<Integer>(ItemFrame.class, "DATA_ROTATION");
            value(EntityItemFrame.class, 3, (byte) 0, ItemFrame.class, (v, m) -> (byte) (turned.get(m) / 2), (v, m, value) -> {
                if (turned.get(m) / 2 != integer(value)) turned.set(m, (integer(value) & 3) * 2);
            });
            // its health, which no class of the game reads there
            TABLE.add(new Row(EntityEnderCrystal.class, 8, 5, m -> false, 0, false, false, (v, m) -> 5, (v, m, value) -> {}));
            var rocket = new GameData<net.minecraft.world.item.ItemStack>(FireworkRocketEntity.class, "DATA_ID_FIREWORKS_ITEM");
            value(EntityFireworkRocket.class, 8, null, FireworkRocketEntity.class, (v, m) -> m.getItem().isEmpty() ? null : ItemStack.mcc$wrap(m.getItem()), (v, m, value) -> {
                var stack = ItemStack.mcc$toModern((ItemStack) value);
                if (!stack.isEmpty() && net.minecraft.world.item.ItemStack.isSameItemSameComponents(stack, m.getItem())) {
                    rocket.set(m, stack.copy()); // its own, with all it says
                    return;
                }
                var tag = value == null ? null : ((ItemStack) value).getTagCompound();
                rocket.set(m, PlainItemData.rocketOf(tag == null ? null : tag.mcc$modern()));
            });
            sameBits(EntityArrow.class, 16, AbstractArrow.class, 1, "ID_FLAGS");
            yes(EntityWitherSkull.class, 10, WitherSkull.class, "DATA_DANGEROUS", true);
        }

        private static int tile(int stateId) {
            var state = net.minecraft.world.level.block.Block.stateById(stateId);
            return Block.getIdFromBlock(BlockBridge.legacyBlock(state)) & 0xFFFF | BlockBridge.legacyMeta(state) << 16;
        }
    }
}
