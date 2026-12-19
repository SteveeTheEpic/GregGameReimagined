package de.stevee.greggame.domain.crafting.autocrafting;

import static de.stevee.greggame.shared.util.StreamLists.toReadOnlyList;

import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RecipeRegistry;
import de.stevee.greggame.domain.fluid.Fluid;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.progression.Progression;

import java.util.*;

public final class RecipeChainPlanner {
    private static final int MAX_DEPTH = 48;

    public Plan plan(String targetItemId, long quantity, String preferredRootRecipeId) {
        if (quantity < 1) throw new PlanException("Requested output quantity must be positive");
        Item target = de.stevee.greggame.domain.item.Items.find(targetItemId);
        if (target == null) throw new PlanException("Unknown target item: " + targetItemId);
        Context context = expand(target, quantity, preferredRootRecipeId, 0, new LinkedHashSet<>(), new Context());
        List<Step> steps = List.copyOf(context.steps.values());
        if (steps.isEmpty()) throw new PlanException("No registered recipe produces " + targetItemId);
        return new Plan(targetItemId, quantity, steps, context.baseMaterials, context.baseFluids);
    }

    public Plan validate(CraftingPattern pattern) {
        if (!pattern.isConfigured()) throw new PlanException("Pattern is not configured");
        Plan resolved = plan(pattern.getTargetItemId(), pattern.getTargetQuantity(),
                pattern.getRecipeIds().get(pattern.getRecipeIds().size() - 1));
        List<String> resolvedIds = resolved.steps().stream().map(Step::recipeId).collect(toReadOnlyList());
        if (!resolvedIds.equals(pattern.getRecipeIds())) {
            throw new PlanException("Stored recipe chain no longer matches the registered recipes");
        }
        return resolved;
    }

    private Context expand(Item item, long quantity, String preferredRecipeId, int depth,
                           LinkedHashSet<String> ancestry, Context current) {
        if (depth > MAX_DEPTH) throw new PlanException("Recipe chain exceeds the maximum depth");
        if (ancestry.contains(item.name)) {
            throw new PlanException("Circular recipe dependency: %s -> %s"
                    .formatted(String.join(" -> ", ancestry), item.name));
        }
        List<Recipe> candidates = RecipeRegistry.all().stream()
                .filter(Recipe::isProgressionUnlocked)
                .filter(RecipeChainPlanner::developmentAvailable)
                .filter(recipe -> recipe.getProducts().containsKey(item))
                .filter(recipe -> !recipe.isResourceExtraction() || recipe.id().equals(preferredRecipeId))
                .sorted(Comparator.comparing((Recipe recipe) -> recipe.getId().equals(preferredRecipeId) ? 0 : 1)
                        .thenComparingInt(Recipe::requiredDevelopmentTier)
                        .thenComparing(recipe -> machineReady(recipe) ? 0 : 1)
                        .thenComparing(Recipe::getId, String.CASE_INSENSITIVE_ORDER))
                .collect(toReadOnlyList());
        if (candidates.isEmpty()) {
            current.baseMaterials.merge(item.name, quantity, Math::addExact);
            return current;
        }

        List<String> failures = new ArrayList<>();
        for (Recipe recipe : candidates) {
            Context candidate = new Context(current);
            LinkedHashSet<String> nextAncestry = new LinkedHashSet<>(ancestry);
            nextAncestry.add(item.name);
            try {
                int outputPerCraft = recipe.getProducts().get(item);
                long craftCount = ceilDiv(quantity, outputPerCraft);
                Machine machine = recipe.getPlanningMachine();
                if (machine == null) machine = Machines.NONE;
                Map<Item, Integer> inputs = recipe.getModifiedIngredients(machine.getModifierStats());
                for (Map.Entry<Item, Integer> input : inputs.entrySet().stream()
                        .sorted(Map.Entry.comparingByKey(Comparator.comparing(inputItem -> inputItem.name,
                                String.CASE_INSENSITIVE_ORDER))).collect(toReadOnlyList())) {
                    candidate = expand(input.getKey(), Math.multiplyExact(input.getValue(), craftCount),
                            null, depth + 1, nextAncestry, candidate);
                }
                for (Map.Entry<Fluid, Long> input : recipe.getFluidIngredients().entrySet().stream()
                        .sorted(Map.Entry.comparingByKey(Comparator.comparing(Fluid::id,
                                String.CASE_INSENSITIVE_ORDER))).collect(toReadOnlyList())) {
                    candidate = expand(input.getKey(), Math.multiplyExact(input.getValue(), craftCount),
                            depth + 1, nextAncestry, candidate);
                }
                for (Map.Entry<de.stevee.greggame.domain.item.Tool, Progression.Tier> tool
                        : recipe.getRequiredTools().entrySet().stream()
                        .sorted(Map.Entry.comparingByKey(Comparator.comparing(tool -> tool.name,
                                String.CASE_INSENSITIVE_ORDER))).collect(toReadOnlyList())) {
                    if (!recipe.getIngredients().containsKey(tool.getKey())) {
                        candidate = expand(tool.getKey(), 1, null, depth + 1, nextAncestry, candidate);
                    }
                }
                candidate.addStep(new Step(recipe.getId(), craftCount, item.name, outputPerCraft, machine.name));
                return candidate;
            } catch (ArithmeticException exception) {
                failures.add(recipe.getId() + ": required quantity exceeds supported limits");
            } catch (PlanException exception) {
                failures.add(recipe.getId() + ": " + exception.getMessage());
            }
        }
        throw new PlanException("No valid recipe path for %s (%s)"
                .formatted(item.name, String.join("; ", failures)));
    }

