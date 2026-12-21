package com.ancientarcana.client;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class CursedDomainClientState {
    public record ActiveDomain(UUID domainId, double cx, double cy, double cz, float radius, long openedAtMs) {}

    private static final Map<UUID, ActiveDomain> ACTIVE = new ConcurrentHashMap<>();

    public static void open(UUID domainId, double cx, double cy, double cz, float radius) {
        ACTIVE.put(domainId, new ActiveDomain(domainId, cx, cy, cz, radius, System.currentTimeMillis()));
    }

    public static void close(UUID domainId) {
        ACTIVE.remove(domainId);
    }

    public static void clearAll() {
        ACTIVE.clear();
    }

    public static Collection<ActiveDomain> getActiveDomains() {
        return ACTIVE.values();
    }
}
