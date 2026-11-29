package com.civictrack.service;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.function.Consumer;

/**
 * Broadcasts real-time notification events to connected Vaadin UI instances using @Push.
 * Registrations are scoped per userId and automatically cleaned up on detach.
 */
@Service
public class LiveNotificationBroadcaster {

    public record LivePayload(String title, String message) {
    }

    private record ListenerEntry(UI ui, Consumer<LivePayload> handler) {
    }

    private final Map<Long, Set<ListenerEntry>> listenersByUser = new ConcurrentHashMap<>();

    /** Registers a UI listener for a user and returns a cleanup handle to call on detach. */
    public Runnable register(Long userId, UI ui, Consumer<LivePayload> handler) {
        if (userId == null || ui == null || handler == null) {
            return () -> {};
        }
        ListenerEntry entry = new ListenerEntry(ui, handler);
        listenersByUser.computeIfAbsent(userId, k -> new CopyOnWriteArraySet<>()).add(entry);
        return () -> {
            Set<ListenerEntry> entries = listenersByUser.get(userId);
            if (entries != null) {
                entries.remove(entry);
                if (entries.isEmpty()) {
                    listenersByUser.remove(userId, entries);
                }
            }
        };
    }

    /**
     * Pushes a live notification to all active browser sessions belonging to {@code userId}.
     * Defers delivery until after transaction commit when invoked inside an active Spring transaction
     * so UI badge queries read the committed notification count.
     */
    public void notifyUser(Long userId, String title, String message) {
        if (userId == null) {
            return;
        }
        LivePayload payload = new LivePayload(title, message);
        Runnable dispatch = () -> deliverNow(userId, payload);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatch.run();
                }
            });
        } else {
            dispatch.run();
        }
    }

    private void deliverNow(Long userId, LivePayload payload) {
        Set<ListenerEntry> entries = listenersByUser.get(userId);
        if (entries == null || entries.isEmpty()) {
            return;
        }
        for (ListenerEntry entry : entries) {
            UI ui = entry.ui();
            if (!ui.isAttached()) {
                entries.remove(entry);
                continue;
            }
            try {
                ui.access(() -> entry.handler().accept(payload));
            } catch (UIDetachedException ignored) {
                entries.remove(entry);
            }
        }
    }
}
