package org.kylebeep.legacyconnector.mixinplugin.late;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.UnreadHosted;

/** Reads saved structure pieces and entities whose classes fail, of the hosted mod "oldmod" and of another one, through the game's own code. */
public final class UnreadHosted1201Run {
    private UnreadHosted1201Run() {}

    public static void main(String[] args) throws Exception {
        GameForTests.entities();
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.start();
        ((MappedRegistry<?>) BuiltInRegistries.STRUCTURE_PIECE).unfreeze();
        ((MappedRegistry<?>) BuiltInRegistries.ENTITY_TYPE).unfreeze();
        for (String mod : new String[] {"oldmod", "newmod"}) {
            // each names its mod: the registry takes one object once
            StructurePieceType throwing = (context, tag) -> {
                throw new IllegalStateException(mod + " cannot read");
            };
            StructurePieceType unlinked = (context, tag) -> {
                throw new NoSuchMethodError(mod + " gone");
            };
            Registry.register(BuiltInRegistries.STRUCTURE_PIECE, id(mod, "throwing"), throwing);
            Registry.register(BuiltInRegistries.STRUCTURE_PIECE, id(mod, "unlinked"), unlinked);
            EntityType.EntityFactory<Entity> factory = (type, level) -> {
                throw new NoSuchMethodError("gone");
            };
            Registry.register(BuiltInRegistries.ENTITY_TYPE, id(mod, "unlinked"), EntityType.Builder.of(factory, MobCategory.MISC).build("unlinked"));
        }
        for (String name : new String[] {"oldmod:throwing", "oldmod:unlinked", "newmod:throwing", "newmod:unlinked"}) {
            ListTag saved = new ListTag();
            saved.add(piece(name));
            try {
                System.out.println("piece " + name + " " + PiecesContainer.load(saved.copy(), null).save(null).equals(saved));
            } catch (Throwable e) {
                System.out.println("piece " + name + " " + e.getClass().getSimpleName());
            }
        }
        var level = BlocksLevel.of(Map.of());
        for (String name : new String[] {"oldmod:unlinked", "newmod:unlinked"}) {
            try {
                System.out.println("entity " + name + " " + EntityType.loadEntitiesRecursive(List.of(entity(name), entity("minecraft:marker")), level)
                        .map(e -> e.getPersistentData().getCompound(UnreadHosted.ENTITY_KEY).getInt("cargo") + "@" + e.blockPosition().getX()).collect(Collectors.joining(",")));
            } catch (Throwable e) {
                System.out.println("entity " + name + " " + e.getClass().getSimpleName());
            }
            int[] added = new int[1];
            CompoundTag ridden = entity(name);
            try {
                Entity vehicle = UnreadHosted.vehicle(ridden, () -> EntityType.loadEntityRecursive(ridden, level, e -> {
                    added[0]++;
                    return e;
                }));
                System.out.println("vehicle " + name + " " + vehicle + " added=" + added[0]);
            } catch (Throwable e) {
                System.out.println("vehicle " + name + " " + e.getClass().getSimpleName());
            }
        }
        System.exit(0);
    }

    private static ResourceLocation id(String mod, String path) {
        return ResourceLocation.fromNamespaceAndPath(mod, path);
    }

    private static CompoundTag piece(String id) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        tag.put("BB", new IntArrayTag(new int[] {0, 60, 0, 9, 69, 9}));
        tag.putInt("O", 2);
        tag.putInt("GD", 3);
        tag.putString("Room", "library");
        return tag;
    }

    private static CompoundTag entity(String id) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        ListTag pos = new ListTag();
        for (double at : new double[] {4.5, 64, 4.5}) pos.add(net.minecraft.nbt.DoubleTag.valueOf(at));
        tag.put("Pos", pos);
        tag.putInt("cargo", 8);
        return tag;
    }
}