    private Context expand(Fluid fluid, long quantity, int depth,
                           LinkedHashSet<String> ancestry, Context current) {
        if (depth > MAX_DEPTH) throw new PlanException("Recipe chain exceeds the maximum depth");
        String fluidKey = "fluid:" + fluid.id();
        if (ancestry.contains(fluidKey)) {
            throw new PlanException("Circular fluid dependency: %s -> %s"
                    .formatted(String.join(" -> ", ancestry), fluid.id()));
        }
        if (fluid == Fluids.WATER || fluid == Fluids.AIR || fluid == Fluids.CRUDE_OIL) {
            current.baseFluids.merge(fluid.id(), quantity, Math::addExact);
            return current;
        }
        List<Recipe> candidates = RecipeRegistry.all().stream()
                .filter(Recipe::isProgressionUnlocked)
                .filter(RecipeChainPlanner::developmentAvailable)
                .filter(recipe -> recipe.getFluidProducts().containsKey(fluid))
                .sorted(Comparator.comparingInt(Recipe::requiredDevelopmentTier)
                        .thenComparing(recipe -> machineReady(recipe) ? 0 : 1)
                        .thenComparing(Recipe::getId, String.CASE_INSENSITIVE_ORDER))
                .collect(toReadOnlyList());
        if (candidates.isEmpty()) {
            throw new PlanException("No registered recipe produces fluid " + fluid.id());
        }

        List<String> failures = new ArrayList<>();
        for (Recipe recipe : candidates) {
            Context candidate = new Context(current);
            LinkedHashSet<String> nextAncestry = new LinkedHashSet<>(ancestry);
            nextAncestry.add(fluidKey);
            try {
                long outputPerCraft = recipe.getFluidProducts().get(fluid);
                long craftCount = (quantity - 1) / outputPerCraft + 1;
                Machine machine = recipe.getPlanningMachine();
                if (machine == null) machine = Machines.NONE;
                Map<Item, Integer> inputs = recipe.getModifiedIngredients(machine.getModifierStats());
                for (Map.Entry<Item, Integer> input : inputs.entrySet().stream()
                        .sorted(Map.Entry.comparingByKey(Comparator.comparing(inputItem -> inputItem.name,
                                String.CASE_INSENSITIVE_ORDER))).collect(toReadOnlyList())) {
                    candidate = expand(input.getKey(), Math.multiplyExact(input.getValue(), craftCount),
                            null, depth + 1, nextAncestry, candidate);
                }
                for (Map.Entry<Fluid, Long> input : recipe.getFluidIngredients().entrySet().stream()
                        .sorted(Map.Entry.comparingByKey(Comparator.comparing(Fluid::id,
                                String.CASE_INSENSITIVE_ORDER))).collect(toReadOnlyList())) {
                    candidate = expand(input.getKey(), Math.multiplyExact(input.getValue(), craftCount),
                            depth + 1, nextAncestry, candidate);
                }
                for (Map.Entry<de.stevee.greggame.domain.item.Tool, Progression.Tier> tool
                        : recipe.getRequiredTools().entrySet().stream()
                        .sorted(Map.Entry.comparingByKey(Comparator.comparing(tool -> tool.name,
                                String.CASE_INSENSITIVE_ORDER))).collect(toReadOnlyList())) {
                    if (!recipe.getIngredients().containsKey(tool.getKey())) {
                        candidate = expand(tool.getKey(), 1, null, depth + 1, nextAncestry, candidate);
                    }
                }
                candidate.addStep(new Step(recipe.getId(), craftCount, "fluid:" + fluid.id(), 0, machine.name));
                return candidate;
            } catch (ArithmeticException exception) {
                failures.add(recipe.getId() + ": required quantity exceeds supported limits");
            } catch (PlanException exception) {
                failures.add(recipe.getId() + ": " + exception.getMessage());
            }
        }
        throw new PlanException("No valid production path for fluid %s (%s)"
                .formatted(fluid.id(), String.join("; ", failures)));
    }

