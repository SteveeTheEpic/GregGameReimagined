package de.stevee.greggame.domain.process;

public enum ProcessState {
    WAITING,
    RUNNING,
    STALLED,
    COMPLETED,
    FAILED,
    CANCELLED;

    public boolean isTerminal() {
        return this == COMPLETED || this == FAILED || this == CANCELLED;
    }
}
