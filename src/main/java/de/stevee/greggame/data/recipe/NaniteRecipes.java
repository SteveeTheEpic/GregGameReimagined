package de.stevee.greggame.data.recipe;

import de.stevee.greggame.domain.crafting.RealismTier;
import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.progression.Progression.Tier;

import java.util.function.Consumer;

import static de.stevee.greggame.domain.item.Items.*;

final class NaniteRecipes {
    private NaniteRecipes() { }

    static void generate(Consumer<Recipe> output) {
        String unlock = Progression.tierKey(Tier.UEV, "parts");
        output.accept(base("UU-Matter Synthesis", Tier.UHV, 80).machine(Machines.EVENT_HORIZON_FORGE)
                .unlock(unlock).fluidInput(Fluids.HYDROGEN_PLASMA, 1_000)
                .fluidOutput(Fluids.UU_MATTER, 16_000).build());
        output.accept(base("Nanite-Assisted UU-Matter Synthesis", Tier.UHV, 80).machine(Machines.EVENT_HORIZON_FORGE)
                .unlock("industry.nanoforge").input(CARBON_NANITES.getAmount(8))
                .fluidInput(Fluids.HYDROGEN_PLASMA, 1_000).fluidOutput(Fluids.UU_MATTER, 32_000).build());
        output.accept(base("Carbon Nanite Seed Assembly", Tier.UHV, 160).machine(Machines.EVENT_HORIZON_FORGE)
                .unlock(unlock).input(Coal.getAmount(64)).input(UV_CIRCUIT.getAmount(2)).input(NAQUADAH_ALLOY_PLATE.getAmount(8))
                .fluidInput(Fluids.UU_MATTER, 2_000).output(CARBON_NANITES.getAmount(8)).build());
        output.accept(base(Machines.NANO_FORGE.id(), Tier.UHV, 400).machine(Machines.EVENT_HORIZON_FORGE)
                .unlock(unlock).input(CARBON_NANITES.getAmount(16)).input(UHV_CASING.getAmount(32)).input(UHV_CIRCUIT.getAmount(8))
                .input(Motor.getAmount(16)).input(NAQUADAH_ALLOY_PLATE.getAmount(16)).output(Machines.NANO_FORGE.getAmount(1)).build());
        output.accept(base(CARBON_NANITES.id(), Tier.UHV, 80).machine(Machines.NANO_FORGE)
                .unlock(unlock).input(Coal.getAmount(64)).input(SiliconWafer.getAmount(16))
                .fluidInput(Fluids.UU_MATTER, 4_000).output(CARBON_NANITES.getAmount(64)).build());
        output.accept(base(IRON_COPPER_FABRICATOR_NANITES.id(), Tier.UHV, 80).machine(Machines.NANO_FORGE)
                .unlock(unlock).input(IRON_PLATE.getAmount(16)).input(COPPER_FINE_WIRE.getAmount(32)).input(CARBON_NANITES.getAmount(2))
                .fluidInput(Fluids.UU_MATTER, 2_000).output(IRON_COPPER_FABRICATOR_NANITES.getAmount(8)).build());
        output.accept(base(NEUTRONIUM_NANITES.id(), Tier.UHV, 120).machine(Machines.NANO_FORGE)
                .unlock(unlock).input(CARBON_NANITES.getAmount(4)).input(NEUTRONIUM_PLATE.getAmount(72)).input(UHV_CIRCUIT.getAmount(4))
                .fluidInput(Fluids.UU_MATTER, 8_000).output(NEUTRONIUM_NANITES.getAmount(8)).build());
        output.accept(base(TRANSCENDENT_METAL_NANITES.id(), Tier.UIV, 160).machine(Machines.NANO_FORGE)
                .unlock(Progression.tierKey(Tier.UIV, "factory"))
                .input(NEUTRONIUM_NANITES.getAmount(4)).input(TRANSCENDENT_METAL_PLATE.getAmount(72)).input(UIV_CIRCUIT.getAmount(4))
                .fluidInput(Fluids.UU_MATTER, 16_000).output(TRANSCENDENT_METAL_NANITES.getAmount(8)).build());
        output.accept(forge(SILVER_NANITES, Tier.UEV, 100)
                .input(NEUTRONIUM_NANITES.getAmount(1)).input(SILVER_PLATE.getAmount(64)).input(SiliconWafer.getAmount(8))
                .fluidInput(Fluids.UU_MATTER, 4_000).output(SILVER_NANITES.getAmount(8)).build());
        output.accept(forge(GOLD_NANITES, Tier.UIV, 120)
                .input(SILVER_NANITES.getAmount(2)).input(GOLD_PLATE.getAmount(64)).input(TRANSCENDENT_METAL_NANITES.getAmount(1))
                .fluidInput(Fluids.UU_MATTER, 8_000).output(GOLD_NANITES.getAmount(8)).build());
        output.accept(forge(SPACETIME_NANITES, Tier.UXV, 160)
                .input(TRANSCENDENT_METAL_NANITES.getAmount(2)).input(SPACETIME_PLATE.getAmount(72)).input(UXV_CIRCUIT.getAmount(2))
                .fluidInput(Fluids.UU_MATTER, 16_000).output(SPACETIME_NANITES.getAmount(8)).build());
        output.accept(forge(ETERNITY_NANITES, Tier.MAX, 240)
                .input(SPACETIME_NANITES.getAmount(2)).input(ETERNITY_ALLOY_PLATE.getAmount(72)).input(MAX_CIRCUIT.getAmount(2))
                .fluidInput(Fluids.UU_MATTER, 24_000).output(ETERNITY_NANITES.getAmount(8)).build());
        output.accept(stargateNanites(SILICON_PHASE_CONTROL_NANITES)
                .input(SiliconWafer.getAmount(24)).input(NEUTRONIUM_NANITES.getAmount(2)).input(MAX_CIRCUIT.getAmount(1))
                .fluidInput(Fluids.UU_MATTER, 8_000).output(SILICON_PHASE_CONTROL_NANITES.getAmount(8)).build());
        output.accept(stargateNanites(COPPER_WINDING_NANITES)
                .input(COPPER_FINE_WIRE.getAmount(64)).input(TRANSCENDENT_METAL_NANITES.getAmount(2)).input(GOLD_NANITES.getAmount(2))
                .fluidInput(Fluids.UU_MATTER, 8_000).output(COPPER_WINDING_NANITES.getAmount(8)).build());
        output.accept(stargateNanites(MAGMATTER_FIELD_NANITES)
                .input(MAGMATTER_PLATE.getAmount(16)).input(ETERNITY_NANITES.getAmount(2)).input(SPACETIME_NANITES.getAmount(2))
                .fluidInput(Fluids.UU_MATTER, 16_000).output(MAGMATTER_FIELD_NANITES.getAmount(8)).build());
    }

    static Item circuitComponent(Tier tier) {
        return switch (tier) {
            case UEV -> CARBON_NANITES;
            case UIV -> NEUTRONIUM_NANITES;
            case UMV -> TRANSCENDENT_METAL_NANITES;
            case UXV -> GOLD_NANITES;
            case OpV, MAX -> SPACETIME_NANITES;
            default -> AdvancedComponent;
        };
    }

    private static Recipe.Builder forge(Item product, Tier tier, int ticks) {
        return base(product.id(), tier, ticks).machine(Machines.NANO_FORGE)
                .unlock(Progression.tierKey(tier, "factory"));
    }

    private static Recipe.Builder stargateNanites(Item product) {
        return base(product.id(), Tier.MAX, 160).machine(Machines.NANO_FORGE).unlock("stargate.quantum");
    }

    private static Recipe.Builder base(String id, Tier tier, int ticks) {
        return Recipe.builder(id).category("Nanite fabrication").realismTier(RealismTier.TIER_5)
                .tier(tier).energy(Recipe.euPerTick(tier)).duration(ticks).parallel(1);
    }
}
