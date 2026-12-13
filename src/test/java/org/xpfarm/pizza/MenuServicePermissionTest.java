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

import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.xpfarm.pizza.config.ConfigParser;
import org.xpfarm.pizza.config.PizzaConfig;
import org.xpfarm.pizza.consent.ConsentService;
import org.xpfarm.pizza.dispatch.ActionDispatcher;
import org.xpfarm.pizza.dispatch.CommandAllowlist;
import org.xpfarm.pizza.dispatch.CooldownService;
import org.xpfarm.pizza.menu.Action;
import org.xpfarm.pizza.menu.Button;
import org.xpfarm.pizza.menu.Menu;
import org.xpfarm.pizza.menu.RunAs;
import org.xpfarm.pizza.render.BedrockBridge;

/**
 * {@code pizza.use} and a picker button's own permission must hold on every path into the menu,
 * not only on {@code /pizza}: the tagged menu item calls {@link MenuService#open} directly, and a
 * picker candidate is a synthetic button with no permission of its own.
 */
final class MenuServicePermissionTest {

    private final List<Menu> opened = new ArrayList<>();
    private final AtomicInteger messages = new AtomicInteger();
    private final CooldownService cooldowns = new CooldownService(Clock.systemUTC());

    private MenuService service() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("menus", Map.of("main", Map.of("title", "T", "content", "C",
                "buttons", List.of(Map.of("label", "Again", "open", "main")))));
        root.put("command-allowlist", List.of("curse"));
        PizzaConfig config = ConfigParser.parse(root, w -> {});
        Plugin plugin = fakePlugin();
        BedrockBridge bridge = new BedrockBridge() {
            @Override public boolean isBedrock(UUID player) { return false; }
            @Override public boolean isAvailable() { return false; }
            @Override public boolean askConsent(UUID p, String t, String c, Runnable a, Runnable d, Runnable x) {
                return false;
            }
        };
        ConsentService consent = new ConsentService(plugin, Duration.ofSeconds(60), bridge, (i, c) -> false);
        MenuService service = new MenuService(plugin, config, bridge, cooldowns,
                new ActionDispatcher(plugin, new CommandAllowlist(config.commandAllowlist())), consent);
        service.setRenderers((player, menu) -> opened.add(menu), null);
        return service;
    }

    @Test
    void openRefusesAPlayerWithoutPizzaUse() {
        service().open(player(Set.of()), "main");

        assertTrue(opened.isEmpty(), "the menu item must not open the menu without pizza.use");
        assertEquals(1, messages.get());
    }

    @Test
    void openWorksWithPizzaUse() {
        service().open(player(Set.of(MenuService.USE_PERMISSION)), "main");

        assertEquals(1, opened.size());
        assertEquals(0, messages.get());
    }

    @Test
    void activateRefusesAPlayerWithoutPizzaUse() {
        MenuService service = service();
        Button again = service.config().menus().get("main").buttons().get(0);

        service.activate(player(Set.of()), service.config().menus().get("main"), again);

        assertTrue(opened.isEmpty());
        assertEquals(1, messages.get());
    }

    @Test
    void pickTargetRechecksTheOriginButtonsPermission() {
        MenuService service = service();
        Button candidate = new Button("pick." + UUID.randomUUID(), "Alex", null, null,
                new Action.PickTarget(UUID.randomUUID(), "curse trigger ZP25 %target%", false,
                        "main.4", Duration.ofHours(1), "", "pizza.curse"),
                RunAs.CONSOLE, List.of(), Duration.ZERO, false, false);
        Menu picker = new Menu("target-picker", "Curse", "Pick a player.", List.of(candidate));

        // Has pizza.use but lost pizza.curse after the picker opened. Without the recheck this
        // would reach Bukkit.getPlayer and dispatch the console command.
        service.activate(player(Set.of(MenuService.USE_PERMISSION)), picker, candidate);

        assertEquals(1, messages.get(), "refused with a no-permission message");
    }

    @Test
    void pickTargetRechecksTheOriginButtonsCooldown() {
        MenuService service = service();
        Player presser = player(Set.of(MenuService.USE_PERMISSION, "pizza.curse"));
        cooldowns.mark(presser.getUniqueId(), "main.4", Duration.ofHours(1));
        Button candidate = new Button("pick." + UUID.randomUUID(), "Alex", null, null,
                new Action.PickTarget(UUID.randomUUID(), "curse trigger ZP25 %target%", false,
                        "main.4", Duration.ofHours(1), "", "pizza.curse"),
                RunAs.CONSOLE, List.of(), Duration.ZERO, false, false);
        Menu picker = new Menu("target-picker", "Curse", "Pick a player.", List.of(candidate));

        service.activate(presser, picker, candidate);

        assertEquals(1, messages.get(), "refused with a cooldown message");
    }

    private final UUID playerId = UUID.randomUUID();

    private Player player(Set<String> permissions) {
        return (Player) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "hasPermission" -> permissions.contains(String.valueOf(args[0]));
                    case "getUniqueId" -> playerId;
                    case "getName" -> "Steve";
                    case "sendMessage" -> {
                        messages.incrementAndGet();
                        yield null;
                    }
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> "FakePlayer";
                    default -> throw new UnsupportedOperationException("Player#" + method.getName());
                });
    }

    private static Plugin fakePlugin() {
        return (Plugin) Proxy.newProxyInstance(MenuServicePermissionTest.class.getClassLoader(),
                new Class<?>[] {Plugin.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> "FakePlugin";
                    default -> throw new UnsupportedOperationException("Plugin#" + method.getName());
                });
    }
}
