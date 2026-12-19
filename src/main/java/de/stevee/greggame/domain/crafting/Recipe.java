package de.stevee.greggame.domain.crafting;

import static de.stevee.greggame.shared.util.StreamLists.toReadOnlyList;

import de.stevee.greggame.domain.fluid.Fluid;
import de.stevee.greggame.domain.fluid.FluidRegistry;
import de.stevee.greggame.domain.fluid.FluidTank;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.ItemBuffer;
import de.stevee.greggame.domain.item.ItemStack;
import de.stevee.greggame.domain.item.ItemRegistry;
import de.stevee.greggame.domain.item.Tool;
import de.stevee.greggame.domain.crafting.modifier.ModifierStats;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.MachineCatalog;
import de.stevee.greggame.domain.machine.MachineRegistry;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.material.Material;
import de.stevee.greggame.domain.material.MaterialFormTag;
import de.stevee.greggame.domain.process.GameProcess;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import de.stevee.greggame.application.service.GameMessages;
import de.stevee.greggame.domain.state.GameStateLock;
import lombok.Getter;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import static de.stevee.greggame.domain.machine.Machines.NONE;

public class Recipe {
    private static final AtomicLong NEXT_PROCESS_ID = new AtomicLong();

    private final HashMap<Item, Integer> ingredients = new HashMap<>();
    private final HashMap<Item, Integer> products = new HashMap<>();
    private final Map<Tool, Progression.Tier> requiredTools = new HashMap<>();
    private final Map<Tool, Progression.Tier> toolOutputTiers = new HashMap<>();
    private final Map<Fluid, Long> fluidIngredients = new LinkedHashMap<>();
    private final Map<Fluid, Long> fluidProducts = new LinkedHashMap<>();
    @Getter
    private final String id;
    @Getter
    private long requiredEnergy;
    @Getter
    private long craftDurationTicks;
    @Getter
    private Machine requiredMachine = NONE;
    private Machine selectedMachine;
    @Getter
    private Energy.VF requiredVoltage = Energy.VF.ULV;
    @Getter
    private int maximumParallel = Integer.MAX_VALUE;
    private String category = "General";
    private final String displayName;
    private RealismTier realismTier = RealismTier.TIER_1;
    @Getter
    private boolean immutable;
    @Getter
    private String requiredUnlockKey;
    private int requiredCoilTemperature;
    private int requiredDevelopmentTier = 1;
    @Getter
    private boolean resourceExtraction;

    public Recipe(String id) {
        this.id = Objects.requireNonNull(id);
        this.displayName = id;
        ContentBootstrap.initialize();
        RecipeRegistry.registerProgrammatic(this);
    }

    private Recipe(Builder builder) {
        id = builder.id;
        ingredients.putAll(builder.itemInputs);
        products.putAll(builder.itemOutputs);
        fluidIngredients.putAll(builder.fluidInputs);
        fluidProducts.putAll(builder.fluidOutputs);
        requiredTools.putAll(builder.requiredTools);
        toolOutputTiers.putAll(builder.toolOutputTiers);
        category = builder.category;
        displayName = builder.displayName == null ? builder.id : builder.displayName;
        realismTier = builder.realismTier;
        requiredMachine = builder.machine;
        requiredVoltage = builder.voltage;
        requiredEnergy = builder.voltage == Energy.VF.ULV ? 0
                : Math.multiplyExact(builder.energyPerTick, builder.durationTicks);
        craftDurationTicks = builder.durationTicks;
        maximumParallel = builder.maximumParallel;
        requiredUnlockKey = builder.unlockKey;
        requiredCoilTemperature = builder.requiredCoilTemperature;
        requiredDevelopmentTier = builder.requiredDevelopmentTier;
        resourceExtraction = builder.resourceExtraction;
    }

    private static Map<Fluid, Long> multiplyFluids(Map<Fluid, Long> values, long multiplier) {
        Map<Fluid, Long> result = new LinkedHashMap<>();
        values.forEach((fluid, amount) -> result.put(fluid, Math.multiplyExact(amount, multiplier)));
        return result;
    }

    public Plan getPlan() {
        synchronized (GameStateLock.LOCK) {
            return planForAvailableMachine(CraftMultiplier.MAXIMUM);
        }
    }

    public Plan getPlan(long parallelLimit) {
        synchronized (GameStateLock.LOCK) {
            return planForAvailableMachine(parallelLimit);
        }
    }

    public Plan getPlan(Machine machine) {
        synchronized (GameStateLock.LOCK) {
            return createPlan(resolveMachineInstance(machine), CraftMultiplier.MAXIMUM);
        }
    }

    public Plan getPlan(Machine machine, long parallelLimit) {
        synchronized (GameStateLock.LOCK) {
            return createPlan(resolveMachineInstance(machine), parallelLimit);
        }
    }

    private Machine resolveMachineInstance(Machine machine) {
        if (machine == null || machine == NONE) return machine;
        if (machine.isInstance()) {
            return machine.getDefinition().getOwnedInstance(machine.getInstanceNumber()) == machine
                    ? machine : null;
        }
        return machine.getOwnedInstances().stream()
                .filter(Machine::isAvailable)
                .max(machinePreference())
                .orElse(machine);
    }

    private Plan createPlan(Machine machine, long parallelLimit) {
        return createPlan(machine, parallelLimit, false, false);
    }

    private Plan createPlan(Machine machine, long parallelLimit, boolean repeating) {
        return createPlan(machine, parallelLimit, repeating, false);
    }

