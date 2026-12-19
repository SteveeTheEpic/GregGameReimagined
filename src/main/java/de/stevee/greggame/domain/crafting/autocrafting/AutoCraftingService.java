package de.stevee.greggame.domain.crafting.autocrafting;

import static de.stevee.greggame.shared.util.StreamLists.toReadOnlyList;

import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RecipeRegistry;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.fluid.Fluid;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.ItemRegistry;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.MachineRegistry;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.process.GameProcess;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.process.ProcessState;
import de.stevee.greggame.domain.state.GameStateLock;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.application.service.Service;
import lombok.Getter;

import java.util.*;

public final class AutoCraftingService extends Service {
    private static final AutoCraftingService INSTANCE = new AutoCraftingService();
    private static final long PATTERN_MACHINE_BATCH_LIMIT = 4;
    private final RecipeChainPlanner planner = new RecipeChainPlanner();
    private final LinkedHashMap<String, CraftingPattern> patterns = new LinkedHashMap<>();
    private final LinkedHashMap<String, ProductionRequest> requests = new LinkedHashMap<>();

    private AutoCraftingService() { }

    public static AutoCraftingService getInstance() { return INSTANCE; }

    public boolean isUnlocked() {
        return Items.TitaniumPatternMatrix.getAvailableQuantity() > 0
                && QuestService.getInstance().hasUnlock("automation.patterns");
    }

    public List<CraftingPattern> getPatterns() {
        synchronized (GameStateLock.LOCK) { return List.copyOf(patterns.values()); }
    }

    public List<ProductionRequest> getRequests() {
        synchronized (GameStateLock.LOCK) { return List.copyOf(requests.values()); }
    }

    public CraftingPattern createPattern(String name) {
        synchronized (GameStateLock.LOCK) {
            requireUnlocked();
            if (Items.BlankPattern.getAvailableQuantity() < 1) {
                throw new IllegalStateException("A Blank Crafting Pattern is required");
            }
            Items.BlankPattern.subQuantity(1);
            String id = UUID.randomUUID().toString();
            CraftingPattern pattern = new CraftingPattern(id, name, "", 0, List.of());
            patterns.put(id, pattern);
            return pattern;
        }
    }

    public CraftingPattern configure(String patternId, String customName, Recipe selectedRecipe, long quantity) {
        synchronized (GameStateLock.LOCK) {
            requireUnlocked();
            CraftingPattern pattern = requirePattern(patternId);
            if (pattern.getFormatVersion() != CraftingPattern.FORMAT_VERSION) {
                throw new RecipeChainPlanner.PlanException("Unsupported pattern format version "
                        + pattern.getFormatVersion());
            }
            if (selectedRecipe == null || selectedRecipe.getProducts().isEmpty()) {
                throw new IllegalArgumentException("Select a recipe with an output before configuring a pattern");
            }
            if (!selectedRecipe.isProgressionUnlocked()) {
                throw new IllegalStateException("That recipe is locked by progression");
            }
            Item target = selectedRecipe.getProducts().keySet().stream()
                    .min(Comparator.comparing(item -> item.name, String.CASE_INSENSITIVE_ORDER))
                    .orElseThrow();
            RecipeChainPlanner.Plan plan = planner.plan(target.name, quantity, selectedRecipe.getId());
            List<String> chain = plan.steps().stream().map(RecipeChainPlanner.Step::recipeId).collect(toReadOnlyList());
            pattern.rename(customName);
            pattern.configure(target.name, quantity, chain);
            pattern.markValid();
            QuestService.getInstance().recordPatternConfigured();
            return pattern;
        }
    }

    public CraftingPattern rename(String patternId, String name) {
        synchronized (GameStateLock.LOCK) {
            requireUnlocked();
            CraftingPattern pattern = requirePattern(patternId);
            pattern.rename(name);
            return pattern;
        }
    }

