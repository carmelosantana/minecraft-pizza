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

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class CooldownStoreTest {

    @TempDir
    Path dir;

    @Test
    void roundTripsCooldowns() throws Exception {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Instant expiry = Instant.parse("2026-12-14T12:00:00Z");
        Map<UUID, Map<String, Instant>> state = Map.of(
                a, Map.of("kit.0", expiry, "catalog.0", expiry.plusSeconds(60)),
                b, Map.of("main.3", expiry));
        Path file = dir.resolve("cooldowns.yml");

        CooldownStore.write(file, state);

        assertEquals(state, CooldownStore.read(file, w -> fail(w)));
        assertFalse(Files.exists(dir.resolve("cooldowns.yml.tmp")), "temp file must be moved into place");
    }

    @Test
    void missingFileIsEmpty() {
        assertTrue(CooldownStore.read(dir.resolve("absent.yml"), w -> fail(w)).isEmpty());
    }

    @Test
    void emptyStateWritesALoadableFile() throws Exception {
        Path file = dir.resolve("cooldowns.yml");
        CooldownStore.write(file, Map.of());
        assertTrue(CooldownStore.read(file, w -> fail(w)).isEmpty());
    }

    @Test
    void malformedFileWarnsAndLoadsNothing() throws Exception {
        Path file = dir.resolve("cooldowns.yml");
        Files.writeString(file, "this: [is: not: valid");
        List<String> warnings = new ArrayList<>();

        assertTrue(CooldownStore.read(file, warnings::add).isEmpty());
        assertEquals(1, warnings.size());
    }

    @Test
    void invalidPlayerIdIsSkippedNotFatal() throws Exception {
        UUID ok = UUID.randomUUID();
        Path file = dir.resolve("cooldowns.yml");
        Files.writeString(file, "not-a-uuid: {kit.0: 1}\n" + ok + ": {kit.0: 1000}\n");
        List<String> warnings = new ArrayList<>();

        Map<UUID, Map<String, Instant>> read = CooldownStore.read(file, warnings::add);

        assertEquals(Map.of(ok, Map.of("kit.0", Instant.ofEpochMilli(1000))), read);
        assertEquals(1, warnings.size());
    }
}
