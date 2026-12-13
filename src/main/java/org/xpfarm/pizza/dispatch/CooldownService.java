/*
 * Pizza - touch-friendly in-game menu that runs everyday xpfarm tasks for younger players.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.pizza.dispatch;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks per-player, per-button cooldown expiry. Takes a {@link Clock} so expiry can be tested by
 * advancing a fake clock instead of sleeping; production wiring passes {@link Clock#systemUTC()}.
 *
 * <h2>Cooldowns outlive the session</h2>
 *
 * <p>A cooldown is a promise about a reward (a 24h kit, a 1h item) — not about a login session.
 * Quitting must not reset it, or relogging becomes a way to reclaim the reward immediately. So
 * {@link #forget} only drops entries that have already expired, and {@link #snapshot}/{@link
 * #restore} let {@link CooldownStore} carry unexpired entries across a server restart. Memory stays
 * bounded by the number of <em>unexpired</em> cooldowns, which {@link #forget} and {@link #snapshot}
 * prune as they go.
 */
public final class CooldownService {

    private final Clock clock;
    private final Map<UUID, Map<String, Instant>> readyAt = new ConcurrentHashMap<>();
    private volatile Runnable changeListener = () -> {};

    public CooldownService(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Called after every {@link #mark} that recorded a cooldown — the plugin uses it to schedule a
     * coalesced save so a crash does not lose long cooldowns either.
     */
    public void setChangeListener(Runnable listener) {
        this.changeListener = Objects.requireNonNull(listener, "listener");
    }

    public boolean isReady(UUID player, String buttonId) {
        Instant expiry = expiryOf(player, buttonId);
        return expiry == null || !clock.instant().isBefore(expiry);
    }

    public Duration remaining(UUID player, String buttonId) {
        Instant expiry = expiryOf(player, buttonId);
        if (expiry == null) {
            return Duration.ZERO;
        }
        Duration left = Duration.between(clock.instant(), expiry);
        return left.isNegative() ? Duration.ZERO : left;
    }

    public void mark(UUID player, String buttonId, Duration cooldown) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(buttonId, "buttonId");
        Objects.requireNonNull(cooldown, "cooldown");
        if (cooldown.isZero() || cooldown.isNegative()) {
            return;
        }
        readyAt.computeIfAbsent(player, ignored -> new ConcurrentHashMap<>())
                .put(buttonId, clock.instant().plus(cooldown));
        changeListener.run();
    }

    /**
     * Called on quit. Drops only the player's <em>expired</em> entries so memory does not grow
     * without bound; an unexpired cooldown is kept, so leaving and rejoining cannot reset it.
     */
    public void forget(UUID player) {
        Instant now = clock.instant();
        readyAt.computeIfPresent(player, (id, perPlayer) -> {
            perPlayer.values().removeIf(expiry -> !now.isBefore(expiry));
            return perPlayer.isEmpty() ? null : perPlayer;
        });
    }

    /** Every unexpired cooldown, as an immutable copy safe to hand to another thread. */
    public Map<UUID, Map<String, Instant>> snapshot() {
        Instant now = clock.instant();
        Map<UUID, Map<String, Instant>> copy = new HashMap<>();
        for (Map.Entry<UUID, Map<String, Instant>> entry : readyAt.entrySet()) {
            Map<String, Instant> live = new HashMap<>();
            entry.getValue().forEach((button, expiry) -> {
                if (now.isBefore(expiry)) {
                    live.put(button, expiry);
                }
            });
            if (!live.isEmpty()) {
                copy.put(entry.getKey(), Map.copyOf(live));
            }
        }
        return Map.copyOf(copy);
    }

    /** Loads previously saved cooldowns, skipping any that have expired since they were saved. */
    public void restore(Map<UUID, Map<String, Instant>> saved) {
        Objects.requireNonNull(saved, "saved");
        Instant now = clock.instant();
        saved.forEach((player, buttons) -> buttons.forEach((button, expiry) -> {
            if (now.isBefore(expiry)) {
                readyAt.computeIfAbsent(player, ignored -> new ConcurrentHashMap<>()).merge(button, expiry,
                        (a, b) -> a.isAfter(b) ? a : b);
            }
        }));
    }

    private Instant expiryOf(UUID player, String buttonId) {
        Map<String, Instant> perPlayer = readyAt.get(player);
        return perPlayer == null ? null : perPlayer.get(buttonId);
    }
}