    public CraftingPattern copy(String patternId, String name) {
        synchronized (GameStateLock.LOCK) {
            requireUnlocked();
            CraftingPattern source = requirePattern(patternId);
            if (!source.isConfigured()) throw new IllegalStateException("Only configured patterns can be copied");
            CraftingPattern copy = createPattern(name);
            copy.configure(source.getTargetItemId(), source.getTargetQuantity(), source.getRecipeIds());
            return copy;
        }
    }

    public ProductionRequest request(String patternId, long quantity) {
        synchronized (GameStateLock.LOCK) {
            requireUnlocked();
            if (quantity < 1) throw new IllegalArgumentException("Requested output quantity must be positive");
            CraftingPattern pattern = requirePattern(patternId);
            if (pattern.getFormatVersion() != CraftingPattern.FORMAT_VERSION) {
                throw new RecipeChainPlanner.PlanException("Unsupported pattern format version "
                        + pattern.getFormatVersion());
            }
            RecipeChainPlanner.Plan storedPlan;
            try {
                storedPlan = planner.validate(pattern);
            } catch (RecipeChainPlanner.PlanException exception) {
                pattern.markInvalid(exception.getMessage());
                throw exception;
            }
            RecipeChainPlanner.Plan requestPlan = planner.plan(pattern.getTargetItemId(), quantity,
                    storedPlan.steps().get(storedPlan.steps().size() - 1).recipeId());
            List<String> requestChain = requestPlan.steps().stream()
                    .map(RecipeChainPlanner.Step::recipeId).collect(toReadOnlyList());
            if (!requestChain.equals(pattern.getRecipeIds())) {
                pattern.markInvalid("Requested quantity resolved to a different recipe chain");
                throw new RecipeChainPlanner.PlanException(pattern.getInvalidReason());
            }
            ProductionRequest request = new ProductionRequest(UUID.randomUUID().toString(), pattern,
                    quantity, requestPlan);
            requests.put(request.id, request);
            checkPreconditions(request);
            return request;
        }
    }

    public void tick() {
        synchronized (GameStateLock.LOCK) {
            if (!hasPendingWork()) return;
            if (!isUnlocked()) {
                requests.values().stream().filter(request -> request.status == RequestStatus.RUNNING
                        || request.status == RequestStatus.WAITING).forEach(request -> {
                    request.status = RequestStatus.WAITING;
                    request.message = "Waiting for a Titanium Pattern Matrix";
                });
                return;
            }
            List<GameProcess> allProcesses = ProcessManager.getInstance().getAll();
            Map<String, GameProcess> processesById = new HashMap<>();
            allProcesses.forEach(process -> processesById.put(process.getId(), process));
            for (ProductionRequest request : requests.values()) {
                if (request.status == RequestStatus.FAILED || request.status == RequestStatus.COMPLETED) continue;
                updateInFlight(request, processesById);
                if (request.status == RequestStatus.FAILED) continue;
                if (!request.started && !checkPreconditions(request)) {
                    request.status = RequestStatus.WAITING;
                    continue;
                }
                if (request.pending.stream().allMatch(count -> count == 0) && request.inFlight.isEmpty()) {
                    request.status = RequestStatus.COMPLETED;
                    request.message = "Production completed";
                    QuestService.getInstance().recordAutoCraftingRequestCompleted();
                    continue;
                }
                scheduleAvailableSteps(request, ProcessManager.getInstance().getActive());
                boolean stalled = request.inFlight.values().stream()
                        .map(flight -> processesById.get(flight.processId()))
                        .filter(Objects::nonNull)
                        .anyMatch(process -> process.getState() == ProcessState.STALLED);
                request.status = stalled ? RequestStatus.STALLED
                        : request.inFlight.isEmpty() ? RequestStatus.WAITING : RequestStatus.RUNNING;
                if (stalled) {
                    request.message = request.inFlight.values().stream()
                            .map(flight -> processesById.get(flight.processId()))
                            .filter(Objects::nonNull)
                            .filter(process -> process.getState() == ProcessState.STALLED)
                            .map(GameProcess::getDiagnostic).findFirst().orElse("Waiting for machine recovery");
                }
            }
        }
    }

