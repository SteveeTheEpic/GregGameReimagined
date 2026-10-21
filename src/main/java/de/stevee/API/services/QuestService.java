package de.stevee.API.services;

import de.stevee.API.services.AutoCraftingService;
import de.stevee.API.Quest.QuestDefinition;
import de.stevee.API.Quest.Quests;
import de.stevee.API.Quest.QuestGoal;
import de.stevee.API.Craft.Recipe;
import de.stevee.API.Registry.ContentBootstrap;
import de.stevee.API.Energy.Energy;
import de.stevee.API.Items.Item;
import de.stevee.API.Items.ItemRegistry;
import de.stevee.API.Items.Items;
import de.stevee.API.Craft.RecipeRegistry;
import de.stevee.API.Craft.RecipeCatalog;
import de.stevee.API.Machine.Machine;
import de.stevee.API.Machine.MachineRegistry;
import de.stevee.API.Machine.Machines;
import de.stevee.API.Progression.Progression;
import de.stevee.API.State.GameStateLock;

import java.util.*;
import java.util.function.Consumer;

public final class QuestService extends Service {
    private static final Set<String> INITIAL_UNLOCKS = Set.of("questbook");
    private static final QuestService INSTANCE = new QuestService();
    private final LinkedHashMap<String, QuestDefinition> definitions = new LinkedHashMap<>();
    private final LinkedHashMap<String, Map<Integer, Long>> progress = new LinkedHashMap<>();
    private final LinkedHashSet<String> completed = new LinkedHashSet<>();
    private final LinkedHashSet<String> unlocked = new LinkedHashSet<>(INITIAL_UNLOCKS);
    private Consumer<QuestDefinition> completionListener = ignored -> { };
    private boolean initialized;
    private boolean restoring;

    private QuestService() { }

    public static QuestService getInstance() { return INSTANCE; }

    public void initialize() {
        withGameState(() -> {
            if (initialized) return;
            ContentBootstrap.initialize();
            definitions.putAll(Quests.ALL);
            initialized = true;
            List<String> errors = validate();
            if (!errors.isEmpty()) {
                definitions.clear();
                initialized = false;
                throw new IllegalStateException("Invalid quest campaign: " + String.join("; ", errors));
            }
        });
    }

    public boolean isUnlocked(String key) {
        synchronized (GameStateLock.LOCK) {
            return key == null || !initialized || unlocked.contains(key);
        }
    }

    public boolean hasUnlock(String key) {
        synchronized (GameStateLock.LOCK) {
            return !initialized || unlocked.contains(key);
        }
    }

    public Set<String> getUnlockedKeys() {
        synchronized (GameStateLock.LOCK) { return Set.copyOf(unlocked); }
    }

    public boolean isKnownUnlock(String key) {
        synchronized (GameStateLock.LOCK) { return knownUnlocks().contains(key); }
    }

    public boolean isUnlockReachable(String key) {
        synchronized (GameStateLock.LOCK) {
            if (key == null || !initialized) return true;
            if (INITIAL_UNLOCKS.contains(key)) return true;
            Set<String> reachable = reachableQuests();
            return definitions.values().stream()
                    .filter(quest -> reachable.contains(quest.id()))
                    .anyMatch(quest -> quest.rewards().contains(key));
        }
    }

    public List<QuestDefinition> getVisibleQuests() {
        synchronized (GameStateLock.LOCK) {
            requireInitialized();
            return definitions.values().stream()
                    .filter(quest -> completed.contains(quest.id())
                            || quest.prerequisitesMet(completed))
                    .toList();
        }
    }

    public List<QuestDefinition> getDefinitions() {
        synchronized (GameStateLock.LOCK) {
            requireInitialized();
            return List.copyOf(definitions.values());
        }
    }

    public QuestDefinition getDefinition(String id) {
        synchronized (GameStateLock.LOCK) { return definitions.get(id); }
    }

    public Status getStatus(String questId) {
        synchronized (GameStateLock.LOCK) {
            QuestDefinition quest = requireQuest(questId);
            if (completed.contains(questId)) return Status.COMPLETED;
            if (!quest.prerequisitesMet(completed)) return Status.HIDDEN;
            return hasProgress(quest) ? Status.IN_PROGRESS : Status.AVAILABLE;
        }
    }