    private Plan createPlan(Machine machine, long parallelLimit, boolean repeating, boolean factoryBuffer) {
        if (parallelLimit < 1) {
            return Plan.invalid("Requested multiplier must be from 1 to " + CraftMultiplier.MAXIMUM,
                    AvailabilityStatus.INVALID);
        }
        String lock = progressionLock();
        if (lock != null) return Plan.invalid("Progression locked: " + lock, AvailabilityStatus.LOCKED);
        if (!resourceExtraction && ingredients.isEmpty() && fluidIngredients.isEmpty()
                || products.isEmpty() && fluidProducts.isEmpty()) {
            return Plan.invalid("Recipe needs inputs and outputs", AvailabilityStatus.INVALID);
        }
        if (machine != null && machine.isProductionPaused()) {
            return Plan.invalid("Production paused on " + machine.displayName(), AvailabilityStatus.MACHINE);
        }
        if (machine == null || !machine.isAvailable()) {
            String reason = machine != null && machine.isMultiblock() && !machine.isFormed()
                    ? "Machine structure is not formed" : requiredMachine.getName() + " is unavailable";
            return Plan.invalid(reason, AvailabilityStatus.MACHINE);
        }
        FluidTank fluidTank = machine.getFluidTank();
        if ((!fluidIngredients.isEmpty() || !fluidProducts.isEmpty()) && fluidTank.capacity() == 0) {
            return Plan.invalid("Machine has no fluid tank", AvailabilityStatus.MACHINE);
        }
        if (requiredMachine != NONE && !matchesMachine(machine)) {
            return Plan.invalid("Requires machine: " + requiredMachine.getName(), AvailabilityStatus.MACHINE);
        }
        if (machine.getDevelopmentTier() < requiredDevelopmentTier) {
            return Plan.invalid("Requires " + requiredMachine.displayName() + " development tier " + requiredDevelopmentTier,
                    AvailabilityStatus.MACHINE);
        }
        String operationUnlock = machine.getOperationUnlockKey();
        if (operationUnlock != null && QuestService.getInstance().isUnlocked(operationUnlock)) {
            return Plan.invalid("Progression locked: " + operationUnlock, AvailabilityStatus.LOCKED);
        }
        if (requiredCoilTemperature > 0 && machine.getHeatingCoilTemperature() < requiredCoilTemperature) {
            return Plan.invalid("Requires heating coils at " + requiredCoilTemperature
                    + " C or hotter; installed temperature is " + machine.getHeatingCoilTemperature() + " C",
                    AvailabilityStatus.MACHINE);
        }
        if (machine.getEffectiveVoltageTier().ordinal() < requiredVoltage.ordinal()) {
            return Plan.invalid("Requires %s or better power; machine is %s"
                    .formatted(requiredVoltage, machine.getEffectiveVoltageTier()),
                    AvailabilityStatus.MACHINE_OR_VOLTAGE);
        }
        if (requiredEnergy > 0 && !Energy.supportsVoltage(requiredVoltage)) {
            return Plan.invalid("No %s voltage source is connected to the energy network"
                    .formatted(requiredVoltage), AvailabilityStatus.POWER);
        }
        ItemBuffer buffer = factoryBuffer ? machine.getItemInputBuffer() : null;
        for (Map.Entry<Tool, Progression.Tier> requirement : requiredTools.entrySet()) {
            Tool tool = requirement.getKey();
            int available = buffer == null ? tool.getAvailableQuantity() : buffer.available(tool);
            if (available < 1) {
                return Plan.invalid("Insufficient %s".formatted(tool.name), AvailabilityStatus.RESOURCES);
            }
            if (tool.getProgressionTier().ordinal() < requirement.getValue().ordinal()) {
                return Plan.invalid("%s requires an Omni Tool tier of %s or better"
                        .formatted(id, requirement.getValue()), AvailabilityStatus.TOOL_TIER);
            }
        }
        for (Item output : products.keySet()) {
            if (output instanceof Tool tool && !toolOutputTiers.containsKey(tool)) {
                return Plan.invalid("Tool output tier is not configured for " + id,
                        AvailabilityStatus.INVALID);
            }
        }
        for (Item input : ingredients.keySet()) {
            if (!(input instanceof Tool sourceTool)) continue;
            for (Map.Entry<Tool, Progression.Tier> output : toolOutputTiers.entrySet()) {
                if (sourceTool.getProgressionTier().ordinal() > output.getValue().ordinal()) {
                    return Plan.invalid("Tool tier downgrade is not allowed (%s to %s)"
                            .formatted(sourceTool.getProgressionTier(), output.getValue()),
                            AvailabilityStatus.TOOL_TIER);
                }
            }
        }

        ModifierStats stats = machine.getModifierStats();
        Map<Item, Integer> perCraftInputs;
        Map<Item, Integer> perCraftOutputs;
        Map<Fluid, Long> perCraftFluidInputs;
        Map<Fluid, Long> perCraftFluidOutputs;
        long energyPerCraft;
        try {
            perCraftInputs = getModifiedIngredients(stats);
            perCraftOutputs = new HashMap<>(products);
            perCraftFluidInputs = new LinkedHashMap<>(fluidIngredients);
            perCraftFluidOutputs = new LinkedHashMap<>(fluidProducts);
            energyPerCraft = getModifiedEnergy(stats);
        } catch (ArithmeticException exception) {
            return Plan.invalid("Recipe quantities exceed supported limits", AvailabilityStatus.INVALID);
        }

        long parallel = parallelLimit;
        String limitingCondition = "";
        String resourceFailure = null;
        for (Map.Entry<Item, Integer> input : perCraftInputs.entrySet()) {
            int available = buffer == null ? input.getKey().getAvailableQuantity() : buffer.available(input.getKey());
            long resourceParallel = available / input.getValue();
            if (resourceParallel < parallel) {
                parallel = resourceParallel;
                limitingCondition = "Insufficient %s for the requested quantity (%d available)"
                        .formatted(input.getKey().name, available);
            }
            if (available < input.getValue()) {
                resourceFailure = "Insufficient %s (%d / %d)"
                        .formatted(input.getKey().name, available, input.getValue());
            }
        }
        for (Map.Entry<Item, Integer> output : perCraftOutputs.entrySet()) {
            if (buffer == null) {
                int capacity = output.getKey().getAvailableOutputCapacity();
                long outputParallel = capacity / output.getValue();
                if (outputParallel < parallel) {
                    parallel = outputParallel;
                    limitingCondition = "Output capacity for %s supports at most %d parallel"
                            .formatted(output.getKey().name, outputParallel);
                }
                if (capacity < output.getValue()) {
                    resourceFailure = "No output capacity for %s".formatted(output.getKey().name);
                }
            }
        }
        if (buffer != null && !perCraftOutputs.isEmpty()) {
            long outputPerCraft = 0;
            try {
                for (int amount : perCraftOutputs.values()) outputPerCraft = Math.addExact(outputPerCraft, amount);
            } catch (ArithmeticException exception) {
                return Plan.invalid("Item output quantities exceed supported limits", AvailabilityStatus.INVALID);
            }
            long capacity = machine.getItemOutputBuffer().availableCapacity();
            long outputParallel = capacity / outputPerCraft;
            if (outputParallel < parallel) {
                parallel = outputParallel;
                limitingCondition = "Machine item buffer supports at most %d parallel outputs".formatted(outputParallel);
            }
            if (capacity < outputPerCraft) resourceFailure = "No output capacity in machine item buffer";
        }
        for (Map.Entry<Fluid, Long> input : perCraftFluidInputs.entrySet()) {
            long available = fluidTank.available(input.getKey());
            long fluidParallel = available / input.getValue();
            if (fluidParallel < parallel) {
                parallel = fluidParallel;
                limitingCondition = "Insufficient %s (%d / %d mB)"
                        .formatted(input.getKey().displayName(), available, input.getValue());
            }
            if (available < input.getValue()) {
                resourceFailure = "Insufficient %s (%d / %d mB)"
                        .formatted(input.getKey().displayName(), available, input.getValue());
            }
        }
        if (!perCraftFluidOutputs.isEmpty()) {
            long outputPerCraft = 0;
            try {
                for (long quantity : perCraftFluidOutputs.values()) {
                    outputPerCraft = Math.addExact(outputPerCraft, quantity);
                }
            } catch (ArithmeticException exception) {
                return Plan.invalid("Fluid output quantities exceed supported limits",
                        AvailabilityStatus.INVALID);
            }
            long capacity = fluidTank.availableCapacity();
            long fluidParallel = capacity / outputPerCraft;
            if (fluidParallel < parallel) {
                parallel = fluidParallel;
                limitingCondition = "Fluid output capacity supports at most %d parallel".formatted(fluidParallel);
            }
            if (capacity < outputPerCraft) resourceFailure = "No fluid output capacity";
        }
        int baseBatchLimit = baseBatchLimit(machine, repeating);
        long stored = energyPerCraft > 0 ? Energy.getStored() : 0;
        BatchTiming timing = batchTiming(machine, stats, energyPerCraft, baseBatchLimit, Math.max(1, parallel), stored);
        long powerParallel = timing.powerParallel(stored);
        if (powerParallel < 1) {
            long draw = timing.energyPerTick();
            String reason = draw > timing.powerLimit()
                    ? "Recipe needs %d EU/t; network limit is %d EU/t".formatted(draw, timing.powerLimit())
                    : "Insufficient Energy for the first process tick (%d / %d EU)".formatted(stored, draw);
            return Plan.invalid(reason, AvailabilityStatus.POWER);
        }
        int batchLimit = timing.batchLimit(baseBatchLimit);
        if (batchLimit < parallel) {
            parallel = batchLimit;
            limitingCondition = "Batch limit on " + machine.displayName() + " is " + batchLimit;
        }
        if (powerParallel < parallel) {
            parallel = powerParallel;
            limitingCondition = "Available EU and amperage support at most " + powerParallel + " parallel";
        }
        if (parallel <= 0) {
            String reason = resourceFailure == null ? "No parallel operations available" : resourceFailure;
            AvailabilityStatus status = resourceFailure != null
                    && (resourceFailure.startsWith("No output capacity")
                    || resourceFailure.startsWith("No fluid output capacity"))
                    ? AvailabilityStatus.OUTPUT_BLOCKED
                    : resourceFailure == null ? AvailabilityStatus.INVALID : AvailabilityStatus.RESOURCES;
            return Plan.invalid(reason, status);
        }

        try {
            Map<Item, Integer> inputs = multiply(perCraftInputs, parallel);
            Map<Item, Integer> outputs = multiply(perCraftOutputs, parallel);
            Map<Fluid, Long> fluidInputs = multiplyFluids(perCraftFluidInputs, parallel);
            Map<Fluid, Long> fluidOutputs = multiplyFluids(perCraftFluidOutputs, parallel);
            long totalEnergy = Math.multiplyExact(timing.energy(), parallel);
            return new Plan(true, "", machine, parallel, totalEnergy,
                    timing.ticks(), inputs, outputs, fluidInputs, fluidOutputs, limitingCondition,
                    timing.voltage(), timing.levels(), batchLimit - baseBatchLimit, AvailabilityStatus.READY);
        } catch (ArithmeticException exception) {
            return Plan.invalid("Parallel recipe totals exceed supported limits", AvailabilityStatus.INVALID);
        }
    }

