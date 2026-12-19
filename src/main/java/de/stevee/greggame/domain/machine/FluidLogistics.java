package de.stevee.greggame.domain.machine;

import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RecipeRegistry;
import de.stevee.greggame.domain.fluid.Fluid;
import de.stevee.greggame.domain.fluid.Fluids;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** Supplies repeat recipes and generator burns from opted-in machines. */
final class FluidLogistics {
    private FluidLogistics() { }

    static void supply(List<Machine> machines, Set<Machine> busy, Predicate<Machine> eligible) {
        Map<Machine, Recipe> recipes = new LinkedHashMap<>();
        for (Machine machine : machines) {
            if (!machine.isFluidLogisticsEnabled() || !machine.isAvailable()) continue;
            if (machine.isGenerator()) {
                if (machine.getGeneratorFuelFluid() != null) recipes.put(machine, null);
                continue;
            }
            if (machine.getRepeatRecipeId().isEmpty()) continue;
            Recipe recipe = RecipeRegistry.get(machine.getRepeatRecipeId());
            if (PassiveProcessing.supports(machine, recipe) && recipe.isProgressionUnlocked()
                    && machine.getDevelopmentTier() >= recipe.requiredDevelopmentTier()
                    && machine.getEffectiveVoltageTier().ordinal() >= recipe.voltage().ordinal()) {
                recipes.put(machine, recipe);
            }
        }
        recipes.forEach((machine, recipe) -> {
            if (busy.contains(machine) || !eligible.test(machine)) return;
            if (recipe == null) {
                fill(machine, machine.getGeneratorFuelFluid(), machine.getGeneratorFluidConsumption(), 0, recipes);
            } else {
                var inputs = recipe.fluidInputs();
                if (inputs.isEmpty()) return;
                int batchSize = recipe.getRepeatFluidSupplyBatchLimit(machine);
                if (batchSize == 0) return;
                long outputRoom = recipe.fluidOutputs().values().stream().mapToLong(Long::longValue).sum();
                inputs.forEach((fluid, amount) -> fill(machine, fluid, amount * batchSize, outputRoom * batchSize, recipes));
            }
        });
    }

    private static void fill(Machine machine, Fluid fluid, long target, long outputRoom, Map<Machine, Recipe> recipes) {
        if (fluid == Fluids.STEAM && SteamSupply.usesDedicatedSteam(machine)) return;
        var tank = machine.getFluidTank();
        long missing = Math.min(target - tank.available(fluid), tank.availableCapacity() - outputRoom);
        if (missing <= 0) return;
        if (fluid == Fluids.WATER || fluid == Fluids.AIR || fluid == Fluids.CRUDE_OIL) {
            tank.add(fluid, missing);
            return;
        }
        for (var entry : recipes.entrySet()) {
            Machine source = entry.getKey();
            Recipe recipe = entry.getValue();
            if (source == machine || recipe == null || !recipe.fluidOutputs().containsKey(fluid)) continue;
            var sourceTank = source.getFluidTank();
            long surplus = sourceTank.available(fluid) - recipe.fluidInputs().getOrDefault(fluid, 0L);
            if (surplus <= 0) continue;
            missing -= sourceTank.transferTo(tank, fluid, Math.min(missing, surplus));
            if (missing == 0) return;
        }
    }
}