    public boolean hasPendingWork() {
        synchronized (GameStateLock.LOCK) {
            return requests.values().stream().anyMatch(request -> request.status != RequestStatus.COMPLETED
                    && request.status != RequestStatus.FAILED);
        }
    }

    public void requeueRunningBatches() {
        synchronized (GameStateLock.LOCK) {
            ProcessManager manager = ProcessManager.getInstance();
            Map<String, GameProcess> processes = new HashMap<>();
            for (GameProcess process : manager.getAll()) processes.put(process.getId(), process);
            for (ProductionRequest request : requests.values()) {
                for (String id : request.inFlight.keySet()) {
                    GameProcess process = processes.get(id);
                    if (process != null) manager.cancel(process);
                }
                updateInFlight(request, processes);
                if (request.status == RequestStatus.RUNNING || request.status == RequestStatus.STALLED) {
                    request.status = RequestStatus.WAITING;
                }
            }
        }
    }

    public List<PatternSnapshot> snapshotPatterns() {
        synchronized (GameStateLock.LOCK) {
            return patterns.values().stream().map(pattern -> new PatternSnapshot(pattern.getId(),
                    pattern.getCustomName(), pattern.getTargetItemId(), pattern.getTargetQuantity(),
                    pattern.getRecipeIds(), pattern.getQuantity(), pattern.getFormatVersion())).collect(toReadOnlyList());
        }
    }

    public List<RequestSnapshot> snapshotRequests() {
        synchronized (GameStateLock.LOCK) {
            Map<String, GameProcess> processes = new HashMap<>();
            ProcessManager.getInstance().getAll().forEach(process -> processes.put(process.getId(), process));
            List<RequestSnapshot> snapshots = new ArrayList<>();
            for (ProductionRequest request : requests.values()) {
                List<Long> pending = new ArrayList<>(request.pending);
                String status = request.status.name();
                String message = request.message;
                for (InFlight flight : request.inFlight.values()) {
                    GameProcess process = processes.get(flight.processId());
                    if (process == null) {
                        throw new IllegalStateException("Auto Crafting references unavailable work; retry after reconciliation");
                    }
                    if (process.getState() == ProcessState.COMPLETED) {
                        throw new IllegalStateException("Auto Crafting is reconciling completed work; retry the save");
                    }
                    if (process.getState() == ProcessState.CANCELLED) {
                        pending.set(flight.stepIndex(),
                                Math.addExact(pending.get(flight.stepIndex()), flight.crafts()));
                    } else if (process.getState() == ProcessState.FAILED) {
                        status = RequestStatus.FAILED.name();
                        message = process.getDiagnostic();
                    }
                }
                snapshots.add(new RequestSnapshot(request.id,
                        request.patternId, request.targetItemId, request.requestedQuantity,
                        request.completedQuantity,
                        request.plan.steps().stream().map(step -> new RequestStepSnapshot(step.recipeId(),
                                step.craftCount(), step.outputItemId(), step.outputPerCraft(), step.machineName())).collect(toReadOnlyList()),
                        List.copyOf(pending), request.plan.baseMaterials(), request.started, status, message));
            }
            return List.copyOf(snapshots);
        }
    }

