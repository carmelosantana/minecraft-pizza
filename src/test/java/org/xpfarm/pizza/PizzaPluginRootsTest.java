/*
 * Pizza - touch-friendly in-game menu that runs everyday xpfarm tasks for younger players.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.pizza;

import static org.junit.jupiter.api.Assertions.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.xpfarm.pizza.config.ConfigParser;
import org.xpfarm.pizza.config.PizzaConfig;

/** The pure part of the (now deferred) startup command-root check. */
final class PizzaPluginRootsTest {

    @Test
    void reportsOnlyUnregisteredRootsOnceEach() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("menus", Map.of("main", Map.of("title", "T", "content", "C", "buttons", List.of(
                Map.of("label", "A", "command", "timberblast give %player%"),
                Map.of("label", "B", "command", "timberblast equip %player%"),
                Map.of("label", "C", "command", "starterpack give %player%"),
                Map.of("label", "D", "command", "carpet give %player%")))));
        root.put("command-allowlist", List.of("timberblast", "starterpack", "carpet"));
        PizzaConfig config = ConfigParser.parse(root, w -> {});

        assertEquals(Set.of("carpet", "timberblast"),
                PizzaPlugin.missingCommandRoots(config, "starterpack"::equals));
        assertTrue(PizzaPlugin.missingCommandRoots(config, name -> true).isEmpty());
    }
}
