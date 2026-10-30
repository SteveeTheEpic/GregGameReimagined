package de.stevee.greggame.infrastructure.persistence;

import java.time.Instant;

public record SaveSlot(String id, String name, Instant savedAt, int version, String issue) {
    public boolean isDamaged() { return issue != null && !issue.isBlank(); }
}