    private BatchTiming batchTiming(Machine machine, ModifierStats stats, long energy, int baseBatchLimit,
                                    long requested, long stored) {
        long duration = getModifiedDuration(stats);
        if (energy > 0) duration = Math.max(1, duration);
        int temperatureAdvantage = requiredCoilTemperature == 0 ? 0
                : Math.max(0, machine.getHeatingCoilTemperature() - requiredCoilTemperature);
        for (int steps = temperatureAdvantage / 900; steps > 0; steps--) {
            if (energy > 0) energy = Math.max(1, energy - energy / 20);
        }
        var timing = new BatchTiming(duration, duration, energy, requiredVoltage, 0,
                energy == 0 ? 0 : machine.getMaxPowerPerTick(requiredVoltage));
        if (energy == 0 || !machine.isOverclockingEnabled()) return timing;
        BatchTiming best = timing;
        boolean perfect = machine.hasPerfectOverclocking();
        for (int steps = perfect ? 0 : temperatureAdvantage / 1_800; steps > 0; steps--) {
            var next = timing.overclock(machine, timing.voltage(), 2, 2, false);
            if (next == null) break;
            timing = next;
            best = best.prefer(timing, baseBatchLimit, requested, stored);
        }
        Energy.VF[] tiers = Energy.VF.values();
        int maximumTier = Math.min(machine.getEffectiveVoltageTier().ordinal(), Energy.getAvailableTier().ordinal());
        while (timing.voltage().ordinal() < maximumTier) {
            var next = timing.overclock(machine, tiers[timing.voltage().ordinal() + 1],
                    perfect ? 4 : 2, perfect ? 1 : 4, perfect);
            if (next == null) break;
            timing = next;
            best = best.prefer(timing, baseBatchLimit, requested, stored);
        }
        int ampBoost = Math.max(perfect ? 2 : 1, machine.getAmperageMultiplier());
        for (int boost = ampBoost; boost > 1; boost /= 2) {
            var next = timing.overclock(machine, timing.voltage(), 2, perfect ? 1 : 2, perfect);
            if (next == null) break;
            timing = next;
            best = best.prefer(timing, baseBatchLimit, requested, stored);
        }
        return best;
    }

    private record BatchTiming(long ticks, double exactTicks, long energy, Energy.VF voltage, int levels,
                               long powerLimit) {
        private BatchTiming overclock(Machine machine, Energy.VF nextVoltage, int speedFactor, int energyFactor,
                                      boolean roundUp) {
            if (energy > Long.MAX_VALUE / energyFactor) return null;
            long nextEnergy = energy * energyFactor;
            long nextTicks = Math.max(1, roundUp ? ceilDiv(ticks, speedFactor) : ticks / speedFactor);
            long nextPowerLimit = machine.getMaxPowerPerTick(nextVoltage);
            if (ceilDiv(nextEnergy, nextTicks) > nextPowerLimit) return null;
            return new BatchTiming(nextTicks, exactTicks / speedFactor, nextEnergy, nextVoltage, levels + 1,
                    nextPowerLimit);
        }

        private int batchLimit(int baseLimit) {
            return exactTicks > 0 && exactTicks < 1
                    ? (int) Math.min(Integer.MAX_VALUE, baseLimit / exactTicks) : baseLimit;
        }

        private long energyPerTick() {
            return energy == 0 ? 0 : ceilDiv(energy, ticks);
        }

        private long powerParallel(long stored) {
            if (energy == 0) return Long.MAX_VALUE;
            long draw = energyPerTick();
            return Math.min(Long.MAX_VALUE / energy, Math.min(powerLimit, stored) / draw);
        }

        private BatchTiming prefer(BatchTiming next, int baseLimit, long requested, long stored) {
            long available = Math.min(requested, Math.min(batchLimit(baseLimit), powerParallel(stored)));
            long nextAvailable = Math.min(requested, Math.min(next.batchLimit(baseLimit), next.powerParallel(stored)));
            if (nextAvailable != available) return nextAvailable > available ? next : this;
            return next.ticks() < ticks ? next : this;
        }
    }

    private int baseBatchLimit(Machine machine, boolean repeating) {
        int batchLimit = getMachineBatchLimit(machine);
        return repeating ? Math.min(batchLimit, machine.developmentBatchMultiplier()) : batchLimit;
    }

    public int getRepeatFluidSupplyBatchLimit(Machine machine) {
        return fluidSupplyBatchLimit(machine, CraftMultiplier.MAXIMUM, true);
    }

    public int getFluidSupplyBatchLimit(Machine machine, long requested) {
        return fluidSupplyBatchLimit(machine, requested, false);
    }

