package de.stevee.greggame.domain.fluid;

import java.util.Objects;

public record Fluid(String id, String displayName) {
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

    @Override
    public boolean equals(Object other) {
        return other instanceof Fluid fluid && id.equals(fluid.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return displayName;
    }
}
