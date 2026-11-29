package com.civictrack.service;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.server.Command;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LiveNotificationBroadcasterTest {

    @Test
    void registerDeliverAndUnregisterWorkForAttachedAndDetachedUi() {
        LiveNotificationBroadcaster broadcaster = new LiveNotificationBroadcaster();
        UI ui = mock(UI.class);
        when(ui.isAttached()).thenReturn(true);
        doAnswer(inv -> {
            inv.<Command>getArgument(0).execute();
            return null;
        }).when(ui).access(any(Command.class));

        AtomicReference<LiveNotificationBroadcaster.LivePayload> received = new AtomicReference<>();
        Runnable unregister = broadcaster.register(42L, ui, received::set);

        broadcaster.notifyUser(42L, "SLA overdue", "CT-11112222");
        assertNotNull(received.get());
        assertEquals("SLA overdue", received.get().title());
        assertEquals("CT-11112222", received.get().message());

        received.set(null);
        unregister.run();
        broadcaster.notifyUser(42L, "After detach", "Ignored");
        assertNull(received.get());
    }
}
