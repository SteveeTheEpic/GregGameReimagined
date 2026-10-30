package de.stevee.greggame.domain.fluid;

import de.stevee.greggame.domain.state.GameStateLock;

import java.util.LinkedHashMap;
import java.util.Map;

/** A shared-capacity machine tank. Fluid volumes are always measured in millibuckets (mB). */
public final class FluidTank {
    private long capacity;
    private final LinkedHashMap<Fluid, Long> contents = new LinkedHashMap<>();
    private final LinkedHashMap<Fluid, Long> reservedInput = new LinkedHashMap<>();
    private final LinkedHashMap<Fluid, Long> reservedOutput = new LinkedHashMap<>();

    public FluidTank(long capacity) {
        if (capacity < 0) throw new IllegalArgumentException("Tank capacity cannot be negative");
        this.capacity = capacity;
    }

    public long capacity() { synchronized (GameStateLock.LOCK) { return capacity; } }
    public long quantity(Fluid fluid) {
        synchronized (GameStateLock.LOCK) { return contents.getOrDefault(fluid, 0L); }
    }
    public long available(Fluid fluid) {
        synchronized (GameStateLock.LOCK) {
            return Math.max(0, quantity(fluid) - reservedInput.getOrDefault(fluid, 0L));
        }
    }
    public long availableCapacity() {
        synchronized (GameStateLock.LOCK) {
            return Math.max(0, capacity - total(contents) - total(reservedOutput));
        }
    }

    public void setCapacity(long capacity) {
        synchronized (GameStateLock.LOCK) {
            if (capacity < total(contents) + total(reservedOutput)) {
                throw new IllegalArgumentException("Tank capacity cannot be below stored or reserved fluid");
            }
            this.capacity = capacity;
        }
    }

    public boolean reserveInput(Fluid fluid, long amount) {
        synchronized (GameStateLock.LOCK) {
            if (fluid == null || amount < 1 || available(fluid) < amount) return false;
            reservedInput.merge(fluid, amount, Math::addExact);
            return true;
        }
    }

    public boolean reserveOutput(Fluid fluid, long amount) {
        synchronized (GameStateLock.LOCK) {
            if (fluid == null || amount < 1 || availableCapacity() < amount) return false;
            reservedOutput.merge(fluid, amount, Math::addExact);
            return true;
        }
    }

    public void releaseInput(Fluid fluid, long amount) {
        synchronized (GameStateLock.LOCK) { release(reservedInput, fluid, amount); }
    }
    public void releaseOutput(Fluid fluid, long amount) {
        synchronized (GameStateLock.LOCK) { release(reservedOutput, fluid, amount); }
    }

    public void commitInput(Fluid fluid, long amount) {
        synchronized (GameStateLock.LOCK) {
            release(reservedInput, fluid, amount);
            long remaining = contents.getOrDefault(fluid, 0L) - amount;
            if (remaining < 0) throw new IllegalStateException("Fluid input reservation exceeds tank contents");
            if (remaining == 0) contents.remove(fluid);
            else contents.put(fluid, remaining);
        }
    }

    public void commitOutput(Fluid fluid, long amount) {
        synchronized (GameStateLock.LOCK) {
            release(reservedOutput, fluid, amount);
            if (availableCapacity() < amount) {
                throw new IllegalStateException("Fluid output exceeds tank capacity");
            }
            contents.merge(fluid, amount, Math::addExact);
        }
    }

    public void add(Fluid fluid, long amount) {
        synchronized (GameStateLock.LOCK) {
            if (fluid == null || FluidRegistry.get(fluid.id()) != fluid || amount < 1
                    || availableCapacity() < amount) {
                throw new IllegalArgumentException("Invalid fluid or insufficient tank capacity");
            }
            contents.merge(fluid, amount, Math::addExact);
        }
    }

    public void add(FluidStack stack) {
        if (stack == null) throw new IllegalArgumentException("Fluid stack is required");
        add(stack.fluid(), stack.milliBuckets());
    }

    public long transferTo(FluidTank destination, Fluid fluid, long maximumAmount) {
        synchronized (GameStateLock.LOCK) {
            if (destination == null || destination == this || fluid == null || maximumAmount < 1) {
                throw new IllegalArgumentException("A different destination, fluid, and positive transfer are required");
            }
            long amount = Math.min(maximumAmount,
                    Math.min(available(fluid), destination.availableCapacity()));
            if (amount == 0) return 0;
            drain(fluid, amount);
            destination.add(fluid, amount);
            return amount;
        }
    }

    public FluidStack drain(Fluid fluid, long amount) {
        synchronized (GameStateLock.LOCK) {
            if (fluid == null || amount < 1 || available(fluid) < amount) {
                throw new IllegalArgumentException("Invalid fluid or insufficient unreserved fluid");
            }
            long remaining = contents.get(fluid) - amount;
            if (remaining == 0) contents.remove(fluid);
            else contents.put(fluid, remaining);
            return new FluidStack(fluid, amount);
        }
    }

    public Map<String, Long> snapshot() {
        synchronized (GameStateLock.LOCK) {
            LinkedHashMap<String, Long> result = new LinkedHashMap<>();
            contents.forEach((fluid, amount) -> result.put(fluid.id(), amount));
            return Map.copyOf(result);
        }
    }

    public void restore(Map<String, Long> snapshot) {
        synchronized (GameStateLock.LOCK) {
            if (!reservedInput.isEmpty() || !reservedOutput.isEmpty()) {
                throw new IllegalStateException("Cannot restore a tank with active reservations");
            }
            LinkedHashMap<Fluid, Long> restored = new LinkedHashMap<>();
            long total = 0;
            for (Map.Entry<String, Long> entry : snapshot.entrySet()) {
                Fluid fluid = FluidRegistry.get(entry.getKey());
                Long amount = entry.getValue();
                if (fluid == null || amount == null || amount < 1) {
                    throw new IllegalArgumentException("Invalid saved fluid: " + entry.getKey());
                }
                total = Math.addExact(total, amount);
                restored.put(fluid, amount);
            }
            if (total > capacity) throw new IllegalArgumentException("Saved fluids exceed tank capacity");
            contents.clear();
            contents.putAll(restored);
        }
    }

    private static void release(Map<Fluid, Long> reservations, Fluid fluid, long amount) {
        Long reserved = reservations.get(fluid);
        if (fluid == null || amount < 1 || reserved == null || reserved < amount) {
            throw new IllegalStateException("Invalid fluid reservation");
        }
        long remaining = reserved - amount;
        if (remaining == 0) reservations.remove(fluid);
        else reservations.put(fluid, remaining);
    }

    private static long total(Map<Fluid, Long> quantities) {
        long total = 0;
        for (long amount : quantities.values()) total = Math.addExact(total, amount);
        return total;
    }
}