    public void restore(List<PatternSnapshot> savedPatterns, List<RequestSnapshot> savedRequests) {
        synchronized (GameStateLock.LOCK) {
            patterns.values().forEach(ItemRegistry::removeRuntime);
            patterns.clear();
            requests.clear();
            for (PatternSnapshot snapshot : savedPatterns) {
                CraftingPattern pattern = new CraftingPattern(snapshot.id(), snapshot.name(),
                        snapshot.targetItemId(), snapshot.targetQuantity(), snapshot.recipeIds(),
                        snapshot.formatVersion());
                pattern.restoreQuantity(snapshot.itemQuantity());
                patterns.put(pattern.getId(), pattern);
                if (pattern.getFormatVersion() != CraftingPattern.FORMAT_VERSION) {
                    pattern.markInvalid("Unsupported pattern format version " + pattern.getFormatVersion());
                } else if (pattern.isConfigured()) {
                    try {
                        planner.validate(pattern);
                        pattern.markValid();
                    } catch (RecipeChainPlanner.PlanException exception) {
                        pattern.markInvalid(exception.getMessage());
                    }
                }
            }
            for (RequestSnapshot snapshot : savedRequests) {
                CraftingPattern pattern = patterns.get(snapshot.patternId());
                if (pattern == null) continue;
                try {
                    List<RecipeChainPlanner.Step> steps = snapshot.steps().stream()
                            .map(step -> new RecipeChainPlanner.Step(step.recipeId(), step.craftCount(),
                                    step.outputItemId(), step.outputPerCraft(), step.machineName())).collect(toReadOnlyList());
                    Map<String, Long> baseFluids = planner.plan(snapshot.targetItemId(),
                            snapshot.requestedQuantity(), steps.get(steps.size() - 1).recipeId()).baseFluids();
                    RecipeChainPlanner.Plan plan = new RecipeChainPlanner.Plan(snapshot.targetItemId(),
                            snapshot.requestedQuantity(), steps, snapshot.baseMaterials(), baseFluids);
                    ProductionRequest request = new ProductionRequest(snapshot.id(), pattern,
                            snapshot.requestedQuantity(), plan);
                    request.completedQuantity = snapshot.completedQuantity();
                    request.started = snapshot.started();
                    if (snapshot.pending().size() != steps.size()) {
                        request.status = RequestStatus.FAILED;
                        request.message = "Saved production request has inconsistent step data";
                    } else {
                        request.pending.clear();
                        request.pending.addAll(snapshot.pending());
                        request.status = switch (snapshot.status()) {
                            case "FAILED" -> RequestStatus.FAILED;
                            case "COMPLETED" -> RequestStatus.COMPLETED;
                            default -> RequestStatus.WAITING;
                        };
                        request.message = request.status == RequestStatus.WAITING
                                ? "Waiting to resume" : snapshot.message();
                    }
                    requests.put(request.id, request);
                } catch (RuntimeException exception) {
                    pattern.markInvalid("Saved request is invalid: " + exception.getMessage());
                }
            }
        }
    }