    public long getProgress(String questId, int objectiveIndex) {
        synchronized (GameStateLock.LOCK) {
            requireQuest(questId);
            return progress.getOrDefault(questId, Map.of()).getOrDefault(objectiveIndex, 0L);
        }
    }

    public boolean isObjectiveComplete(String questId, int objectiveIndex) {
        synchronized (GameStateLock.LOCK) {
            QuestDefinition quest = requireQuest(questId);
            if (objectiveIndex < 0 || objectiveIndex >= quest.goals().size()) return false;
            return getProgress(questId, objectiveIndex) >= quest.goals().get(objectiveIndex).required();
        }
    }

    public void setCompletionListener(Consumer<QuestDefinition> listener) {
        synchronized (GameStateLock.LOCK) {
            completionListener = listener == null ? ignored -> { } : listener;
        }
    }

    public void beginRestore() {
        synchronized (GameStateLock.LOCK) { restoring = true; }
    }

    public void endRestore() {
        synchronized (GameStateLock.LOCK) { restoring = false; }
    }

    public void recordItemProduced(String itemId, long quantity) {
        if (quantity > 0) applyEvents(List.of(new Event(QuestGoal.Type.ITEM_PRODUCED, itemId, quantity)));
    }

    public void recordRecipeCompleted(String recipeId, Machine machine,
                                      Map<Item, Integer> outputs, long energyUsed) {
        List<Event> events = new ArrayList<>();
        events.add(new Event(QuestGoal.Type.RECIPE_COMPLETED, recipeId, 1));
        for (Map.Entry<Item, Integer> output : outputs.entrySet()) {
            events.add(new Event(QuestGoal.Type.ITEM_PRODUCED, output.getKey().name, output.getValue()));
            if (output.getKey() instanceof Machine constructed) {
                events.add(new Event(QuestGoal.Type.MACHINE_CONSTRUCTED, constructed.name, output.getValue()));
            }
        }
        if (machine != null) events.add(new Event(
                QuestGoal.Type.MACHINE_OPERATED, machine.getDefinition().name, 1));
        if (energyUsed > 0) events.add(new Event(QuestGoal.Type.POWERED_RECIPE_COMPLETED, "", 1));
        applyEvents(events);
    }

    public void recordGeneratorProduced(String generatorId, long energy) {
        if (energy > 0) applyEvents(List.of(
                new Event(QuestGoal.Type.GENERATOR_PRODUCED, generatorId, 1)));
    }

    public void recordMultiblockFormed(String machineId) {
        applyEvents(List.of(new Event(QuestGoal.Type.MULTIBLOCK_FORMED, machineId, 1)));
    }

    public void recordPatternConfigured() {
        applyEvents(List.of(new Event(QuestGoal.Type.PATTERN_CONFIGURED, "", 1)));
    }

    public void recordAutoCraftingRequestCompleted() {
        applyEvents(List.of(new Event(QuestGoal.Type.AUTOCRAFT_REQUEST_COMPLETED, "", 1)));
    }

    public void recordItemPinned(String itemId) {
        applyEvents(List.of(new Event(QuestGoal.Type.ITEM_PINNED, itemId, 1)));
    }

    public ProgressSnapshot snapshot() {
        synchronized (GameStateLock.LOCK) {
            return new ProgressSnapshot(completed, deepCopy(progress), unlocked);
        }
    }

    public void restore(ProgressSnapshot snapshot) {
        synchronized (GameStateLock.LOCK) {
            requireInitialized();
            restoring = true;
            try {
                completed.clear();
                progress.clear();
                unlocked.clear();
                unlocked.addAll(INITIAL_UNLOCKS);
                for (String id : snapshot.completed()) {
                    if (definitions.containsKey(id)) completed.add(id);
                }
                boolean changed;
                do {
                    changed = completed.removeIf(id -> {
                        QuestDefinition quest = definitions.get(id);
                        return quest == null || !quest.prerequisitesMet(completed);
                    });
                } while (changed);
                for (Map.Entry<String, Map<Integer, Long>> questProgress : snapshot.progress().entrySet()) {
                    QuestDefinition quest = definitions.get(questProgress.getKey());
                    if (quest == null || completed.contains(quest.id())) continue;
                    Map<Integer, Long> validProgress = new HashMap<>();
                    questProgress.getValue().forEach((index, amount) -> {
                        if (index >= 0 && index < quest.goals().size() && amount != null && amount >= 0) {
                            long clamped = Math.min(amount, quest.goals().get(index).required());
                            if (clamped > 0) validProgress.put(index, clamped);
                        }
                    });
                    if (!validProgress.isEmpty()) progress.put(quest.id(), validProgress);
                }
                for (String key : snapshot.unlocked()) {
                    if (knownUnlocks().contains(key)) unlocked.add(key);
                }
                for (String id : completed) unlocked.addAll(definitions.get(id).rewards());
                reconcileExistingState();
            } finally {
                restoring = false;
            }
        }
    }