    private int fluidSupplyBatchLimit(Machine machine, long requested, boolean repeating) {
        synchronized (GameStateLock.LOCK) {
            int baseLimit = baseBatchLimit(machine, repeating);
            var stats = machine.getModifierStats();
            long stored = Energy.getStored();
            var timing = batchTiming(machine, stats, getModifiedEnergy(stats), baseLimit, requested, stored);
            long maximum = Math.min(timing.batchLimit(baseLimit), Math.max(1, timing.powerParallel(stored)));
            var tank = machine.getFluidTank();
            long capacity = tank.availableCapacity();
            long output = 0;
            for (long amount : fluidProducts.values()) {
                if (amount > capacity - output) return 0;
                output += amount;
            }
            int lower = 0;
            int upper = (int) Math.min(requested, maximum);
            while (lower < upper) {
                int batches = (int) (((long) lower + upper + 1) / 2);
                if (canSupplyFluidBatch(tank, capacity, output, batches)) lower = batches;
                else upper = batches - 1;
            }
            return lower;
        }
    }

    private boolean canSupplyFluidBatch(FluidTank tank, long capacity, long output, int batches) {
        if (output > capacity / batches) return false;
        long room = capacity - output * batches;
        for (var input : fluidIngredients.entrySet()) {
            long stocked = tank.available(input.getKey());
            if (input.getValue() > (room + stocked) / batches) return false;
            room -= Math.max(0, input.getValue() * batches - stocked);
        }
        return true;
    }

    public int getMachineBatchLimit(Machine machine) {
        if (machine.getDefinition() == NONE) return maximumParallel;
        long recipeLimit = maximumParallel;
        if (maximumParallel > 1 && machine.isMultiblock()) {
            recipeLimit += Math.max(0, machine.getMaxParallel() - machine.getDefinition().getMaxParallel());
        }
        long limit = Math.min(machine.getMaxParallel(), recipeLimit);
        int multiplier = machine.developmentBatchMultiplier();
        return multiplier == 1 ? (int) limit : (int) Math.min(1_000_000L, limit * multiplier);
    }

    public void craft() {
        start(CraftMultiplier.MAXIMUM);
    }

    public GameProcess start(long parallelLimit) {
        if (parallelLimit < 1) {
            throw new IllegalArgumentException("Craft quantity must be from 1 to " + CraftMultiplier.MAXIMUM);
        }
        synchronized (GameStateLock.LOCK) {
            Plan plan = planForAvailableMachine(parallelLimit);
            if (!plan.craftable()) {
                log(plan.reason());
                return null;
            }
            return startPlanned(plan);
        }
    }

    /** Runs on this owned instance, even when another machine of the same type is available. */
    public GameProcess startOnMachine(Machine machine, long parallelLimit) {
        return startOnMachine(machine, parallelLimit, false);
    }

    public GameProcess startOnMachineExactly(Machine machine, long quantity) {
        return startOnMachine(machine, quantity, true);
    }

    private GameProcess startOnMachine(Machine machine, long parallelLimit, boolean exact) {
        synchronized (GameStateLock.LOCK) {
            if (machine == null || !machine.isInstance() || !matchesMachine(machine)) {
                throw new IllegalArgumentException("Select an owned machine that supports this recipe");
            }
            Plan plan = getPlan(machine, parallelLimit);
            if (!plan.craftable()) throw new IllegalStateException(plan.reason());
            if (exact && plan.parallel() != parallelLimit) {
                throw new IllegalStateException(quantityFailure(plan, parallelLimit));
            }
            return startPlanned(plan);
        }
    }

    private GameProcess startPlanned(Plan plan) {
        return startPlanned(plan, true);
    }

    public GameProcess startRepeatedBatch(Machine machine) {
        return attemptRepeatedBatch(machine).process();
    }

    public RepeatAttempt attemptRepeatedBatch(Machine machine) {
        synchronized (GameStateLock.LOCK) {
            Plan plan = getRepeatPlan(machine);
            if (!plan.craftable()) return new RepeatAttempt(null, plan.reason());
            GameProcess process = startPlanned(plan, false, true);
            return new RepeatAttempt(process, process == null ? "Inputs or output capacity changed" : "");
        }
    }

    public record RepeatAttempt(GameProcess process, String blocker) { }

    public Plan getRepeatPlan(Machine machine) {
        synchronized (GameStateLock.LOCK) {
            return createPlan(resolveMachineInstance(machine), CraftMultiplier.MAXIMUM, true, true);
        }
    }

    private GameProcess startPlanned(Plan plan, boolean showNotice) {
        return startPlanned(plan, showNotice, false);
    }

    private GameProcess startPlanned(Plan plan, boolean showNotice, boolean factoryBuffer) {
        Machine machine = plan.machine();
        ItemBuffer inputBuffer = factoryBuffer ? machine.getItemInputBuffer() : null;
        ItemBuffer outputBuffer = factoryBuffer ? machine.getItemOutputBuffer() : null;
        Map<Item, Integer> reservedInputs = new LinkedHashMap<>();
        Map<Item, Integer> reservedOutputs = new LinkedHashMap<>();
        Map<Fluid, Long> reservedFluidInputs = new LinkedHashMap<>();
        Map<Fluid, Long> reservedFluidOutputs = new LinkedHashMap<>();
        for (Map.Entry<Item, Integer> input : plan.inputs().entrySet()) {
            boolean reserved = inputBuffer == null ? input.getKey().reserveInput(input.getValue())
                    : inputBuffer.reserveInput(input.getKey(), input.getValue());
            if (!reserved) {
                releaseItemReservations(inputBuffer, outputBuffer, reservedInputs, reservedOutputs);
                log("Inputs changed before the recipe could start");
                return null;
            }
            reservedInputs.put(input.getKey(), input.getValue());
        }
        for (Map.Entry<Item, Integer> output : plan.outputs().entrySet()) {
            boolean reserved = outputBuffer == null ? output.getKey().reserveOutput(output.getValue())
                    : outputBuffer.reserveOutput(output.getKey(), output.getValue());
            if (!reserved) {
                releaseItemReservations(inputBuffer, outputBuffer, reservedInputs, reservedOutputs);
                log("Output capacity changed before the recipe could start");
                return null;
            }
            reservedOutputs.put(output.getKey(), output.getValue());
        }
        assert machine != null;
        FluidTank fluidTank = machine.getFluidTank();
        for (Map.Entry<Fluid, Long> input : plan.fluidInputs().entrySet()) {
            if (!fluidTank.reserveInput(input.getKey(), input.getValue())) {
                releaseReservations(inputBuffer, outputBuffer, reservedInputs, reservedOutputs, fluidTank,
                        reservedFluidInputs, reservedFluidOutputs);
                log("Fluid inputs changed before the recipe could start");
                return null;
            }
            reservedFluidInputs.put(input.getKey(), input.getValue());
        }
        for (Map.Entry<Fluid, Long> output : plan.fluidOutputs().entrySet()) {
            if (!fluidTank.reserveOutput(output.getKey(), output.getValue())) {
                releaseReservations(inputBuffer, outputBuffer, reservedInputs, reservedOutputs, fluidTank,
                        reservedFluidInputs, reservedFluidOutputs);
                log("Fluid output capacity changed before the recipe could start");
                return null;
            }
            reservedFluidOutputs.put(output.getKey(), output.getValue());
        }
        AtomicBoolean settled = new AtomicBoolean();
        java.util.function.LongConsumer rollback = consumedEnergy -> {
            synchronized (GameStateLock.LOCK) {
                if (!settled.compareAndSet(false, true)) return;
                releaseReservations(inputBuffer, outputBuffer, reservedInputs, reservedOutputs, fluidTank,
                        reservedFluidInputs, reservedFluidOutputs);
                Energy.add(consumedEnergy);
            }
        };
        Runnable completion = () -> {
            synchronized (GameStateLock.LOCK) {
                if (settled.get()) throw new IllegalStateException("Recipe reservation was already settled");
                if (inputBuffer == null) {
                    reservedInputs.forEach(Item::commitInput);
                    reservedOutputs.forEach(Item::commitOutput);
                } else {
                    reservedInputs.forEach(inputBuffer::commitInput);
                    reservedOutputs.forEach(outputBuffer::commitOutput);
                }
                reservedFluidInputs.forEach(fluidTank::commitInput);
                reservedFluidOutputs.forEach(fluidTank::commitOutput);
                settled.set(true);
                QuestService.getInstance().recordRecipeCompleted(id, machine, plan.outputs(),
                        plan.totalEnergy());
            }
        };
        String processId = "%s on %s #%d".formatted(id, machine.getName(), NEXT_PROCESS_ID.incrementAndGet());
        GameProcess process = new GameProcess(
                processId, id, machine, plan.durationTicks(), plan.parallel(), plan.totalEnergy(),
                plan.operatingVoltage(), plan.inputs(), plan.outputs(), plan.fluidInputs(), plan.fluidOutputs(),
                completion, rollback);
        ProcessManager.getInstance().add(process);
        if (showNotice) log("Started %s on %s: %d EU, %d parallel, %d ticks"
                .formatted(id, machine.name, plan.totalEnergy(), plan.parallel(), plan.durationTicks()));
        return process;
    }

