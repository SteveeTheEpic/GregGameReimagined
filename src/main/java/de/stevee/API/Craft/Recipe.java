package de.stevee.API.Craft;

import de.stevee.API.Fluid.Fluid;
import de.stevee.API.Fluid.FluidRegistry;
import de.stevee.API.Fluid.FluidTank;
import de.stevee.API.Items.Item;
import de.stevee.API.Items.ItemRegistry;
import de.stevee.API.Items.Tool;
import de.stevee.API.Craft.Modifier.ModifierStats;
import de.stevee.API.Energy.Energy;
import de.stevee.API.Machine.Machine;
import de.stevee.API.Machine.MachineCatalog;
import de.stevee.API.Machine.MachineRegistry;
import de.stevee.API.Machine.Machines;
import de.stevee.API.Material.Material;
import de.stevee.API.Material.MaterialFormTag;
import de.stevee.API.Process.GameProcess;
import de.stevee.API.Process.ProcessManager;
import de.stevee.API.services.QuestService;
import de.stevee.API.Progression.Progression.Tier;
import de.stevee.API.Progression.Progression;
import de.stevee.API.Registry.ContentBootstrap;
import de.stevee.API.Render.UI.UI;
import de.stevee.API.State.GameStateLock;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import static de.stevee.API.Machine.Machines.NONE;

public class Recipe {
    private static final AtomicLong NEXT_PROCESS_ID = new AtomicLong();

