package de.stevee.greggame.domain.fluid;

import java.util.Objects;

/** Immutable fluid quantity measured in millibuckets (mB). */
public record FluidStack(Fluid fluid, long milliBuckets) {
    public FluidStack {
        Objects.requireNonNull(fluid, "fluid");
        if (FluidRegistry.get(fluid.id()) != fluid) {
            throw new IllegalArgumentException("Fluid stack must reference a registered definition");
        }
        if (milliBuckets < 1) throw new IllegalArgumentException("Fluid quantity must be positive");
    }

    public boolean canMerge(FluidStack other) {
        return other != null && fluid == other.fluid;
    }

    public FluidStack merge(FluidStack other) {
        if (!canMerge(other)) throw new IllegalArgumentException("Cannot merge different fluid definitions");
        return new FluidStack(fluid, Math.addExact(milliBuckets, other.milliBuckets));
    }

    public Split split(long amount) {
        if (amount < 1 || amount >= milliBuckets) {
            throw new IllegalArgumentException("Split amount must leave positive fluid in both stacks");
        }
        return new Split(new FluidStack(fluid, milliBuckets - amount), new FluidStack(fluid, amount));
    }

    public record Split(FluidStack remaining, FluidStack extracted) { }
}