    public GameProcess startWithMultiplier(long multiplier) {
        if (multiplier < 1) {
            throw new IllegalArgumentException("Craft multiplier must be from 1 to " + CraftMultiplier.MAXIMUM);
        }
        synchronized (GameStateLock.LOCK) {
            Plan plan = planForAvailableMachine(multiplier);
            if (!plan.craftable()) {
                log(plan.reason());
                return null;
            }
            if (plan.parallel() < multiplier) {
                log(quantityFailure(plan, multiplier));
                return null;
            }
            return startPlanned(plan);
        }
    }

    private String quantityFailure(Plan plan, long requested) {
        return "Cannot craft ×%,d %s (maximum ×%,d). %s".formatted(
                requested, displayName(), plan.parallel(), plan.limitingCondition()).stripTrailing();
    }

    private Plan planForAvailableMachine(long limit) {
        Machine preferred = resolveMachineInstance(selectedMachine);
        Plan preferredPlan = preferred == null ? null : createPlan(preferred, limit);
        if (preferredPlan != null && preferredPlan.craftable() && preferredPlan.parallel() == limit) {
            return preferredPlan;
        }
        if (requiredMachine == NONE) {
            return preferredPlan != null && preferredPlan.craftable() ? preferredPlan : createPlan(NONE, limit);
        }

        Plan best = preferredPlan != null && preferredPlan.craftable() ? preferredPlan : null;
        Plan failure = preferredPlan != null && !preferredPlan.craftable() ? preferredPlan : null;
        for (Machine candidate : MachineRegistry.allInstances()) {
            if (candidate == preferred || !matchesMachine(candidate)) continue;
            Plan plan = createPlan(candidate, limit);
            if (!plan.craftable()) {
                if (failure == null || plan.availabilityStatus() != AvailabilityStatus.MACHINE
                        && failure.availabilityStatus() == AvailabilityStatus.MACHINE) failure = plan;
                continue;
            }
            if (best == null || plan.parallel() > best.parallel()
                    || plan.parallel() == best.parallel() && best.machine() != preferred
                    && plan.durationTicks() < best.durationTicks()) best = plan;
        }
        if (best != null) return best;
        return failure == null ? createPlan(null, limit) : failure;
    }

    private Comparator<Machine> machinePreference() {
        return Comparator.comparingInt((Machine candidate) ->
                        requiredCoilTemperature > 0
                                && candidate.getHeatingCoilTemperature() >= requiredCoilTemperature ? 1 : 0)
                .thenComparingInt(Machine::getHeatingCoilTemperature)
                .thenComparingInt(candidate -> candidate.getMaxParallel()
                        + candidate.getEffectiveVoltageTier().ordinal());
    }

    public Machine getPlanningMachine() {
        synchronized (GameStateLock.LOCK) {
            Machine available = planForAvailableMachine(1).machine();
            if (available != null) return available;
            Machine preferred = resolveMachineInstance(selectedMachine);
            if (preferred != null && preferred.isAvailable() && matchesMachine(preferred)) return preferred;
            return MachineRegistry.allInstances().stream().filter(Machine::isAvailable)
                    .filter(this::matchesMachine).max(machinePreference()).orElse(requiredMachine);
        }
    }

    public Map<Item, Integer> getModifiedIngredients(ModifierStats stats) {
        HashMap<Item, Integer> result = new HashMap<>();
        double multiplier = stats.getInputMultiplier();
        for (Map.Entry<Item, Integer> entry : ingredients.entrySet()) {
            int amount = Math.max(1, Math.toIntExact((long) Math.ceil(entry.getValue() * multiplier)));
            result.merge(entry.getKey(), amount, Math::addExact);
        }
        return result;
    }

    public long getModifiedEnergy(ModifierStats stats) {
        return Math.max(0, Math.round(requiredEnergy * stats.getEnergyMultiplier() + stats.getEnergyConstant()));
    }

    public long getModifiedDuration(ModifierStats stats) {
        if (craftDurationTicks <= 0) return 0;
        return Math.max(1, Math.round(craftDurationTicks * stats.getSpeedMultiplier()));
    }

    private static Map<Item, Integer> multiply(Map<Item, Integer> values, long multiplier) {
        Map<Item, Integer> result = new LinkedHashMap<>();
        values.forEach((item, amount) -> result.put(item,
                Math.toIntExact(Math.multiplyExact((long) amount, multiplier))));
        return result;
    }

    private static long ceilDiv(long amount, long divisor) {
        return amount / divisor + (amount % divisor == 0 ? 0 : 1);
    }

    private static void releaseReservations(Map<Item, Integer> inputs, Map<Item, Integer> outputs) {
        inputs.forEach(Item::releaseInput);
        outputs.forEach(Item::releaseOutput);
    }

    private static void releaseReservations(Map<Item, Integer> inputs, Map<Item, Integer> outputs,
                                            FluidTank tank, Map<Fluid, Long> fluidInputs,
                                            Map<Fluid, Long> fluidOutputs) {
        releaseReservations(inputs, outputs);
        fluidInputs.forEach(tank::releaseInput);
        fluidOutputs.forEach(tank::releaseOutput);
    }

