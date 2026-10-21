package de.stevee.API.services;

import de.stevee.API.State.GameStateLock;

import java.util.function.Supplier;

/**
 * Base for application services that coordinate mutable game state.
 * Operations touching shared state should use {@link #withGameState(Supplier)}.
 */
public abstract class Service {
    protected Service() { }

    protected final <T> T withGameState(Supplier<T> operation) {
        synchronized (GameStateLock.LOCK) {
            return operation.get();
        }
    }

    protected final void withGameState(Runnable operation) {
        synchronized (GameStateLock.LOCK) {
            operation.run();
        }
    }
}
