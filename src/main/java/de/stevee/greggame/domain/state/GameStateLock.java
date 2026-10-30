package de.stevee.greggame.domain.state;

public final class GameStateLock {
    public static final Object LOCK = new Object();

    private GameStateLock() { }
}