    private static void releaseReservations(ItemBuffer inputBuffer, ItemBuffer outputBuffer,
                                            Map<Item, Integer> inputs, Map<Item, Integer> outputs,
                                            FluidTank tank, Map<Fluid, Long> fluidInputs,
                                            Map<Fluid, Long> fluidOutputs) {
        releaseItemReservations(inputBuffer, outputBuffer, inputs, outputs);
        fluidInputs.forEach(tank::releaseInput);
        fluidOutputs.forEach(tank::releaseOutput);
    }

    private static void releaseItemReservations(ItemBuffer inputBuffer, ItemBuffer outputBuffer,
                                                Map<Item, Integer> inputs, Map<Item, Integer> outputs) {
        if (inputBuffer == null) releaseReservations(inputs, outputs);
        else {
            inputs.forEach(inputBuffer::releaseInput);
            outputs.forEach(outputBuffer::releaseOutput);
        }
    }

    private static void log(String message) {
        GameMessages.publish(message);
    }

    public Recipe addItem(ItemStack stack) {
        Objects.requireNonNull(stack, "Recipe item input is missing");
        ensureMutable();
        if (stack.quantity() > 0) ingredients.merge(stack.item(), stack.quantity(), Math::addExact);
        return this;
    }

    public Recipe addOutput(ItemStack stack) {
        Objects.requireNonNull(stack, "Recipe item output is missing");
        ensureMutable();
        products.merge(stack.item(), stack.quantity(), Math::addExact);
        return this;
    }

    public Recipe requireTool(Tool tool, Progression.Tier tier) {
        ensureMutable();
        requiredTools.put(Objects.requireNonNull(tool), Objects.requireNonNull(tier));
        return this;
    }

    public Recipe setToolOutputTier(Tool tool, Progression.Tier tier) {
        ensureMutable();
        Objects.requireNonNull(tool);
        Objects.requireNonNull(tier);
        if (!products.containsKey(tool)) throw new IllegalArgumentException("Tool must be a recipe output");
        if (tool.getProgressionTier() != tier) {
            throw new IllegalArgumentException("Tool output item tier must match the recipe result tier");
        }
        toolOutputTiers.put(tool, tier);
        return this;
    }

    public Map<Tool, Progression.Tier> getToolOutputTiers() { return Map.copyOf(toolOutputTiers); }
    public Map<Tool, Progression.Tier> getRequiredTools() { return Map.copyOf(requiredTools); }
    public Map<Fluid, Long> getFluidIngredients() { return Map.copyOf(fluidIngredients); }
    public Map<Fluid, Long> getFluidProducts() { return Map.copyOf(fluidProducts); }

    public Recipe requireMachine(Machine machine) {
        ensureMutable();
        requiredMachine = machine == null ? NONE : machine.getDefinition();
        return this;
    }
    public Machine getSelectedMachine() {
        synchronized (GameStateLock.LOCK) { return selectedMachine; }
    }
    public void setSelectedMachine(Machine machine) {
        synchronized (GameStateLock.LOCK) { selectedMachine = machine; }
    }
    public Recipe setCraftDurationTicks(long durationTicks) {
        ensureMutable();
        craftDurationTicks = Math.max(0, durationTicks);
        return this;
    }
    public Recipe setRequiredEnergy(long energy) {
        ensureMutable();
        requiredEnergy = Math.max(0, energy);
        return this;
    }
    public Recipe setRequiredVoltage(Energy.VF voltage) {
        ensureMutable();
        requiredVoltage = Objects.requireNonNull(voltage);
        return this;
    }
    public Recipe setMaximumParallel(int parallel) {
        ensureMutable();
        if (parallel < 1) throw new IllegalArgumentException("Maximum parallel must be positive");
        maximumParallel = parallel;
        return this;
    }

    public boolean isProgressionUnlocked() { return Progression.isRecipeUnlocked(this); }
    private String progressionLock() { return Progression.recipeLock(this); }

    public HashMap<Item, Integer> getIngredients() {
        return new HashMap<>(ingredients);
    }
    public HashMap<Item, Integer> getProducts() {
        return new HashMap<>(products);
    }

    private void ensureMutable() {
        if (immutable) {
            throw new IllegalStateException("Registered recipe definitions are immutable");
        }
    }

    public String displayName() {
        if (products.size() == 1) {
            Item output = products.keySet().iterator().next();
            if (output instanceof Machine machine) return machine.displayName();
        }
        return displayName;
    }

    public Readiness getReadiness() { return getReadiness(null); }

    public Readiness getReadiness(Machine machine) {
        if (RecipeRegistry.get(id) != this
                || MachineRegistry.get(requiredMachine.id()) != requiredMachine
                || ingredients.keySet().stream().anyMatch(item -> ItemRegistry.get(item.id()) != item)
                || products.keySet().stream().anyMatch(item -> ItemRegistry.get(item.id()) != item)
                || fluidIngredients.keySet().stream().anyMatch(fluid -> FluidRegistry.get(fluid.id()) != fluid)
                || fluidProducts.keySet().stream().anyMatch(fluid -> FluidRegistry.get(fluid.id()) != fluid)
                || requiredTools.keySet().stream().anyMatch(tool -> ItemRegistry.get(tool.id()) != tool)) {
            return new Readiness(Status.INVALID, "Recipe or content reference is not registered", null);
        }

        Plan plan = machine == null ? getPlan(1) : getPlan(machine, 1);
        if (plan.craftable()) return new Readiness(Status.READY, "", plan);
        String reason = plan.reason();
        Status status = switch (plan.availabilityStatus()) {
            case READY -> Status.READY;
            case RESOURCES -> Status.MISSING_INPUTS;
            case MACHINE, MACHINE_OR_VOLTAGE -> Status.MISSING_MACHINE;
            case POWER -> Status.INSUFFICIENT_ENERGY;
            case TOOL_TIER -> Status.MISSING_REQUIREMENT;
            case OUTPUT_BLOCKED -> Status.OUTPUT_BLOCKED;
            case LOCKED -> Status.LOCKED;
            case INVALID, UNAVAILABLE -> Status.INVALID;
        };
        return new Readiness(status, reason, plan);
    }

    @Override public String toString() { return displayName(); }

    public String id() { return id; }

    public String category() { return category; }
    public RealismTier realismTier() { return realismTier; }
    public Map<Item, Integer> itemInputs() { return Map.copyOf(ingredients); }
    public Map<Item, Integer> itemOutputs() { return Map.copyOf(products); }
    public Map<Fluid, Long> fluidInputs() { return Map.copyOf(fluidIngredients); }
    public Map<Fluid, Long> fluidOutputs() { return Map.copyOf(fluidProducts); }
    public long energyPerTick() {
        int ticks = durationTicks();
        return ticks == 0 ? 0 : requiredEnergy / ticks + (requiredEnergy % ticks == 0 ? 0 : 1);
    }
    public int durationTicks() {
        return Math.toIntExact(craftDurationTicks);
    }

    public Machine machine() { return requiredMachine; }

    public boolean matchesMachine(Machine machine) {
        return machine != null && (machine == requiredMachine || machine.getDefinition() == requiredMachine
                || machine.canPerformFamilyOf(requiredMachine));
    }

    public boolean commissions(Machine machine) {
        return machine != null && requiredEnergy > 0 && matchesMachine(machine)
                && requiredVoltage == machine.getDefinition().getVoltageTier();
    }
    public Energy.VF voltage() { return requiredVoltage; }