    private void scheduleAvailableSteps(ProductionRequest request, List<GameProcess> processes) {
        Set<String> busyMachines = new HashSet<>();
        processes.stream().filter(process -> !process.isTerminal())
                .forEach(process -> busyMachines.add(process.getMachine().id()));
        Set<Integer> runningSteps = new HashSet<>();
        request.inFlight.values().forEach(flight -> runningSteps.add(flight.stepIndex()));
        for (int i = 0; i < request.pending.size(); i++) {
            long pending = request.pending.get(i);
            if (pending == 0 || runningSteps.contains(i)) continue;
            RecipeChainPlanner.Step step = request.plan.steps().get(i);
            Recipe recipe = RecipeRegistry.byId().get(step.recipeId());
            Machine machine = findMachine(step.machineName());
            if (recipe == null || machine == null) {
                request.status = RequestStatus.FAILED;
                request.message = "Missing recipe or machine for step " + step.recipeId();
                return;
            }
            if (machine != Machines.NONE) {
                Machine definition = machine.getDefinition();
                machine = definition.getOwnedInstances().stream()
                        .filter(candidate -> candidate.isAvailable() && !candidate.isProductionPaused())
                        .filter(candidate -> candidate.getRepeatRecipeId().isEmpty())
                        .filter(candidate -> !busyMachines.contains(candidate.id()))
                        .filter(candidate -> candidate.getEffectiveVoltageTier().ordinal()
                                >= recipe.getRequiredVoltage().ordinal())
                        .findFirst().orElse(null);
                if (machine == null) {
                    request.message = "Waiting for a free %s for %s. Repeating lines are reserved."
                            .formatted(definition.displayName(), recipe.displayName());
                    continue;
                }
            } else if (busyMachines.contains(machine.id())) {
                request.message = "Waiting for the crafting slot";
                continue;
            }
            long batch = machine == Machines.NONE ? pending : Math.min(pending, PATTERN_MACHINE_BATCH_LIMIT);
            if (!recipe.fluidInputs().isEmpty()) {
                int supplyBatch = recipe.getFluidSupplyBatchLimit(machine, batch);
                prepareFluidInputs(recipe, machine, supplyBatch);
            }
            Recipe.Plan available = recipe.getPlan(machine, batch);
            if (!available.craftable()) {
                request.message = "Waiting at %s: %s".formatted(recipe.getId(), available.reason());
                continue;
            }
            GameProcess process = machine == Machines.NONE
                    ? recipe.start(Math.min(pending, available.parallel()))
                    : recipe.startOnMachine(available.machine(), Math.min(pending, available.parallel()));
            if (process == null) {
                request.message = "Waiting at %s: resources changed before the step started".formatted(recipe.getId());
                continue;
            }
            long runs = process.getParallel();
            request.pending.set(i, pending - runs);
            request.inFlight.put(process.getId(), new InFlight(process.getId(), i, runs));
            request.started = true;
            busyMachines.add(machine.id());
            request.message = "%s ×%,d%s".formatted(recipe.displayName(), runs,
                    pending > runs ? " · %,d crafts queued at this step".formatted(pending - runs) : "");
        }
    }

    private static void prepareFluidInputs(Recipe recipe, Machine destination, long craftCount) {
        for (Map.Entry<Fluid, Long> input : recipe.getFluidIngredients().entrySet()) {
            if (input.getKey() == Fluids.STEAM
                    && de.stevee.greggame.domain.machine.SteamSupply.usesDedicatedSteam(destination)) continue;
            long required = Math.multiplyExact(input.getValue(), craftCount);
            var destinationTank = destination.getFluidTank();
            long missing = Math.max(0, required - destinationTank.available(input.getKey()));
            if (missing == 0) continue;
            for (Machine source : MachineRegistry.allInstances()) {
                if (source == destination || missing == 0 || !source.getRepeatRecipeId().isEmpty()) continue;
                missing -= source.getFluidTank().transferTo(destinationTank, input.getKey(), missing);
            }
            if (missing > 0 && isNaturalFluid(input.getKey())) {
                long collected = Math.min(missing, destinationTank.availableCapacity());
                if (collected > 0) {
                    destinationTank.add(input.getKey(), collected);
                    missing -= collected;
                }
            }
        }
    }

    private static boolean isNaturalFluid(Fluid fluid) {
        return fluid == Fluids.WATER || fluid == Fluids.AIR || fluid == Fluids.CRUDE_OIL;
    }

    private void updateInFlight(ProductionRequest request, Map<String, GameProcess> processes) {
        Iterator<Map.Entry<String, InFlight>> iterator = request.inFlight.entrySet().iterator();
        while (iterator.hasNext()) {
            InFlight flight = iterator.next().getValue();
            GameProcess process = processes.get(flight.processId());
            if (process == null || !process.isTerminal()) continue;
            if (process.getState() == ProcessState.CANCELLED) {
                request.pending.set(flight.stepIndex(),
                        Math.addExact(request.pending.get(flight.stepIndex()), flight.crafts()));
                request.message = "Waiting to retry cancelled step";
            } else if (process.getState() == ProcessState.FAILED) {
                request.status = RequestStatus.FAILED;
                request.message = process.getDiagnostic();
            } else if (process.getState() == ProcessState.COMPLETED
                    && request.plan.steps().get(flight.stepIndex()).recipeId()
                    .equals(request.plan.steps().get(request.plan.steps().size() - 1).recipeId())) {
                RecipeChainPlanner.Step root = request.plan.steps().get(request.plan.steps().size() - 1);
                request.completedQuantity = Math.min(request.requestedQuantity, Math.addExact(
                        request.completedQuantity, Math.multiplyExact(root.outputPerCraft(), flight.crafts())));
            }
            iterator.remove();
        }
    }

