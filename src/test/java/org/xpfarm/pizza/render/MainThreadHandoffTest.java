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

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

final class MainThreadHandoffTest {

    @Test
    void offTheMainThreadTheCallbackIsScheduledNotRunInline() {
        List<Runnable> scheduled = new ArrayList<>();
        AtomicInteger ran = new AtomicInteger();
        MainThreadHandoff handoff = new MainThreadHandoff(() -> true, () -> false, scheduled::add);

        handoff.run(ran::incrementAndGet);

        assertEquals(0, ran.get(), "a packet-thread callback must not touch Bukkit inline");
        assertEquals(1, scheduled.size());
        scheduled.get(0).run();
        assertEquals(1, ran.get());
    }

    @Test
    void onTheMainThreadTheCallbackRunsInline() {
        AtomicInteger ran = new AtomicInteger();
        MainThreadHandoff handoff = new MainThreadHandoff(() -> true, () -> true,
                task -> fail("must not schedule when already on the main thread"));

        handoff.run(ran::incrementAndGet);

        assertEquals(1, ran.get());
    }

    @Test
    void aDisabledPluginDropsTheCallback() {
        MainThreadHandoff handoff = new MainThreadHandoff(() -> false, () -> false,
                task -> fail("runTask throws for a disabled plugin; must not be called"));

        handoff.run(() -> fail("must not run after disable"));
    }
}
