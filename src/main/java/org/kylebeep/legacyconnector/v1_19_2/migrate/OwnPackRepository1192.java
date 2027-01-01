package org.kylebeep.legacyconnector.v1_19_2.migrate;

import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.RepositorySource;

/**
 * A pack list a mod of 1.13.2 to 1.18.2 made with its own pack constructor. Every source is handed that constructor at each reload (read in 1.14.4's and
 * 1.15.2's {@code PackRepository.reload}), also a source added later; 1.19.3 dropped the constructor, so the list remembers it.
 */
public final class OwnPackRepository1192 extends PackRepository {
    private final PackConstructor1192 constructor;

    public OwnPackRepository1192(PackConstructor1192 constructor, RepositorySource1192... sources) {
        super(modern(constructor, sources));
        this.constructor = constructor;
    }

    /** The constructor the sources of this list are handed: the game's own list has the default one. */
    static PackConstructor1192 constructorOf(PackRepository repository) {
        return repository instanceof OwnPackRepository1192 own ? own.constructor : PackConstructor1192.DEFAULT;
    }

    private static RepositorySource[] modern(PackConstructor1192 constructor, RepositorySource1192[] sources) {
        RepositorySource[] modern = new RepositorySource[sources.length];
        for (int i = 0; i < sources.length; i++) {
            RepositorySource1192 source = sources[i];
            modern[i] = consumer -> source.loadPacks(Packs1192.skipNull(consumer), constructor);
        }
        return modern;
    }
}
