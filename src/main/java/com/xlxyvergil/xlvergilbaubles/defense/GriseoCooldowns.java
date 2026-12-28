package com.xlxyvergil.xlvergilbaubles.defense;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 只由服务端线程维护。保留 UUID 跨维度语义，不持有实体或世界引用。 */
public final class GriseoCooldowns {
    public static final GriseoCooldowns SERVER = new GriseoCooldowns();
    private final Map<UUID, Long> deadlines = new HashMap<>();

    GriseoCooldowns() {}

    boolean active(UUID id, long now) {
        Long end = deadlines.get(id);
        return end != null && now < end;
    }

    void start(UUID id, long now, int ticks) {
        if (ticks > 0 && !active(id, now)) deadlines.put(id, now + ticks);
    }

    /** 即使该 UUID 永远不再受击，也能回收记录。 */
    public void prune(long now) {
        deadlines.values().removeIf(end -> end <= now);
    }

    public void clear() {
        deadlines.clear();
    }

    int size() {
        return deadlines.size();
    }
}