    private boolean checkPreconditions(ProductionRequest request) {
        Item target = Items.find(request.targetItemId);
        if (target == null) {
            request.status = RequestStatus.FAILED;
            request.message = "Target item no longer exists";
            return false;
        }
        RecipeChainPlanner.Step rootStep = request.plan.steps().get(request.plan.steps().size() - 1);
        long targetQuantity;
        try {
            targetQuantity = Math.multiplyExact(rootStep.craftCount(), rootStep.outputPerCraft());
        } catch (ArithmeticException exception) {
            request.status = RequestStatus.FAILED;
            request.message = "Target output quantity exceeds supported limits";
            return false;
        }
        if (target.getAvailableOutputCapacity() < targetQuantity) {
            request.message = "Waiting for output capacity for " + target.name;
            return false;
        }
        for (RecipeChainPlanner.Step step : request.plan.steps()) {
            Recipe recipe = RecipeRegistry.byId().get(step.recipeId());
            Machine machine = findMachine(step.machineName());
            if (recipe == null || machine == null) {
                request.status = RequestStatus.FAILED;
                request.message = "Missing recipe or machine for step " + step.recipeId();
                return false;
            }
            if (!machine.isAvailable()) {
                request.message = "Waiting for machine: " + machine.getName();
                return false;
            }
            if (machine.getEffectiveVoltageTier().ordinal() < recipe.getRequiredVoltage().ordinal()) {
                request.message = "Machine tier too low for " + recipe.getId();
                return false;
            }
            if (recipe.getRequiredEnergy() > 0 && !Energy.supportsVoltage(recipe.getRequiredVoltage())) {
                request.message = "Waiting for %s power".formatted(recipe.getRequiredVoltage());
                return false;
            }
            for (Map.Entry<de.stevee.greggame.domain.item.Tool, Progression.Tier> requirement
                    : recipe.getRequiredTools().entrySet()) {
                if (requirement.getKey().getAvailableQuantity() < 1) {
                    request.message = "Waiting for " + requirement.getKey().name;
                    return false;
                }
                if (requirement.getKey().getProgressionTier().ordinal() < requirement.getValue().ordinal()) {
                    request.message = "Tool tier too low for " + recipe.getId();
                    return false;
                }
            }
            if (machine.isMultiblock() && !machine.isFormed()) {
                request.message = "Waiting for formed multiblock: " + machine.getName();
                return false;
            }
        }
        for (Map.Entry<String, Long> material : request.plan.baseMaterials().entrySet()) {
            Item item = Items.find(material.getKey());
            if (item == null) {
                request.status = RequestStatus.FAILED;
                request.message = "Missing base material definition: " + material.getKey();
                return false;
            }
            if (item.getAvailableQuantity() < material.getValue()) {
                request.message = "Waiting for %s (%d / %d)".formatted(item.name,
                        item.getAvailableQuantity(), material.getValue());
                return false;
            }
        }
        request.message = "Production ready";
        return true;
    }

    private static Machine findMachine(String name) {
        if (Machines.NONE.name.equals(name)) return Machines.NONE;
        Machine instance = MachineRegistry.instanceById(name);
        if (instance != null) return instance;
        Machine definition = MachineRegistry.get(name);
        if (definition == null) {
            definition = MachineRegistry.all().stream()
                    .filter(machine -> machine.name.equals(name)).findFirst().orElse(null);
        }
        if (definition == null) return null;
        return definition.getOwnedInstances().stream().filter(Machine::isAvailable)
                .findFirst().orElse(definition);
    }

    private CraftingPattern requirePattern(String id) {
        CraftingPattern pattern = patterns.get(id);
        if (pattern == null) throw new IllegalArgumentException("Unknown pattern: " + id);
        return pattern;
    }

