package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.Set;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Pools1192;

/** 1.14 and 1.15's {@code JigsawPlacement.POOLS} (MCP {@code JigsawManager.REGISTRY}), which 1.16 replaced by the template pool registry. */
public class LegacyTemplatePools1152 {
    private static final LegacyTemplatePools1152 POOLS = new LegacyTemplatePools1152();

    public LegacyTemplatePools1152() {}

    public static LegacyTemplatePools1152 pools() {
        return POOLS;
    }

    public void register(StructureTemplatePool pool) {
        Pools1192.register(pool);
    }

    @SuppressWarnings("unchecked")
    private static Registry<StructureTemplatePool> registry() {
        return (Registry<StructureTemplatePool>) BuiltinRegistries1192.registry("TEMPLATE_POOL");
    }

    /** The pool of that name (an empty one when there is none; 1.15 answered its invalid pool, which held nothing either). */
    public StructureTemplatePool getPool(Identifier name) {
        StructureTemplatePool pool = registry().getValue(name);
        return pool != null ? pool : Pools1192.newPool(name, null, java.util.List.of());
    }

    public Set<Identifier> getPoolLocations() {
        return registry().keySet();
    }
}
