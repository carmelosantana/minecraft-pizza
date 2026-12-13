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

import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;
import org.yaml.snakeyaml.Yaml;

/**
 * Persists {@link CooldownService} state to a small YAML file ({@code cooldowns.yml}) as {@code
 * <player-uuid>: {<button-id>: <expiry epoch millis>}}. Free of any Bukkit dependency so it is
 * unit-testable on a temp directory. A missing, empty, or malformed file loads as "no cooldowns"
 * with a warning — it never fails plugin startup. Writes go to a sibling temp file first and are
 * moved into place, so a crash mid-write cannot leave a truncated file behind.
 */
public final class CooldownStore {

    private CooldownStore() {}

    public static Map<UUID, Map<String, Instant>> read(Path file, Consumer<String> warn) {
        if (!Files.isRegularFile(file)) {
            return Map.of();
        }
        Object loaded;
        try (InputStream in = Files.newInputStream(file)) {
            loaded = new Yaml().load(in);
        } catch (IOException | RuntimeException e) {
            warn.accept("could not read " + file.getFileName() + " (" + e.getMessage()
                    + "); starting with no saved cooldowns");
            return Map.of();
        }
        if (!(loaded instanceof Map<?, ?> root)) {
            return Map.of();
        }
        Map<UUID, Map<String, Instant>> result = new HashMap<>();
        for (Map.Entry<?, ?> playerEntry : root.entrySet()) {
            UUID player;
            try {
                player = UUID.fromString(String.valueOf(playerEntry.getKey()));
            } catch (IllegalArgumentException e) {
                warn.accept("ignoring cooldown entry with invalid player id '" + playerEntry.getKey() + "'");
                continue;
            }
            if (!(playerEntry.getValue() instanceof Map<?, ?> buttons)) {
                continue;
            }
            Map<String, Instant> perPlayer = new HashMap<>();
            for (Map.Entry<?, ?> buttonEntry : buttons.entrySet()) {
                if (buttonEntry.getValue() instanceof Number millis) {
                    perPlayer.put(String.valueOf(buttonEntry.getKey()), Instant.ofEpochMilli(millis.longValue()));
                }
            }
            if (!perPlayer.isEmpty()) {
                result.put(player, perPlayer);
            }
        }
        return result;
    }

    public static void write(Path file, Map<UUID, Map<String, Instant>> cooldowns) throws IOException {
        Map<String, Object> root = new TreeMap<>();
        cooldowns.forEach((player, buttons) -> {
            Map<String, Long> perPlayer = new LinkedHashMap<>();
            new TreeMap<>(buttons).forEach((button, expiry) -> perPlayer.put(button, expiry.toEpochMilli()));
            root.put(player.toString(), perPlayer);
        });
        Files.createDirectories(file.toAbsolutePath().getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (Writer out = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
            out.write("# Pizza button cooldowns: <player-uuid>: {<button-id>: <expiry epoch millis>}\n");
            out.write("# Managed by the plugin; expired entries are dropped on save.\n");
            if (!root.isEmpty()) {
                new Yaml().dump(root, out);
            }
        }
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