    public List<String> validate() {
        synchronized (GameStateLock.LOCK) {
            List<String> errors = new ArrayList<>();
            errors.addAll(Quests.validate());
            Set<String> knownKeys = knownUnlocks();
            RecipeCatalog.CoverageReport coverage = RecipeCatalog.coverageReport();
            for (QuestDefinition quest : definitions.values()) {
                Set<String> prerequisiteRewards = prerequisiteRewards(quest);
                for (String prerequisite : quest.prerequisites()) {
                    if (!definitions.containsKey(prerequisite)) {
                        errors.add(quest.id() + " references missing prerequisite " + prerequisite);
                    }
                }
                if (quest.rewards().isEmpty()) errors.add(quest.id() + " has no reward");
                for (String reward : quest.rewards()) {
                    if (reward.isBlank()) errors.add(quest.id() + " has an empty reward key");
                }
                for (QuestGoal goal : quest.goals()) {
                    validateGoal(quest, goal, prerequisiteRewards, coverage, errors);
                }
            }
            for (String id : definitions.keySet()) {
                if (hasDependencyCycle(id, new LinkedHashSet<>(), new HashSet<>())) {
                    errors.add("Quest dependency cycle includes " + id);
                    break;
                }
            }
            Set<String> reachable = reachableQuests();
            for (QuestDefinition quest : definitions.values()) {
                if (quest.mandatory() && !reachable.contains(quest.id())) {
                    errors.add("Mandatory quest is unreachable: " + quest.id());
                }
            }
            Set<String> granted = new HashSet<>(INITIAL_UNLOCKS);
            definitions.values().stream().filter(quest -> reachable.contains(quest.id()))
                    .forEach(quest -> granted.addAll(quest.rewards()));
            for (Recipe craft : RecipeRegistry.byId().values()) {
                String key = craft.getRequiredUnlockKey();
                if (key != null && !knownKeys.contains(key)) {
                    errors.add("Recipe " + craft.getId() + " references unknown unlock " + key);
                } else if (key != null && !granted.contains(key)) {
                    errors.add("Recipe " + craft.getId() + " has no reachable unlock source: " + key);
                }
            }
            for (Progression.Tier tier : Progression.getInstance().getTiers()) {
                for (String suffix : List.of("parts", "machines", "power", "factory")) {
                    String key = Progression.tierKey(tier, suffix);
                    if (knownKeys.contains(key) && !granted.contains(key)) {
                        errors.add("Progression unlock has no reachable source: " + key);
                    }
                }
            }
            return List.copyOf(errors);
        }
    }

