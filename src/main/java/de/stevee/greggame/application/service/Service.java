package de.stevee.greggame.application.service;

import de.stevee.greggame.domain.state.GameStateLock;

public abstract class Service {
    protected Service() { }

    protected final void withGameState(Runnable operation) {
        synchronized (GameStateLock.LOCK) {
            operation.run();
        }
    }
}
