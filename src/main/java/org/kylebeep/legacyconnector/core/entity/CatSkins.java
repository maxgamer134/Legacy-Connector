package org.kylebeep.legacyconnector.core.entity;

import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.CatVariant;
import net.minecraft.world.entity.animal.Ocelot;
import org.kylebeep.legacyconnector.core.EntityKinds;

/**
 * The skin number of the old ocelot (0 wild, 1 black, 2 red, 3 siamese). The wild ocelot and the cat are two animals today: one with a cat's skin is the cat, as
 * the old game drew it. A number the animal's look does not tell stays in its saved data, as long as the look is the one it had then.
 */
public final class CatSkins {
    private static final String SKIN = "legacyconnector:tame_skin", SKIN_LOOK = "legacyconnector:tame_skin_look";

    private CatSkins() {}

    /** Whether this is one of the game's two animals. */
    public static boolean is(Entity animal) {
        return animal instanceof Cat || animal instanceof Ocelot;
    }

    public static int of(Entity animal) {
        var kept = animal.getPersistentData();
        if (kept.contains(SKIN) && kept.getString(SKIN_LOOK).equals(look(animal))) return kept.getInt(SKIN);
        return switch (look(animal)) {
            case "" -> 0;
            case "minecraft:red" -> 2;
            case "minecraft:siamese" -> 3;
            default -> 1;
        };
    }

    /** The id of a cat's variant, empty for an ocelot. */
    private static String look(Entity animal) {
        return animal instanceof Cat cat ? cat.getVariant().getRegisteredName() : "";
    }

    /** Dresses the animal without making it the other one. */
    public static void wear(Entity animal, int skin) {
        if (animal instanceof Cat cat) {
            var variant = switch (skin) {
                case 1 -> CatVariant.BLACK;
                case 2 -> CatVariant.RED;
                case 3 -> CatVariant.SIAMESE;
                default -> null;
            };
            if (variant != null) cat.setVariant(BuiltInRegistries.CAT_VARIANT.getHolderOrThrow(variant));
        }
        var kept = animal.getPersistentData();
        kept.putInt(SKIN, skin);
        kept.putString(SKIN_LOOK, look(animal));
    }

    /** The same, and an ocelot with a cat's skin becomes the cat, a cat nobody owns with the wild one the ocelot; {@code bind} gets the new animal. */
    public static void set(Entity animal, int skin, Consumer<Entity> bind) {
        wear(animal, skin);
        EntityType<? extends net.minecraft.world.entity.Mob> other = animal instanceof Ocelot && skin != 0 ? EntityType.CAT
                : animal instanceof Cat cat && skin == 0 && !cat.isTame() ? EntityType.OCELOT : null;
        if (other == null) return;
        EntityKinds.become(animal, other, e -> {
            bind.accept(e);
            wear(e, skin);
        });
    }
}