    private void validateGoal(QuestDefinition quest, QuestGoal goal, Set<String> prerequisiteRewards,
                              RecipeCatalog.CoverageReport coverage, List<String> errors) {
        switch (goal.type()) {
            case ITEM_PRODUCED -> {
                if (ItemRegistry.get(goal.target()) == null) {
                    errors.add(quest.id() + " references missing item " + goal.target());
                } else if (coverage.itemStatuses().get(goal.target()) == RecipeCatalog.RouteStatus.UNRESOLVED) {
                    errors.add(quest.id() + " requires an unreachable item " + goal.target());
                }
            }
            case RECIPE_COMPLETED -> {
                var recipe = RecipeRegistry.get(goal.target());
                if (recipe == null) {
                    errors.add(quest.id() + " references missing recipe " + goal.target());
                } else {
                    if (!craftAvailableBeforeQuest(recipe, prerequisiteRewards, coverage)) {
                        errors.add(quest.id() + " requires recipe " + recipe.id()
                                + " before its inputs, machine, and unlock are available");
                    }
                }
            }
            case MACHINE_CONSTRUCTED, MACHINE_OPERATED, GENERATOR_PRODUCED, MULTIBLOCK_FORMED -> {
                Machine machine = MachineRegistry.get(goal.target());
                if (machine == null) {
                    errors.add(quest.id() + " references missing machine " + goal.target());
                } else if (coverage.itemStatuses().get(machine.id()) == RecipeCatalog.RouteStatus.UNRESOLVED) {
                    errors.add(quest.id() + " requires an unreachable machine " + machine.id());
                } else if (goal.type() == QuestGoal.Type.GENERATOR_PRODUCED && !machine.isGenerator()) {
                    errors.add(quest.id() + " expects a non-generator to produce energy");
                } else if (goal.type() == QuestGoal.Type.MULTIBLOCK_FORMED && !machine.isMultiblock()) {
                    errors.add(quest.id() + " expects a non-multiblock structure");
                } else if (goal.type() == QuestGoal.Type.MACHINE_CONSTRUCTED
                        && !hasAvailableRecipe(machine, true, prerequisiteRewards, coverage)) {
                    errors.add(quest.id() + " has no available recipe to construct " + machine.name);
                } else if (goal.type() == QuestGoal.Type.MACHINE_OPERATED
                        && !hasAvailableRecipe(machine, false, prerequisiteRewards, coverage)) {
                    errors.add(quest.id() + " has no available recipe that operates " + machine.name);
                } else if ((goal.type() == QuestGoal.Type.GENERATOR_PRODUCED
                        || goal.type() == QuestGoal.Type.MULTIBLOCK_FORMED)
                        && !hasAvailableRecipe(machine, true, prerequisiteRewards, coverage)) {
                    errors.add(quest.id() + " has no available recipe to construct " + machine.name);
                }
            }
            case POWERED_RECIPE_COMPLETED -> {
                if (RecipeRegistry.all().stream().noneMatch(craft -> craft.getRequiredEnergy() > 0)) {
                    errors.add(quest.id() + " has no powered recipe objective available");
                }
            }
            case PATTERN_CONFIGURED, AUTOCRAFT_REQUEST_COMPLETED, ITEM_PINNED -> { }
        }
    }

    private boolean hasAvailableRecipe(Machine machine, boolean construction,
                                       Set<String> prerequisiteRewards,
                                       RecipeCatalog.CoverageReport coverage) {
        return RecipeRegistry.all().stream()
                .filter(craft -> construction
                        ? craft.getProducts().containsKey(machine)
                        : craft.getRequiredMachine() == machine)
                .anyMatch(craft -> craftAvailableBeforeQuest(craft,
                        prerequisiteRewards, coverage));
    }

    private static boolean craftAvailableBeforeQuest(de.stevee.API.Craft.Recipe recipe,
                                                      Set<String> prerequisiteRewards,
                                                      RecipeCatalog.CoverageReport coverage) {
        if (recipe == null || recipe.unlockKey() != null
                && !prerequisiteRewards.contains(recipe.unlockKey())) return false;
        if (recipe.itemInputs().keySet().stream().anyMatch(item -> coverage.itemStatuses()
                .get(item.id()) == RecipeCatalog.RouteStatus.UNRESOLVED)) return false;
        if (recipe.fluidInputs().keySet().stream().anyMatch(fluid -> coverage.fluidStatuses()
                .get(fluid.id()) == RecipeCatalog.RouteStatus.UNRESOLVED)) return false;
        Machine machine = recipe.machine();
        if (machine == Machines.NONE) return true;
        String operationUnlock = machine.getOperationUnlockKey();
        return coverage.itemStatuses().get(machine.id()) != RecipeCatalog.RouteStatus.UNRESOLVED
                && (operationUnlock == null || prerequisiteRewards.contains(operationUnlock));
    }

    private Set<String> prerequisiteRewards(QuestDefinition quest) {
        Set<String> ancestorIds = new HashSet<>();
        ArrayDeque<String> pending = new ArrayDeque<>(quest.prerequisites());
        while (!pending.isEmpty()) {
            String id = pending.removeFirst();
            if (!ancestorIds.add(id)) continue;
            QuestDefinition ancestor = definitions.get(id);
            if (ancestor != null) pending.addAll(ancestor.prerequisites());
        }
        Set<String> rewards = new HashSet<>(INITIAL_UNLOCKS);
        ancestorIds.stream().map(definitions::get).filter(Objects::nonNull)
                .forEach(ancestor -> rewards.addAll(ancestor.rewards()));
        return rewards;
    }

