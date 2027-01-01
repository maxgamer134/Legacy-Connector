package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.AbstractMap;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Packs1165;
import org.kylebeep.legacyconnector.v1_19_2.migrate.PackConstructor1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Packs1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.RepositorySource1192;

/**
 * Forward stage A0 (1.15.2), pack finders: 1.15's {@code RepositorySource.loadPacks(map, constructor)} put its packs into a map by name, 1.16 hands them to
 * a consumer; packs had no {@link PackSource}. {@code UnopenedPack} and the client's {@code UnopenedResourcePack} are both 1.16's {@code Pack}.
 */
public final class Packs1152 {
    private Packs1152() {}

    /** Bridge argument: a map whose {@code put} hands the pack to 1.16's consumer. */
    public static Map<String, Pack> map(Consumer<Pack> consumer) {
        return new AbstractMap<>() {
            private final Map<String, Pack> packs = new LinkedHashMap<>();

            @Override
            public Pack put(String name, Pack pack) {
                Pack before = packs.put(name, pack);
                if (pack != null) consumer.accept(pack);
                return before;
            }

            @Override
            public Set<Entry<String, Pack>> entrySet() {
                return Collections.unmodifiableSet(packs.entrySet());
            }
        };
    }

    /** {@code resourceManager.listPacks()} (1.16) of a mod's own resource manager, which has none to name. */
    public static java.util.stream.Stream<PackResources> listPacks(Object self) {
        return java.util.stream.Stream.empty();
    }

    /** {@code repositorySource.loadPacks(map, constructor)} called by a mod on another source. */
    public static void loadPacks(RepositorySource1192 source, Map<String, Pack> packs, PackConstructor1192 constructor) {
        source.loadPacks(pack -> packs.put(pack.getId(), pack), constructor);
    }

    /** {@code new PackRepository(constructor)}: 1.13.2 to 1.15.2 made an empty list, its sources were added one by one (1.16 takes them here). */
    public static net.minecraft.server.packs.repository.PackRepository newPackRepository(PackConstructor1192 constructor) {
        return new org.kylebeep.legacyconnector.v1_19_2.migrate.OwnPackRepository1192(constructor);
    }

    // ------------------------------------------------------------------ making packs: 1.16 added the source (a plain name in the list)

    public static Pack create(String id, boolean required, Supplier<PackResources> resources, PackConstructor1192 constructor, Pack.Position position) {
        return Packs1192.create(id, required, resources, constructor, position, PackSource.DEFAULT);
    }

    public static Pack newPack(String id, boolean required, Supplier<PackResources> resources, PackResources pack, PackMetadataSection metadata,
            Pack.Position position) {
        return Packs1165.newPack(id, required, resources, pack, metadata, position, PackSource.DEFAULT);
    }

    /** {@code constructor.create(id, required, resources, pack, metadata, position)} of the constructor a pack finder is handed. */
    public static Pack create(PackConstructor1192 constructor, String id, boolean required, Supplier<PackResources> resources, PackResources pack,
            PackMetadataSection metadata, Pack.Position position) {
        return Packs1165.create(constructor, id, required, resources, pack, metadata, position, PackSource.DEFAULT);
    }

    public static Pack newPack(String id, boolean required, Supplier<PackResources> resources, net.minecraft.network.chat.Component title,
            net.minecraft.network.chat.Component description, net.minecraft.server.packs.repository.PackCompatibility compatibility, Pack.Position position,
            boolean fixedPosition) {
        return Packs1192.newPack(id, required, resources, title, description, compatibility, position, fixedPosition, PackSource.DEFAULT);
    }

    /** Forge's form with the hidden flag. */
    public static Pack newPack(String id, boolean required, Supplier<PackResources> resources, net.minecraft.network.chat.Component title,
            net.minecraft.network.chat.Component description, net.minecraft.server.packs.repository.PackCompatibility compatibility, Pack.Position position,
            boolean fixedPosition, boolean hidden) {
        return Packs1192.newPack(id, required, resources, title, description, compatibility, position, fixedPosition, PackSource.DEFAULT, hidden);
    }

    /** The client's {@code new UnopenedResourcePack(..., icon)}; the icon (a client class) is not used: the pack list reads the pack's own pack.png. */
    public static Pack newClientPack(String id, boolean required, Supplier<PackResources> resources, net.minecraft.network.chat.Component title,
            net.minecraft.network.chat.Component description, net.minecraft.server.packs.repository.PackCompatibility compatibility, Pack.Position position,
            boolean fixedPosition, Object icon) {
        return newPack(id, required, resources, title, description, compatibility, position, fixedPosition);
    }

    public static Pack newClientPack(String id, boolean required, Supplier<PackResources> resources, net.minecraft.network.chat.Component title,
            net.minecraft.network.chat.Component description, net.minecraft.server.packs.repository.PackCompatibility compatibility, Pack.Position position,
            boolean fixedPosition, Object icon, boolean hidden) {
        return newPack(id, required, resources, title, description, compatibility, position, fixedPosition, hidden);
    }
}