    private static long ceilDiv(long amount, long perCraft) {
        return (amount - 1) / perCraft + 1;
    }

    private static boolean developmentAvailable(Recipe recipe) {
        return recipe.requiredDevelopmentTier() == 1 || recipe.machine().getOwnedInstances().stream()
                .anyMatch(machine -> machine.getDevelopmentTier() >= recipe.requiredDevelopmentTier());
    }

    private static boolean machineReady(Recipe recipe) {
        Machine machine = recipe.getRequiredMachine();
        return machine != null && machine.isAvailable()
                && machine.getVoltageTier().ordinal() >= recipe.getRequiredVoltage().ordinal()
                && (!machine.isMultiblock() || machine.isFormed());
    }

    private static final class Context {
        private final LinkedHashMap<String, Step> steps = new LinkedHashMap<>();
        private final LinkedHashMap<String, Long> baseMaterials = new LinkedHashMap<>();
        private final LinkedHashMap<String, Long> baseFluids = new LinkedHashMap<>();

        private Context() { }

        private Context(Context source) {
            steps.putAll(source.steps);
            baseMaterials.putAll(source.baseMaterials);
            baseFluids.putAll(source.baseFluids);
        }

        private void addStep(Step step) {
            Step merged = steps.merge(step.recipeId(), step, (first, later) -> new Step(first.recipeId(),
                    Math.addExact(first.craftCount(), later.craftCount()), first.outputItemId(),
                    first.outputPerCraft(), first.machineName()));
            steps.remove(step.recipeId());
            steps.put(step.recipeId(), merged);
        }
    }

    public record Step(String recipeId, long craftCount, String outputItemId,
                       int outputPerCraft, String machineName) { }

    public record Plan(String targetItemId, long targetQuantity, List<Step> steps,
                       Map<String, Long> baseMaterials, Map<String, Long> baseFluids) {
        public Plan {
            steps = List.copyOf(steps);
            baseMaterials = Map.copyOf(baseMaterials);
            baseFluids = Map.copyOf(baseFluids);
        }

        public Plan(String targetItemId, long targetQuantity, List<Step> steps,
                    Map<String, Long> baseMaterials) {
            this(targetItemId, targetQuantity, steps, baseMaterials, Map.of());
        }
    }

    public static final class PlanException extends IllegalArgumentException {
        public PlanException(String message) { super(message); }
    }
}
