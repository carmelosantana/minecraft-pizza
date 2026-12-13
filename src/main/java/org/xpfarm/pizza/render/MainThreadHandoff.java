/*
 * Pizza - touch-friendly in-game menu that runs everyday xpfarm tasks for younger players.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.pizza.render;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

/**
 * Moves a callback onto the server main thread. Floodgate form response handlers can run on
 * Floodgate's packet (Netty) thread, where the Bukkit API — player lookups, permission checks,
 * inventories, command dispatch — is not safe to call. Every form callback is handed through here
 * before it touches anything Bukkit; the callback itself re-resolves the player by UUID once it is
 * on the main thread.
 *
 * <p>Already on the main thread, the callback runs inline. Once the plugin is disabled the callback
 * is dropped: {@code BukkitScheduler#runTask} throws for a disabled plugin, and there is nothing
 * meaningful left to do for a menu answered during shutdown. Geyser-free, so it is unit-testable
 * with plain lambdas standing in for the scheduler.
 */
public final class MainThreadHandoff {

    private final BooleanSupplier pluginEnabled;
    private final BooleanSupplier onMainThread;
    private final Consumer<Runnable> scheduler;

    MainThreadHandoff(BooleanSupplier pluginEnabled, BooleanSupplier onMainThread, Consumer<Runnable> scheduler) {
        this.pluginEnabled = Objects.requireNonNull(pluginEnabled, "pluginEnabled");
        this.onMainThread = Objects.requireNonNull(onMainThread, "onMainThread");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
    }

    public static MainThreadHandoff forPlugin(Plugin plugin) {
        Objects.requireNonNull(plugin, "plugin");
        return new MainThreadHandoff(plugin::isEnabled, Bukkit::isPrimaryThread,
                task -> Bukkit.getScheduler().runTask(plugin, task));
    }

    public void run(Runnable task) {
        Objects.requireNonNull(task, "task");
        if (!pluginEnabled.getAsBoolean()) {
            return;
        }
        if (onMainThread.getAsBoolean()) {
            task.run();
        } else {
            scheduler.accept(task);
        }
    }
}
