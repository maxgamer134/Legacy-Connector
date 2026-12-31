package org.kylebeep.legacyconnector.core.save;

/**
 * One change of the layer's own saved data, from one number of {@link SaveVersion} to a higher one.
 *
 * <p>A step has to find its way in data that is partly in the new form already: a world without a number may come from any build before the numbers, and one
 * that an older build of the layer had open after a newer one goes through its steps again ({@link SaveMark#start()}). What it does not find it leaves out:
 * it makes nothing for a world that never had the data. It never changes what a mod saved.</p>
 *
 * @param id a short name in lower case for the log and the world's file; never used for another step
 */
public record SaveStep(int from, int to, String id, Work work) {
    /** Changes the copy it is given. Anything it throws leaves the world as it was and closed. */
    @FunctionalInterface
    public interface Work {
        void run(SaveDraft draft) throws Exception;
    }
}