    private void requireUnlocked() {
        if (!isUnlocked()) {
            throw new IllegalStateException("Recipe the Titanium Pattern Matrix to configure and use patterns");
        }
    }

    public enum RequestStatus { RUNNING, WAITING, STALLED, COMPLETED, FAILED }

    private record InFlight(String processId, int stepIndex, long crafts) { }

    public static final class ProductionRequest {
        @Getter
        private final String id;
        @Getter
        private final String patternId;
        @Getter
        private final String targetItemId;
        @Getter
        private final long requestedQuantity;
        private final RecipeChainPlanner.Plan plan;
        private final ArrayList<Long> pending = new ArrayList<>();
        private final LinkedHashMap<String, InFlight> inFlight = new LinkedHashMap<>();
        @Getter
        private long completedQuantity;
        @Getter
        private boolean started;
        @Getter
        private RequestStatus status = RequestStatus.WAITING;
        @Getter
        private String message = "Waiting to start";

        private ProductionRequest(String id, CraftingPattern pattern, long requestedQuantity,
                                  RecipeChainPlanner.Plan plan) {
            this.id = id;
            this.patternId = pattern.getId();
            this.targetItemId = pattern.getTargetItemId();
            this.requestedQuantity = requestedQuantity;
            this.plan = plan;
            plan.steps().forEach(step -> pending.add(step.craftCount()));
        }

        public List<RecipeChainPlanner.Step> getSteps() { return plan.steps(); }
        public List<Long> getPending() { return List.copyOf(pending); }

        public String capacityForecast() {
            synchronized (GameStateLock.LOCK) {
                if (status != RequestStatus.RUNNING) return "";
                var running = ProcessManager.getInstance().getActive().stream()
                        .filter(process -> inFlight.containsKey(process.getId()))
                        .filter(process -> process.getState() != ProcessState.STALLED)
                        .min(Comparator.comparingLong(GameProcess::getRemainingTicks)).orElse(null);
                if (running == null) return "";
                InFlight batch = inFlight.get(running.getId());
                int finalStep = pending.size() - 1;
                double ticks = running.getRemainingTicks();
                if (batch.stepIndex() == finalStep && inFlight.size() == 1
                        && pending.subList(0, finalStep).stream().allMatch(crafts -> crafts == 0)) {
                    ticks += Math.ceil(pending.get(finalStep) / (double) batch.crafts()) * running.getDurationTicks();
                    return " · ~%,.1fs to finish at current batch speed".formatted(ticks / GameProcess.TICKS_PER_SECOND);
                }
                return " · ~%,.1fs until next batch completes".formatted(ticks / GameProcess.TICKS_PER_SECOND);
            }
        }
        public String getCurrentStep() {
            if (!inFlight.isEmpty()) {
                int index = inFlight.values().iterator().next().stepIndex();
                return plan.steps().get(index).recipeId();
            }
            for (int i = 0; i < pending.size(); i++) {
                if (pending.get(i) > 0) return plan.steps().get(i).recipeId();
            }
            return "complete";
        }
    }

    public record PatternSnapshot(String id, String name, String targetItemId, long targetQuantity,
                                  List<String> recipeIds, int itemQuantity, int formatVersion) {
        public PatternSnapshot { recipeIds = List.copyOf(recipeIds); }
    }

    public record RequestStepSnapshot(String recipeId, long craftCount, String outputItemId,
                                      int outputPerCraft, String machineName) { }

    public record RequestSnapshot(String id, String patternId, String targetItemId, long requestedQuantity,
                                  long completedQuantity, List<RequestStepSnapshot> steps, List<Long> pending,
                                  Map<String, Long> baseMaterials, boolean started, String status, String message) {
        public RequestSnapshot {
            steps = List.copyOf(steps);
            pending = List.copyOf(pending);
            baseMaterials = Map.copyOf(baseMaterials);
        }
    }
}