    private final HashMap<Item, Integer> ingredients = new HashMap<>();
    private final HashMap<Item, Integer> products = new HashMap<>();
    private final Map<Tool, Progression.Tier> requiredTools = new HashMap<>();
    private final Map<Tool, Progression.Tier> toolOutputTiers = new HashMap<>();
    private final Map<Fluid, Long> fluidIngredients = new LinkedHashMap<>();
    private final Map<Fluid, Long> fluidProducts = new LinkedHashMap<>();
    private final String id;
    private long requiredEnergy;
    private long craftDurationTicks;
    private Machine requiredMachine = NONE;
    private Machine selectedMachine;
    private Energy.VF requiredVoltage = Energy.VF.ULV;
    private int maximumParallel = Integer.MAX_VALUE;
    private String category = "General";
    private String displayName;
    private RealismTier realismTier = RealismTier.TIER_1;
    private CraftingMethod method = CraftingMethod.HAND;
    private Progression.Tier minimumMaterialTier;
    private long energyPerTick;
    private boolean immutable;
    private String requiredUnlockKey;
    private int requiredCoilTemperature;
    private String errorMsg = "This doesn't exist!";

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
        method = builder.method;
        minimumMaterialTier = builder.minimumMaterialTier;
        energyPerTick = builder.voltage == Energy.VF.ULV ? 0 : builder.energyPerTick;
        requiredEnergy = Math.multiplyExact(energyPerTick, builder.durationTicks);
        craftDurationTicks = builder.durationTicks;
        maximumParallel = builder.maximumParallel;
        requiredUnlockKey = builder.unlockKey;
        requiredCoilTemperature = builder.requiredCoilTemperature;
    }

    private static Map<Fluid, Long> multiplyFluids(Map<Fluid, Long> values, long multiplier) {
        Map<Fluid, Long> result = new LinkedHashMap<>();
        values.forEach((fluid, amount) -> result.put(fluid, Math.multiplyExact(amount, multiplier)));
        return result;
    }

    public Plan getPlan() {
        synchronized (GameStateLock.LOCK) {
            return createPlan(selectMachine(), CraftMultiplier.MAXIMUM);
        }
    }

    public Plan getPlan(long parallelLimit) {
        synchronized (GameStateLock.LOCK) {
            return createPlan(selectMachine(), parallelLimit);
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
        if (parallelLimit < 1 || parallelLimit > CraftMultiplier.MAXIMUM) {
            return Plan.invalid("Requested multiplier must be from 1 to " + CraftMultiplier.MAXIMUM,
                    AvailabilityStatus.INVALID);
        }
        String lock = progressionLock();
        if (lock != null) return Plan.invalid("Progression locked: " + lock, AvailabilityStatus.LOCKED);
        if (ingredients.isEmpty() && fluidIngredients.isEmpty()
                || products.isEmpty() && fluidProducts.isEmpty()) {
            return Plan.invalid("Recipe needs inputs and outputs", AvailabilityStatus.INVALID);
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
        if (requiredMachine != NONE && machine != requiredMachine
                && machine.getDefinition() != requiredMachine
                && !machine.canPerformFamilyOf(requiredMachine)) {
            return Plan.invalid("Requires machine: " + requiredMachine.getName(), AvailabilityStatus.MACHINE);
        }
        String operationUnlock = machine.getOperationUnlockKey();
        if (operationUnlock != null && !QuestService.getInstance().isUnlocked(operationUnlock)) {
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
        for (Map.Entry<Tool, Progression.Tier> requirement : requiredTools.entrySet()) {
            Tool tool = requirement.getKey();
            if (tool.getAvailableQuantity() < 1) {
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
        if (maximumParallel < parallel) {
            parallel = maximumParallel;
            limitingCondition = "Recipe parallel limit is " + maximumParallel;
        }
        if (machine.getMaxParallel() < parallel) {
            parallel = machine.getMaxParallel();
            limitingCondition = "Machine parallel limit is " + machine.getMaxParallel();
        }
        long duration = getModifiedDuration(stats);
        if (requiredCoilTemperature > 0) {
            int temperatureAdvantage = Math.max(0, machine.getHeatingCoilTemperature() - requiredCoilTemperature);
            int energyDiscountSteps = temperatureAdvantage / 900;
            for (int i = 0; i < energyDiscountSteps; i++) {
                if (energyPerCraft > 0) energyPerCraft = Math.max(1, energyPerCraft - energyPerCraft / 20);
            }
        }
        Energy.VF operatingVoltage = requiredVoltage;
        int overclockLevels = 0;
        if (energyPerCraft > 0 && machine.isOverclockingEnabled()) {
            if (requiredCoilTemperature > 0) {
                int temperatureAdvantage = Math.max(0,
                        machine.getHeatingCoilTemperature() - requiredCoilTemperature);
                int perfectOverclocks = temperatureAdvantage / 1_800;
                for (int i = 0; i < perfectOverclocks && duration >= 2; i++) {
                    try {
                        energyPerCraft = Math.multiplyExact(energyPerCraft, 2);
                    } catch (ArithmeticException exception) {
                        return Plan.invalid("Perfect overclock energy requirement exceeds supported limits",
                                AvailabilityStatus.INVALID);
                    }
                    duration = Math.max(1, duration / 2);
                    overclockLevels++;
                }
            }
            int maximumTier = Math.min(machine.getEffectiveVoltageTier().ordinal(),
                    Energy.getAvailableTier().ordinal());
            while (operatingVoltage.ordinal() < maximumTier && duration >= 2) {
                try {
                    energyPerCraft = Math.multiplyExact(energyPerCraft, 4);
                } catch (ArithmeticException exception) {
                    return Plan.invalid("Overclocked energy requirement exceeds supported limits",
                            AvailabilityStatus.INVALID);
                }
                duration = Math.max(1, duration / 2);
                operatingVoltage = Energy.VF.values()[operatingVoltage.ordinal() + 1];
                overclockLevels++;
            }
        }
        long energyPerCraftTick = 0;
        if (energyPerCraft > 0) {
            energyPerCraftTick = ceilDiv(energyPerCraft, duration);
            long machinePowerLimit = machine.getMaxPowerPerTick(operatingVoltage);
            long networkLimit = Math.min(Energy.getMaxDrawPerTick(operatingVoltage), machinePowerLimit);
            if (energyPerCraftTick > networkLimit) {
                return Plan.invalid("Recipe needs %d EU/t; network limit is %d EU/t"
                        .formatted(energyPerCraftTick, networkLimit), AvailabilityStatus.POWER);
            }
            long powerParallel = Math.min(networkLimit / energyPerCraftTick,
                    Energy.getStored() / energyPerCraftTick);
            if (powerParallel < 1) {
                return Plan.invalid("Insufficient Energy for the first process tick (%d / %d EU)"
                        .formatted(Energy.getStored(), energyPerCraftTick), AvailabilityStatus.POWER);
            }
            if (powerParallel < parallel) {
                parallel = powerParallel;
                limitingCondition = "Available energy and voltage support at most " + powerParallel + " parallel";
            }
        }
        String resourceFailure = null;
        for (Map.Entry<Item, Integer> input : perCraftInputs.entrySet()) {
            int available = input.getKey().getAvailableQuantity();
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
        if (parallel <= 0) {
            String reason = resourceFailure == null ? errorMsg : resourceFailure;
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
            long totalEnergy = Math.multiplyExact(energyPerCraft, parallel);
            return new Plan(true, "", machine, parallel, totalEnergy,
                    duration, inputs, outputs, fluidInputs, fluidOutputs, limitingCondition,
                    operatingVoltage, overclockLevels, AvailabilityStatus.READY);
        } catch (ArithmeticException exception) {
            return Plan.invalid("Parallel recipe totals exceed supported limits", AvailabilityStatus.INVALID);
        }
    }

    public void craft() {
        start(CraftMultiplier.MAXIMUM);
    }

    public GameProcess start(long parallelLimit) {
        if (parallelLimit < 1 || parallelLimit > CraftMultiplier.MAXIMUM) {
            throw new IllegalArgumentException("Craft quantity must be from 1 to " + CraftMultiplier.MAXIMUM);
        }
        synchronized (GameStateLock.LOCK) {
            Machine machine = selectMachine();
            Plan plan = getPlan(machine, parallelLimit);
            if (!plan.craftable()) {
                log(plan.reason());
                return null;
            }
            selectedMachine = machine;

            Map<Item, Integer> reservedInputs = new LinkedHashMap<>();
            Map<Item, Integer> reservedOutputs = new LinkedHashMap<>();
            Map<Fluid, Long> reservedFluidInputs = new LinkedHashMap<>();
            Map<Fluid, Long> reservedFluidOutputs = new LinkedHashMap<>();
            for (Map.Entry<Item, Integer> input : plan.inputs().entrySet()) {
                if (!input.getKey().reserveInput(input.getValue())) {
                    releaseReservations(reservedInputs, reservedOutputs);
                    log("Inputs changed before the recipe could start");
                    return null;
                }
                reservedInputs.put(input.getKey(), input.getValue());
            }
            for (Map.Entry<Item, Integer> output : plan.outputs().entrySet()) {
                if (!output.getKey().reserveOutput(output.getValue())) {
                    releaseReservations(reservedInputs, reservedOutputs);
                    log("Output capacity changed before the recipe could start");
                    return null;
                }
                reservedOutputs.put(output.getKey(), output.getValue());
            }
            FluidTank fluidTank = machine.getFluidTank();
            for (Map.Entry<Fluid, Long> input : plan.fluidInputs().entrySet()) {
                if (!fluidTank.reserveInput(input.getKey(), input.getValue())) {
                    releaseReservations(reservedInputs, reservedOutputs, fluidTank,
                            reservedFluidInputs, reservedFluidOutputs);
                    log("Fluid inputs changed before the recipe could start");
                    return null;
                }
                reservedFluidInputs.put(input.getKey(), input.getValue());
            }
            for (Map.Entry<Fluid, Long> output : plan.fluidOutputs().entrySet()) {
                if (!fluidTank.reserveOutput(output.getKey(), output.getValue())) {
                    releaseReservations(reservedInputs, reservedOutputs, fluidTank,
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
                    releaseReservations(reservedInputs, reservedOutputs, fluidTank,
                            reservedFluidInputs, reservedFluidOutputs);
                    Energy.add(consumedEnergy);
                }
            };
            Runnable completion = () -> {
                synchronized (GameStateLock.LOCK) {
                    if (settled.get()) throw new IllegalStateException("Recipe reservation was already settled");
                    reservedInputs.forEach(Item::commitInput);
                    reservedOutputs.forEach(Item::commitOutput);
                    reservedFluidInputs.forEach(fluidTank::commitInput);
                    reservedFluidOutputs.forEach(fluidTank::commitOutput);
                    settled.set(true);
                    onCraftCompleted();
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
            log("Started %s on %s: %d EU, %d parallel, %d ticks"
                    .formatted(id, machine.name, plan.totalEnergy(), plan.parallel(), plan.durationTicks()));
            return process;
        }
    }

    public GameProcess startWithMultiplier(long multiplier) {
        if (multiplier < 1 || multiplier > CraftMultiplier.MAXIMUM) {
            throw new IllegalArgumentException("Craft multiplier must be from 1 to " + CraftMultiplier.MAXIMUM);
        }
        synchronized (GameStateLock.LOCK) {
            Machine machine = selectMachine();
            Plan plan = getPlan(machine, multiplier);
            if (!plan.craftable()) {
                log(plan.reason());
                return null;
            }
            if (plan.parallel() < multiplier) {
                log("Cannot craft x%d %s: %s".formatted(multiplier, id,
                        plan.limitingCondition().isBlank()
                                ? "requested quantity is not currently feasible"
                                : plan.limitingCondition()));
                return null;
            }
            return start(multiplier);
        }
    }

    private Machine selectMachine() {
        if (selectedMachine != null) {
            Machine candidate = resolveMachineInstance(selectedMachine);
            if (candidate != null && candidate.isAvailable()
                    && candidate.getEffectiveVoltageTier().ordinal() >= requiredVoltage.ordinal()
                    && (requiredMachine == NONE || candidate == requiredMachine
                    || candidate.getDefinition() == requiredMachine
                    || candidate.canPerformFamilyOf(requiredMachine))) return candidate;
        }
        if (requiredMachine == NONE) return NONE.isAvailable() ? NONE : null;
        return MachineRegistry.all().stream()
                .flatMap(definition -> definition.getOwnedInstances().stream())
                .filter(Machine::isAvailable)
                .filter(machine -> machine.getDefinition() == requiredMachine
                        || machine.canPerformFamilyOf(requiredMachine))
                .filter(machine -> machine.getEffectiveVoltageTier().ordinal() >= requiredVoltage.ordinal())
                .max(machinePreference()).orElse(null);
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
            Machine available = selectMachine();
            return available == null ? requiredMachine : available;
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

    private static void log(String message) {
        UI ui = UI.getINSTANCE();
        if (ui != null) ui.logInfo(message);
    }

    public Recipe addItem(Item item, int quantity) {
        ensureMutable();
        if (item != null && quantity > 0) ingredients.merge(item, quantity, Math::addExact);
        return this;
    }

    public Recipe addOutput(Item item, int quantity) {
        ensureMutable();
        if (item != null && quantity > 0) products.merge(item, quantity, Math::addExact);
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

    public long getRequiredEnergy() { return requiredEnergy; }

    public long getCraftDurationTicks() {
        return craftDurationTicks;
    }
    public Machine getRequiredMachine() { return requiredMachine; }
    public Energy.VF getRequiredVoltage() { return requiredVoltage; }
    public int getMaximumParallel() { return maximumParallel; }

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
    public Recipe inform(String text) { errorMsg = text; return this; }
    public Recipe setCategory(String category) {
        ensureMutable();
        if (category == null || category.isBlank()) throw new IllegalArgumentException("Recipe category is required");
        this.category = category;
        return this;
    }
    public Recipe setRequiredUnlockKey(String requiredUnlockKey) {
        ensureMutable();
        if (requiredUnlockKey == null || requiredUnlockKey.isBlank()) {
            throw new IllegalArgumentException("Unlock key is required");
        }
        this.requiredUnlockKey = requiredUnlockKey;
        return this;
    }
    public String getRequiredUnlockKey() { return requiredUnlockKey; }
    public boolean isProgressionUnlocked() { return Progression.isRecipeUnlocked(this); }
    private String progressionLock() { return Progression.recipeLock(this); }

    protected void onCraftCompleted() { }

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
    public String getId() { return id; }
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
    public long totalEnergy() { return requiredEnergy; }
    public Machine machine() { return requiredMachine; }
    public Energy.VF voltage() { return requiredVoltage; }
    public CraftingMethod method() { return method; }
    public Progression.Tier minimumMaterialTier() { return minimumMaterialTier; }
    public int maximumParallel() { return maximumParallel; }
    public String unlockKey() { return requiredUnlockKey; }
    public int requiredCoilTemperature() { return requiredCoilTemperature; }
    public Map<Tool, Progression.Tier> requiredTools() { return getRequiredTools(); }
    public Map<Tool, Progression.Tier> toolOutputTiers() { return getToolOutputTiers(); }

    void freeze() { immutable = true; }
    public boolean isImmutable() { return immutable; }

    public static Builder builder(String id) { return new Builder(id); }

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

    public static Stack stack(Item item, int quantity) { return new Stack(item, quantity); }
    public static List<Stack> inputs(Stack... stacks) { return List.of(stacks); }
    public static List<Stack> outputs(Stack... stacks) { return List.of(stacks); }

    public record Stack(Item item, int quantity) {
        public Stack {
            if (item == null) throw new IllegalArgumentException("Recipe references a missing item");
            if (quantity < 1) throw new IllegalArgumentException("Recipe quantities must be positive");
        }
    }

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
        private Progression.Tier minimumMaterialTier;
        private int maximumParallel = Integer.MAX_VALUE;
        private String unlockKey;
        private int requiredCoilTemperature;
        private boolean energySet;
        private boolean durationSet;

        private Builder(String id) {
            if (id == null || id.isBlank()) throw new IllegalArgumentException("Recipe ID is required");
            this.id = id;
        }

        public Builder input(Item item, int quantity) {
            addItem(itemInputs, item, quantity, "input");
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
            return input(Objects.requireNonNull(tag, id + ": material tag is missing").get(material), quantity);
        }

        public Builder input(Fluid fluid, long milliBuckets) {
            addFluid(fluidInputs, fluid, milliBuckets, "fluid input");
            return this;
        }

        public Builder fluidInput(Fluid fluid, long milliBuckets) {
            return input(fluid, milliBuckets);
        }

        public Builder output(Item item, int quantity) {
            addItem(itemOutputs, item, quantity, "output");
            if (item instanceof Tool tool) toolOutputTiers.putIfAbsent(tool, tool.getProgressionTier());
            return this;
        }

        public Builder output(MaterialFormTag tag, Material material, int quantity) {
            return output(Objects.requireNonNull(tag, id + ": material tag is missing").get(material), quantity);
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

        public Builder method(CraftingMethod method) {
            this.method = Objects.requireNonNull(method, id + ": crafting method is missing");
            return this;
        }

        public Builder voltage(Energy.VF voltage) {
            this.voltage = Objects.requireNonNull(voltage, id + ": required voltage is missing");
            return this;
        }

        public Builder tier(Progression.Tier tier) {
            return voltage(Objects.requireNonNull(tier, id + ": progression tier is missing").getVoltage());
        }

        public Builder minimumMaterialTier(Progression.Tier tier) {
            minimumMaterialTier = Objects.requireNonNull(tier, id + ": minimum material tier is missing");
            return this;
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
            if (machine != Machines.ELECTRIC_BLAST_FURNACE) {
                throw new IllegalArgumentException(id + ": coil temperature requires the Electric Blast Furnace");
            }
            requiredCoilTemperature = temperature;
            return this;
        }

        public Builder requireTool(Tool tool, Progression.Tier tier) {
            if (tool == null || ItemRegistry.get(tool.id()) != tool) {
                throw new IllegalArgumentException(id + ": tool requirement must be canonical");
            }
            requiredTools.put(tool, Objects.requireNonNull(tier));
            return this;
        }

        public Builder toolOutput(Tool tool, Progression.Tier tier) {
            if (!itemOutputs.containsKey(tool)) {
                throw new IllegalArgumentException(id + ": tool output must be declared before its tier");
            }
            if (tool.getProgressionTier() != tier) {
                throw new IllegalArgumentException(id + ": tool output tier does not match the item definition");
            }
            toolOutputTiers.put(tool, tier);
            return this;
        }

        public Recipe build() {
            if (itemOutputs.isEmpty() && fluidOutputs.isEmpty()) {
                throw new IllegalArgumentException(id + ": at least one output is required");
            }
            if (itemInputs.isEmpty() && fluidInputs.isEmpty()) {
                throw new IllegalArgumentException(id + ": at least one input is required");
            }
            if (!energySet) throw new IllegalArgumentException(id + ": energy(EU/t) must be specified; use energy(0) for free recipes");
            if (!durationSet) throw new IllegalArgumentException(id + ": duration(ticks) must be specified");
            try {
                Math.multiplyExact(energyPerTick, durationTicks);
            } catch (ArithmeticException exception) {
                throw new IllegalArgumentException(id + ": total energy overflows long", exception);
            }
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
                    .map(Tool.class::cast).toList()) {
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
                            Energy.VF operatingVoltage, int overclockLevels,
                            AvailabilityStatus availabilityStatus) {
        public Plan {
            inputs = Map.copyOf(inputs);
            outputs = Map.copyOf(outputs);
            fluidInputs = Map.copyOf(fluidInputs);
            fluidOutputs = Map.copyOf(fluidOutputs);
            limitingCondition = limitingCondition == null ? "" : limitingCondition;
            Objects.requireNonNull(availabilityStatus);
        }
        private static Plan invalid(String reason, AvailabilityStatus status) {
            return new Plan(false, reason, null, 0, 0, 0,
                    Map.of(), Map.of(), Map.of(), Map.of(), "", Energy.VF.ULV, 0, status);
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