    private void applyEvents(List<Event> events) {
        if (events.isEmpty()) return;
        List<QuestDefinition> notifications = new ArrayList<>();
        synchronized (GameStateLock.LOCK) {
            if (!initialized || restoring) return;
            Set<String> eligibleAtStart = new HashSet<>();
            for (QuestDefinition quest : definitions.values()) {
                if (!completed.contains(quest.id()) && quest.prerequisitesMet(completed)) {
                    eligibleAtStart.add(quest.id());
                }
            }
            for (Event event : events) {
                for (String questId : eligibleAtStart) {
                    QuestDefinition quest = definitions.get(questId);
                    if (quest == null || completed.contains(questId)) continue;
                    for (int index = 0; index < quest.goals().size(); index++) {
                        QuestGoal goal = quest.goals().get(index);
                        if (!matches(goal, event)) continue;
                        Map<Integer, Long> questProgress = progress.computeIfAbsent(questId,
                                ignored -> new HashMap<>());
                        long current = questProgress.getOrDefault(index, 0L);
                        long next = Math.min(goal.required(), saturatingAdd(current, event.amount()));
                        questProgress.put(index, next);
                    }
                }
            }
            for (String questId : eligibleAtStart) {
                QuestDefinition quest = definitions.get(questId);
                if (quest != null && objectivesComplete(quest)) {
                    complete(quest);
                    notifications.add(quest);
                }
            }
            reconcileExistingState(notifications);
        }
        notifications.forEach(completionListener);
    }

    private void reconcileExistingState() {
        reconcileExistingState(new ArrayList<>());
    }

    private void reconcileExistingState(List<QuestDefinition> notifications) {
        boolean changed;
        do {
            changed = false;
            for (QuestDefinition quest : definitions.values()) {
                if (completed.contains(quest.id()) || !quest.prerequisitesMet(completed)) continue;
                for (int index = 0; index < quest.goals().size(); index++) {
                    QuestGoal goal = quest.goals().get(index);
                    if (!stateGoalSatisfied(goal)) continue;
                    Map<Integer, Long> values = progress.computeIfAbsent(quest.id(), ignored -> new HashMap<>());
                    if (values.getOrDefault(index, 0L) < goal.required()) {
                        values.put(index, goal.required());
                        changed = true;
                    }
                }
                if (objectivesComplete(quest)) {
                    complete(quest);
                    notifications.add(quest);
                    changed = true;
                }
            }
        } while (changed);
        if (!restoring && !notifications.isEmpty()) {
            List<QuestDefinition> delivered = List.copyOf(notifications);
            notifications.clear();
            delivered.forEach(completionListener);
        }
    }

    private boolean stateGoalSatisfied(QuestGoal goal) {
        return switch (goal.type()) {
            case MACHINE_CONSTRUCTED -> Machines.machines.stream()
                    .anyMatch(machine -> machine.name.equals(goal.target()) && machine.getCount() > 0);
            case MULTIBLOCK_FORMED -> Machines.machines.stream()
                    .anyMatch(machine -> machine.name.equals(goal.target()) && machine.isFormed());
            default -> false;
        };
    }

    private boolean objectivesComplete(QuestDefinition quest) {
        if (quest.goalMode() == QuestDefinition.GoalMode.ALL) {
            for (int index = 0; index < quest.goals().size(); index++) {
                if (progress.getOrDefault(quest.id(), Map.of()).getOrDefault(index, 0L)
                        < quest.goals().get(index).required()) return false;
            }
            return true;
        }
        for (int index = 0; index < quest.goals().size(); index++) {
            if (progress.getOrDefault(quest.id(), Map.of()).getOrDefault(index, 0L)
                    >= quest.goals().get(index).required()) return true;
        }
        return false;
    }

    private void complete(QuestDefinition quest) {
        if (!completed.add(quest.id())) return;
        unlocked.addAll(quest.rewards());
        Map<Integer, Long> values = progress.computeIfAbsent(quest.id(), ignored -> new HashMap<>());
        for (int index = 0; index < quest.goals().size(); index++) {
            values.put(index, quest.goals().get(index).required());
        }
    }

    private static boolean matches(QuestGoal goal, Event event) {
        return goal.type() == event.type()
                && (goal.target().isEmpty() || goal.target().equals(event.target()));
    }

    private boolean hasProgress(QuestDefinition quest) {
        return progress.getOrDefault(quest.id(), Map.of()).values().stream().anyMatch(value -> value > 0);
    }

