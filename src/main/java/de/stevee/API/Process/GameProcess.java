package de.stevee.API.Process;

import de.stevee.API.Machine.Machine;
import de.stevee.API.Items.Item;
import de.stevee.API.Energy.Energy;
import de.stevee.API.Fluid.Fluid;

import java.util.Objects;
import java.util.Map;
import java.math.BigInteger;
import java.util.function.LongConsumer;

/** A process owns its lifecycle; UI components only observe this state. */
public final class GameProcess {
    public static final int TICKS_PER_SECOND = 20;

    private final String id;
    private final String recipeName;
    private final Machine machine;
    private final long durationTicks;
    private final long startedAtEpochMillis;
    private final long parallel;
    private final long energy;
    private final Energy.VF requiredVoltage;
    private final Map<Item, Integer> inputs;
    private final Map<Item, Integer> outputs;
    private final Map<Fluid, Long> fluidInputs;
    private final Map<Fluid, Long> fluidOutputs;
    private final Runnable completion;
    private final LongConsumer rollback;
    private long elapsedTicks;
    private long energyConsumed;
    private ProcessState state = ProcessState.WAITING;
    private String diagnostic = "Waiting to start";

    public GameProcess(String id, String recipeName, Machine machine, long durationTicks,
                       Runnable completion, Runnable rollback) {
        this(id, recipeName, machine, durationTicks, 1, 0, Energy.VF.ULV, Map.of(), Map.of(),
                completion, ignored -> rollback.run());
    }

    public GameProcess(String id, String recipeName, Machine machine, long durationTicks, long parallel, long energy,
                       Energy.VF requiredVoltage, Map<Item, Integer> inputs, Map<Item, Integer> outputs,
                       Runnable completion, LongConsumer rollback) {
        this(id, recipeName, machine, durationTicks, parallel, energy, requiredVoltage, inputs, outputs,
                Map.of(), Map.of(), completion, rollback);
    }

    public GameProcess(String id, String recipeName, Machine machine, long durationTicks, long parallel, long energy,
                       Energy.VF requiredVoltage, Map<Item, Integer> inputs, Map<Item, Integer> outputs,
                       Map<Fluid, Long> fluidInputs, Map<Fluid, Long> fluidOutputs,
                       Runnable completion, LongConsumer rollback) {
        this.id = Objects.requireNonNull(id);
        this.recipeName = Objects.requireNonNull(recipeName);
        this.machine = Objects.requireNonNull(machine);
        this.durationTicks = Math.max(1, durationTicks);
        this.startedAtEpochMillis = System.currentTimeMillis();
        this.parallel = parallel;
        this.energy = energy;
        this.requiredVoltage = Objects.requireNonNull(requiredVoltage);
        this.inputs = Map.copyOf(inputs);
        this.outputs = Map.copyOf(outputs);
        this.fluidInputs = Map.copyOf(fluidInputs);
        this.fluidOutputs = Map.copyOf(fluidOutputs);
        this.completion = Objects.requireNonNull(completion);
        this.rollback = Objects.requireNonNull(rollback);
    }

    public synchronized void tick(long deltaTicks) {
        if (isTerminal()) return;
        if (deltaTicks < 0) throw new IllegalArgumentException("Elapsed ticks cannot be negative");
        if (!machine.isAvailable()) {
            state = ProcessState.STALLED;
            diagnostic = machine.isMultiblock() && !machine.isFormed()
                    ? "Machine structure is not formed"
                    : "Machine is unavailable";
            return;
        }
        if (energy > 0 && machine.getEffectiveVoltageTier().ordinal() < requiredVoltage.ordinal()) {
            state = ProcessState.STALLED;
            diagnostic = "Machine supports %s; process requires %s"
                    .formatted(machine.getEffectiveVoltageTier(), requiredVoltage);
            return;
        }
        long nextElapsedTicks = deltaTicks >= durationTicks - elapsedTicks
                ? durationTicks : elapsedTicks + deltaTicks;
        if (energy > 0) {
            if (!Energy.supportsVoltage(requiredVoltage)) {
                state = ProcessState.STALLED;
                diagnostic = "Waiting for %s voltage".formatted(requiredVoltage);
                return;
            }
            long nextEnergyConsumed = proportionalEnergy(energy, nextElapsedTicks, durationTicks);
            long energyDue = nextEnergyConsumed - energyConsumed;
            int elapsedPowerTicks = (int) Math.max(1, Math.min(Integer.MAX_VALUE, deltaTicks));
            if (!Energy.consumeForProcess(energyDue, requiredVoltage, elapsedPowerTicks, machine)) {
                state = ProcessState.STALLED;
                diagnostic = "Waiting for stored EU or network transfer capacity";
                return;
            }
            energyConsumed = nextEnergyConsumed;
        }
        state = ProcessState.RUNNING;
        diagnostic = "Processing";
        elapsedTicks = nextElapsedTicks;
        if (elapsedTicks < durationTicks) return;

        try {
            completion.run();
            state = ProcessState.COMPLETED;
            diagnostic = "Completed";
        } catch (RuntimeException exception) {
            rollback.accept(energyConsumed);
            state = ProcessState.FAILED;
            diagnostic = "Completion failed: " + exception.getMessage();
        }
    }

    public synchronized boolean cancel() {
        if (isTerminal()) return false;
        rollback.accept(energyConsumed);
        state = ProcessState.CANCELLED;
        diagnostic = "Cancelled; reserved inputs and consumed energy refunded";
        return true;
    }

    public synchronized boolean isTerminal() {
        return state == ProcessState.COMPLETED || state == ProcessState.FAILED || state == ProcessState.CANCELLED;
    }

    public String getId() { return id; }
    public String getRecipeName() { return recipeName; }
    public Machine getMachine() { return machine; }
    public long getDurationTicks() { return durationTicks; }
    public long getStartedAtEpochMillis() { return startedAtEpochMillis; }
    public long getParallel() { return parallel; }
    public long getEnergy() { return energy; }
    public long getEnergyConsumed() { synchronized (this) { return energyConsumed; } }
    public Map<Item, Integer> getInputs() { return inputs; }
    public Map<Item, Integer> getOutputs() { return outputs; }
    public Map<Fluid, Long> getFluidInputs() { return fluidInputs; }
    public Map<Fluid, Long> getFluidOutputs() { return fluidOutputs; }
    public synchronized long getElapsedTicks() { return elapsedTicks; }
    public synchronized long getRemainingTicks() { return Math.max(0, durationTicks - elapsedTicks); }
    public synchronized ProcessState getState() { return state; }
    public synchronized String getDiagnostic() { return diagnostic; }
    public synchronized int getProgressPercent() { return (int) (100L * elapsedTicks / durationTicks); }

    private static long proportionalEnergy(long totalEnergy, long elapsedTicks, long durationTicks) {
        return BigInteger.valueOf(totalEnergy).multiply(BigInteger.valueOf(elapsedTicks))
                .divide(BigInteger.valueOf(durationTicks)).longValueExact();
    }
}
