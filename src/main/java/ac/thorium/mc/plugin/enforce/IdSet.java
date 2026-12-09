package ac.thorium.mc.plugin.enforce;

import java.util.Collections;
import java.util.Set;

public final class IdSet {
    private final int max;
    private final Set<String> ids = Collections.newSetFromMap(new java.util.LinkedHashMap<>() {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, Boolean> e) { return size() > max; }
    });

    public IdSet(int max) { this.max = max; }

    public synchronized boolean first(String id) { return id == null || id.isEmpty() || ids.add(id); }

    public synchronized boolean contains(String id) { return id != null && !id.isEmpty() && ids.contains(id); }
}
