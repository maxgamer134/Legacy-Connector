package org.kylepitcock.legacyconnector.v1_18_2.migrate;

import java.util.List;

/**
 * The {@code List}-returning forms {@link MissingMappings1182} declared before it returned Forge's {@code ImmutableList}: javac writes them into the class
 * as bridges of the {@code ImmutableList} methods, so jars translated against either descriptor link.
 */
interface MissingMappingLists1182<M> {
    List<M> getMappings(String modid);

    List<M> getAllMappings();
}