    public String unlockKey() { return requiredUnlockKey; }
    public int requiredCoilTemperature() { return requiredCoilTemperature; }
    public int requiredDevelopmentTier() { return requiredDevelopmentTier; }
    public Map<Tool, Progression.Tier> requiredTools() { return getRequiredTools(); }

    void freeze() { immutable = true; }

    public static Builder builder(String id) { return new Builder(id, Progression.Tier.ULV); }

    public static Builder builder(String id, Progression.Tier tier) { return new Builder(id, tier); }

    public static int durationTicks(long durationTicks) {
        if (durationTicks < 1) throw new IllegalArgumentException("Recipe duration must be positive");
        return Math.toIntExact(durationTicks);
    }

    // Keeps authored EU/t values stable while recipe durations migrate from milliseconds to ticks.
    public static int legacyPowerTicks(long durationTicks) {
        if (durationTicks < 1) throw new IllegalArgumentException("Recipe duration must be positive");
        return Math.toIntExact(durationTicks / 50 + (durationTicks % 50 == 0 ? 0 : 1));
    }

    public static long euPerTickFromTotalEnergy(long totalEnergy, int durationTicks) {
        if (totalEnergy < 0) throw new IllegalArgumentException("Recipe energy cannot be negative");
        if (durationTicks < 1) throw new IllegalArgumentException("Recipe duration must be positive");
        if (totalEnergy == 0) return 0;
        return totalEnergy / durationTicks + (totalEnergy % durationTicks == 0 ? 0 : 1);
    }

    /** GTNH-style recipe rate: ULV is free; LV starts at 32 EU/t and each tier is 4x. */
    public static long euPerTick(Progression.Tier tier) {
        Objects.requireNonNull(tier, "tier");
        return tier == Progression.Tier.ULV ? 0 : 1L << (tier.ordinal() * 2 + 3);
    }

    public static List<ItemStack> inputs(ItemStack... stacks) { return List.of(stacks); }
    public static List<ItemStack> outputs(ItemStack... stacks) { return List.of(stacks); }

    public static final class Builder {
        private final String id;
        private final LinkedHashMap<Item, Integer> itemInputs = new LinkedHashMap<>();
        private final LinkedHashMap<Item, Integer> itemOutputs = new LinkedHashMap<>();
        private final LinkedHashMap<Fluid, Long> fluidInputs = new LinkedHashMap<>();
        private final LinkedHashMap<Fluid, Long> fluidOutputs = new LinkedHashMap<>();
        private final LinkedHashMap<Tool, Progression.Tier> requiredTools = new LinkedHashMap<>();
        private final LinkedHashMap<Tool, Progression.Tier> toolOutputTiers = new LinkedHashMap<>();
        private String category = "General";
        private String displayName;
        private RealismTier realismTier = RealismTier.TIER_1;
        private long energyPerTick;
        private int durationTicks;
        private Machine machine = Machines.NONE;
        private Energy.VF voltage = Energy.VF.ULV;
        private CraftingMethod method = CraftingMethod.HAND;
        private final Progression.Tier minimumMaterialTier;
        private int maximumParallel = Integer.MAX_VALUE;
        private String unlockKey;
        private int requiredCoilTemperature;
        private int requiredDevelopmentTier = 1;
        private boolean energySet;
        private boolean durationSet;
        private boolean resourceExtraction;

        private Builder(String id, Progression.Tier minimumMaterialTier) {
            this.minimumMaterialTier = minimumMaterialTier;
            if (id == null || id.isBlank()) throw new IllegalArgumentException("Recipe ID is required");
            this.id = id;
        }

        public Builder input(ItemStack stack) {
            Objects.requireNonNull(stack, id + ": item input is missing");
            addItem(itemInputs, stack.item(), stack.quantity(), "input");
            return this;
        }

        public Builder resourceExtraction() {
            resourceExtraction = true;
            return this;
        }

        public Builder displayName(String displayName) {
            if (displayName == null || displayName.isBlank()) {
                throw new IllegalArgumentException(id + ": display name is required");
            }
            this.displayName = displayName;
            return this;
        }

        public Builder input(MaterialFormTag tag, Material material, int quantity) {
            return input(Objects.requireNonNull(tag, id + ": material tag is missing").get(material).getAmount(quantity));
        }

        public Builder input(Fluid fluid, long milliBuckets) {
            addFluid(fluidInputs, fluid, milliBuckets, "fluid input");
            return this;
        }

        public Builder fluidInput(Fluid fluid, long milliBuckets) {
            return input(fluid, milliBuckets);
        }

        public Builder output(ItemStack stack) {
            Objects.requireNonNull(stack, id + ": item output is missing");
            addItem(itemOutputs, stack.item(), stack.quantity(), "output");
            if (stack.item() instanceof Tool tool) toolOutputTiers.putIfAbsent(tool, tool.getProgressionTier());
            return this;
        }

        public Builder output(MaterialFormTag tag, Material material, int quantity) {
            return output(Objects.requireNonNull(tag, id + ": material tag is missing").get(material).getAmount(quantity));
        }

        public Builder output(Fluid fluid, long milliBuckets) {
            addFluid(fluidOutputs, fluid, milliBuckets, "fluid output");
            return this;
        }

        public Builder fluidOutput(Fluid fluid, long milliBuckets) {
            return output(fluid, milliBuckets);
        }

        private void addItem(Map<Item, Integer> destination, Item item, int quantity, String kind) {
            if (item == null || ItemRegistry.get(item.id()) != item) {
                throw new IllegalArgumentException(id + ": " + kind + " must reference a registered canonical item");
            }
            if (quantity < 1) throw new IllegalArgumentException(id + ": " + kind + " quantity must be positive");
            destination.merge(item, quantity, (first, second) -> {
                try {
                    return Math.addExact(first, second);
                } catch (ArithmeticException exception) {
                    throw new IllegalArgumentException(id + ": combined " + kind + " quantity overflows", exception);
                }
            });
        }

        private void addFluid(Map<Fluid, Long> destination, Fluid fluid, long quantity, String kind) {
            if (fluid == null || FluidRegistry.get(fluid.id()) != fluid) {
                throw new IllegalArgumentException(id + ": " + kind + " must reference a registered canonical fluid");
            }
            if (quantity < 1) throw new IllegalArgumentException(id + ": " + kind + " in mB must be positive");
            destination.merge(fluid, quantity, (first, second) -> {
                try {
                    return Math.addExact(first, second);
                } catch (ArithmeticException exception) {
                    throw new IllegalArgumentException(id + ": combined " + kind + " quantity overflows", exception);
                }
            });
        }

        public Builder energy(long euPerTick) {
            if (euPerTick < 0) throw new IllegalArgumentException(id + ": energy in EU/t cannot be negative");
            energyPerTick = euPerTick;
            energySet = true;
            return this;
        }

        public Builder duration(int ticks) {
            if (ticks < 1) throw new IllegalArgumentException(id + ": duration must be at least one tick");
            durationTicks = ticks;
            durationSet = true;
            return this;
        }

