package legacyconnector.v1_7_10.com.falsepattern.chunk.api;

/** ChunkAPI: a registered manager's place in the order, the lower number first and by id among equal ones. */
public final class OrderedManager implements Comparable<OrderedManager> {
    public final int ordering;
    public final String id;

    public OrderedManager(int ordering, String id) {
        this.ordering = ordering;
        this.id = id;
    }

    @Override
    public int compareTo(OrderedManager other) {
        int byOrder = Integer.compare(ordering, other.ordering);
        return byOrder != 0 ? byOrder : id.compareTo(other.id);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof OrderedManager other && id.equals(other.id) && ordering == other.ordering;
    }

    @Override
    public int hashCode() {
        return id.hashCode() * 31 + ordering;
    }
}
