package de.stevee.greggame.domain.machine;

import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RecipeRegistry;
import de.stevee.greggame.domain.process.GameProcess;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.process.ProcessState;
import de.stevee.greggame.domain.state.GameStateLock;

import java.util.HashSet;
import java.util.Set;

public final class PassiveProcessing {
    private static final Set<GameProcess> AUTOMATIC = new HashSet<>();
    private static int ticks;

    private PassiveProcessing() {}

    public static boolean supports(Machine machine, Recipe recipe) {
        return recipe != null && machine.getRole() == MachineRole.PRODUCTION
                && recipe.getRequiredMachine() != Machines.NONE && recipe.matchesMachine(machine);
    }

    public static void configure(Machine machine, Recipe recipe) {
        synchronized (GameStateLock.LOCK) {
            if (machine == null || !machine.isInstance() || MachineRegistry.instanceById(machine.id()) != machine
                    || machine.getRole() != MachineRole.PRODUCTION
                    || recipe != null && !supports(machine, recipe)) {
                throw new IllegalArgumentException("Select a supported recipe on an owned production machine");
            }
            machine.restoreRepeatRecipe(recipe == null ? "" : recipe.id());
        }
    }

    public static void tick() {
        synchronized (GameStateLock.LOCK) {
            boolean retryIdle = ++ticks >= 5;
            if (retryIdle) ticks = 0;
            ItemLogistics.tick();
            Set<Machine> finished = new HashSet<>();
            for (var process : AUTOMATIC) {
                if (process.getState() == ProcessState.COMPLETED) finished.add(process.getMachine());
            }
            if (!retryIdle && finished.isEmpty()) return;
            var active = ProcessManager.getInstance().getActive();
            AUTOMATIC.retainAll(active);
            Set<Machine> busy = new HashSet<>();
            for (var process : active) busy.add(process.getMachine());
            var machines = MachineRegistry.allInstances();
            if (retryIdle) SteamSupply.tick(machines);
            FluidLogistics.supply(machines, busy, machine -> retryIdle || finished.contains(machine));
            for (Machine machine : machines) {
                if (!retryIdle && !finished.contains(machine)) continue;
                String id = machine.getRepeatRecipeId();
                if (id.isEmpty() || busy.contains(machine)) continue;
                Recipe recipe = RecipeRegistry.get(id);
                if (!supports(machine, recipe)) continue;
                Recipe.RepeatAttempt attempt = recipe.attemptRepeatedBatch(machine);
                if (attempt.process() != null) AUTOMATIC.add(attempt.process());
                ProductionStatistics.reportRepeatAttempt(machine, attempt.blocker());
            }
        }
    }

    public static boolean isAutomatic(GameProcess process) {
        synchronized (GameStateLock.LOCK) { return AUTOMATIC.contains(process); }
    }

    public static boolean hasManualProcesses() {
        synchronized (GameStateLock.LOCK) {
            return ProcessManager.getInstance().getActive().stream().anyMatch(process -> !AUTOMATIC.contains(process));
        }
    }

    public static void cancelRunningBatches() {
        synchronized (GameStateLock.LOCK) {
            for (GameProcess process : AUTOMATIC) ProcessManager.getInstance().cancel(process);
            AUTOMATIC.clear();
        }
    }
}