        public Builder machine(Machine machine) {
            if (machine == null) {
                throw new IllegalArgumentException(id + ": required machine must be registered");
            }
            Machine definition = machine.getDefinition();
            if (MachineRegistry.get(definition.id()) != definition) {
                throw new IllegalArgumentException(id + ": required machine must be registered");
            }
            this.machine = definition;
            this.method = definition == Machines.NONE ? CraftingMethod.HAND : CraftingMethod.MACHINE;
            return this;
        }

        public Builder voltage(Energy.VF voltage) {
            this.voltage = Objects.requireNonNull(voltage, id + ": required voltage is missing");
            return this;
        }

        public Builder tier(Progression.Tier tier) {
            return voltage(Objects.requireNonNull(tier, id + ": progression tier is missing").getVoltage());
        }

        public Builder category(String category) {
            if (category == null || category.isBlank()) {
                throw new IllegalArgumentException(id + ": recipe category is required");
            }
            this.category = category;
            return this;
        }

        public Builder realismTier(RealismTier realismTier) {
            this.realismTier = Objects.requireNonNull(realismTier, id + ": realism tier is missing");
            return this;
        }

        public Builder parallel(int maximumParallel) {
            if (maximumParallel < 1) throw new IllegalArgumentException(id + ": parallel limit must be positive");
            this.maximumParallel = maximumParallel;
            return this;
        }

        public Builder unlock(String unlockKey) {
            if (unlockKey == null || unlockKey.isBlank()) {
                throw new IllegalArgumentException(id + ": progression unlock key is required");
            }
            this.unlockKey = unlockKey;
            return this;
        }

        public Builder coilTemperature(int temperature) {
            if (temperature < 1) throw new IllegalArgumentException(id + ": coil temperature must be positive");
            if (!machine.hasHeatingCoils()) {
                throw new IllegalArgumentException(id + ": coil temperature requires a machine with heating coils");
            }
            requiredCoilTemperature = temperature;
            return this;
        }

        public Builder developmentTier(int tier) {
            if (!machine.supportsDevelopmentTier(tier)) {
                throw new IllegalArgumentException(id + ": development tier is unavailable on " + machine.id());
            }
            requiredDevelopmentTier = tier;
            return this;
        }

        public void requireTool(Tool tool, Progression.Tier tier) {
            if (tool == null || ItemRegistry.get(tool.id()) != tool) {
                throw new IllegalArgumentException(id + ": tool requirement must be canonical");
            }
            requiredTools.put(tool, Objects.requireNonNull(tier));
        }

        public void toolOutput(Tool tool, Progression.Tier tier) {
            if (!itemOutputs.containsKey(tool)) {
                throw new IllegalArgumentException(id + ": tool output must be declared before its tier");
            }
            if (tool.getProgressionTier() != tier) {
                throw new IllegalArgumentException(id + ": tool output tier does not match the item definition");
            }
            toolOutputTiers.put(tool, tier);
        }

        public Recipe build() {
            if (itemOutputs.isEmpty() && fluidOutputs.isEmpty()) {
                throw new IllegalArgumentException(id + ": at least one output is required");
            }
            if (itemInputs.isEmpty() && fluidInputs.isEmpty() && !resourceExtraction) {
                throw new IllegalArgumentException(id + ": at least one input is required");
            }
            if (resourceExtraction && (machine == Machines.NONE || voltage == Energy.VF.ULV || energyPerTick <= 0
                    || !itemInputs.isEmpty())) {
                throw new IllegalArgumentException(id + ": extraction requires a powered machine and no item inputs");
            }
            if (!energySet) throw new IllegalArgumentException(id + ": energy(EU/t) must be specified; use energy(0) for free recipes");
            if (!durationSet) throw new IllegalArgumentException(id + ": duration(ticks) must be specified");

            boolean supportsRecipeVoltage = MachineCatalog.supportsVoltage(machine, voltage);
            if (!supportsRecipeVoltage) {
                throw new IllegalArgumentException(id + ": required machine voltage is below recipe voltage");
            }
            if (method == CraftingMethod.HAND && machine != Machines.NONE
                    || method == CraftingMethod.MACHINE && machine == Machines.NONE) {
                throw new IllegalArgumentException(id + ": crafting method conflicts with its machine requirement");
            }
            if (minimumMaterialTier != null
                    && voltage.ordinal() < minimumMaterialTier.getVoltage().ordinal()) {
                throw new IllegalArgumentException(id + ": recipe voltage is below its minimum material tier");
            }
            for (Tool tool : itemOutputs.keySet().stream().filter(Tool.class::isInstance)
                    .map(Tool.class::cast).collect(toReadOnlyList())) {
                if (!toolOutputTiers.containsKey(tool)) {
                    throw new IllegalArgumentException(id + ": tool output " + tool.id() + " needs a result tier");
                }
            }
            return new Recipe(this);
        }
    }

    public enum CraftingMethod { HAND, MACHINE }

    public record Plan(boolean craftable, String reason, Machine machine, long parallel,
                            long totalEnergy, long durationTicks, Map<Item, Integer> inputs,
                            Map<Item, Integer> outputs, Map<Fluid, Long> fluidInputs,
                            Map<Fluid, Long> fluidOutputs, String limitingCondition,
                            Energy.VF operatingVoltage, int overclockLevels, int subTickParallelBonus,
                            AvailabilityStatus availabilityStatus) {
        public Plan {
            inputs = Map.copyOf(inputs);
            outputs = Map.copyOf(outputs);
            fluidInputs = Map.copyOf(fluidInputs);
            fluidOutputs = Map.copyOf(fluidOutputs);
            limitingCondition = limitingCondition == null ? "" : limitingCondition;
            Objects.requireNonNull(availabilityStatus);
        }

        public long requiredAmperage() {
            return totalEnergy == 0 ? 0 : ceilDiv(ceilDiv(totalEnergy, durationTicks), operatingVoltage.getVoltage());
        }

        private static Plan invalid(String reason, AvailabilityStatus status) {
            return new Plan(false, reason, null, 0, 0, 0,
                    Map.of(), Map.of(), Map.of(), Map.of(), "", Energy.VF.ULV, 0, 0, status);
        }
    }

    public enum AvailabilityStatus {
        READY, RESOURCES, MACHINE, MACHINE_OR_VOLTAGE, POWER, TOOL_TIER, OUTPUT_BLOCKED, LOCKED, INVALID, UNAVAILABLE
    }

    public enum Status {
        READY("[READY]"),
        MISSING_INPUTS("[MISSING INPUTS]"),
        MISSING_MACHINE("[MISSING MACHINE]"),
        INSUFFICIENT_ENERGY("[INSUFFICIENT ENERGY]"),
        LOCKED("[LOCKED]"),
        MISSING_REQUIREMENT("[MISSING REQUIREMENT]"),
        OUTPUT_BLOCKED("[OUTPUT BLOCKED]"),
        INVALID("[INVALID]");

        private final String label;
        Status(String label) { this.label = label; }
        public String label() { return label; }
    }

    public record Readiness(Status status, String reason, Plan plan) {
        public Readiness {
            Objects.requireNonNull(status, "Readiness status is required");
            reason = reason == null ? "" : reason;
        }

        public boolean ready() { return status == Status.READY; }
    }
}
