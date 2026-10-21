package de.stevee.API.Fluid;

import java.util.Objects;

public final class Fluid {
    private final String id;
    private final String displayName;

    public Fluid(String id, String displayName) {
        if (id == null || !id.matches("[a-z0-9][a-z0-9._-]*")) {
            throw new IllegalArgumentException("Fluid identifier must be a stable lowercase ID");
        }
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("Fluid display name is required");
        }
        this.id = id;
        this.displayName = displayName;
        FluidRegistry.register(this);
    }

    public String id() { return id; }
    public String displayName() { return displayName; }

    @Override public boolean equals(Object other) {
        return other instanceof Fluid fluid && id.equals(fluid.id);
    }

    @Override public int hashCode() { return Objects.hash(id); }

    @Override public String toString() { return displayName; }
}