    private Set<String> reachableQuests() {
        Set<String> reachable = new HashSet<>();
        boolean changed;
        do {
            changed = false;
            for (QuestDefinition quest : definitions.values()) {
                if (reachable.contains(quest.id())) continue;
                boolean isReachable = quest.prerequisites().isEmpty()
                        || quest.prerequisiteMode() == QuestDefinition.PrerequisiteMode.ALL
                        && reachable.containsAll(quest.prerequisites())
                        || quest.prerequisiteMode() == QuestDefinition.PrerequisiteMode.ANY
                        && quest.prerequisites().stream().anyMatch(reachable::contains);
                if (isReachable) changed |= reachable.add(quest.id());
            }
        } while (changed);
        return reachable;
    }

    private boolean hasDependencyCycle(String id, Set<String> visiting, Set<String> visited) {
        if (visited.contains(id)) return false;
        if (!visiting.add(id)) return true;
        QuestDefinition quest = definitions.get(id);
        if (quest != null) {
            for (String prerequisite : quest.prerequisites()) {
                if (definitions.containsKey(prerequisite)
                        && hasDependencyCycle(prerequisite, visiting, visited)) return true;
            }
        }
        visiting.remove(id);
        visited.add(id);
        return false;
    }

    private Set<String> knownUnlocks() {
        Set<String> result = new HashSet<>(INITIAL_UNLOCKS);
        definitions.values().forEach(quest -> result.addAll(quest.rewards()));
        return result;
    }

    private QuestDefinition requireQuest(String id) {
        requireInitialized();
        QuestDefinition quest = definitions.get(id);
        if (quest == null) throw new IllegalArgumentException("Unknown quest: " + id);
        return quest;
    }

    private void requireInitialized() {
        if (!initialized) throw new IllegalStateException("Quest service has not been initialized");
    }

    private static Map<String, Map<Integer, Long>> deepCopy(Map<String, Map<Integer, Long>> source) {
        Map<String, Map<Integer, Long>> copy = new LinkedHashMap<>();
        source.forEach((id, values) -> copy.put(id, Map.copyOf(values)));
        return Map.copyOf(copy);
    }

    private static long saturatingAdd(long first, long second) {
        try {
            return Math.addExact(first, second);
        } catch (ArithmeticException exception) {
            return Long.MAX_VALUE;
        }
    }

    public static String rewardName(String key) {
        return switch (key) {
            case "questbook" -> "Questbook";
            case "tools.starter" -> "Starter tool recipes";
            case "tools.wooden" -> "Wooden Omni Tool progression";
            case "materials.starter" -> "Starter material processing";
            case "recipes.primitive-processing" -> "Primitive processing recipes";
            case "materials.primitive" -> "Primitive material forms";
            case "power.fuels" -> "Fuel processing";
            case "materials.metals" -> "Basic metalworking";
            case "power.grid" -> "Energy information and power progression";
            case "power.operation" -> "Powered machine progression";
            case "power.storage" -> "Energy storage";
            case "materials.bulk-processing" -> "Bulk material production";
            case "multiblock.industrial-assembly" -> "Industrial Assembler capabilities";
            case "automation.patterns" -> "Pattern configuration";
            case "automation.production" -> "Auto Crafting patterns";
            case "automation.chains" -> "Automated production chains";
            case "chemistry.polymers" -> "Rubber and polymer processing";
            case "chemistry.ore-recovery" -> "Chromium recovery route";
            case "logistics.pins" -> "Inventory pinning";
            case "progression.endgame" -> "Endgame progression";
            default -> key.startsWith("tier.")
                    ? key.substring("tier.".length()).replace('.', ' ').toUpperCase(Locale.ROOT)
                    : key.replace('.', ' ');
        };
    }

    public enum Status { HIDDEN, AVAILABLE, IN_PROGRESS, COMPLETED }

    public record ProgressSnapshot(Set<String> completed, Map<String, Map<Integer, Long>> progress,
                                   Set<String> unlocked) {
        public ProgressSnapshot {
            completed = Set.copyOf(completed);
            progress = deepCopy(progress);
            unlocked = Set.copyOf(unlocked);
        }
        public static ProgressSnapshot empty() {
            return new ProgressSnapshot(Set.of(), Map.of(), INITIAL_UNLOCKS);
        }
    }

    private record Event(QuestGoal.Type type, String target, long amount) { }
}
