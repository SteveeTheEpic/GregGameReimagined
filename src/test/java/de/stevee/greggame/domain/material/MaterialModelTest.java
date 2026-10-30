package de.stevee.greggame.domain.material;

import de.stevee.greggame.domain.crafting.RecipeRegistry;

import de.stevee.greggame.domain.crafting.autocrafting.RecipeChainPlanner;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MaterialModelTest {
    @Test
    void elementsAndAlloysHaveDistinctCategoriesAndChromiumKeepsItsStableId() {
        Material chromium = Materials.materialRegistry.get("Chrome");
        assertNotNull(chromium);
        assertEquals(Material.Category.ELEMENT, chromium.category());
        assertEquals("Chromium", chromium.displayName());
        assertEquals("Cr", chromium.chemicalSymbol());
        assertEquals(24, chromium.atomicNumber());

        assertEquals(Material.Category.ELEMENT, Materials.materialRegistry.get("Titanium").category());
        assertEquals(Material.Category.ELEMENT, Materials.materialRegistry.get("Tungsten").category());
        assertEquals(Material.Category.ALLOY, Materials.materialRegistry.get("Stainless Steel").category());
        assertEquals(Material.Category.ALLOY, Materials.materialRegistry.get("Bronze").category());
        assertEquals(Material.Category.SPECULATIVE, Materials.materialRegistry.get("Neutronium").category());
        assertEquals("", Materials.materialRegistry.get("Stainless Steel").chemicalSymbol());
        assertEquals(0, Materials.materialRegistry.get("Stainless Steel").atomicNumber());

        assertEquals("Chromium Ingot", de.stevee.greggame.domain.item.Items.find("Chrome Ingot").displayName());
    }

    @Test
    void chromiumExtractionAndRepresentativeAlloyRecipesUseCoherentInputs() {
        ContentBootstrap.initialize();
        assertFalse(RecipeRegistry.byId().containsKey("Chrome Alloy Dust"));
        assertFalse(RecipeRegistry.byId().containsKey("Tungsten Alloy Dust"));
        assertFalse(RecipeRegistry.byId().containsKey("Titanium Alloy Dust"));

        var crushing = RecipeRegistry.byId().get("Chromium Ore Crushing");
        var concentration = RecipeRegistry.byId().get("Chromium Concentration");
        var reduction = RecipeRegistry.byId().get("Chromium Reduction");
        var smelting = RecipeRegistry.byId().get("Chrome Dust Smelting");
        assertNotNull(crushing);
        assertNotNull(concentration);
        assertNotNull(reduction);
        assertNotNull(smelting);
        assertTrue(crushing.getProducts().containsKey(de.stevee.greggame.domain.item.Items.find("Chrome Crushed Ore")));
        assertTrue(concentration.getIngredients().containsKey(de.stevee.greggame.domain.item.Items.find("Chrome Crushed Ore")));
        assertTrue(reduction.getIngredients().containsKey(de.stevee.greggame.domain.item.Items.find("Chrome Concentrate")));
        assertTrue(smelting.getProducts().containsKey(de.stevee.greggame.domain.item.Items.find("Chrome Ingot")));

        var steel = RecipeRegistry.byId().get("Steel Alloy Dust");
        assertTrue(steel.getIngredients().containsKey(de.stevee.greggame.domain.item.Items.find("Iron Ingot")));
        assertTrue(steel.getIngredients().containsKey(de.stevee.greggame.domain.item.Items.Charcoal));
        assertFalse(RecipeRegistry.byId().containsKey("Coke from Coal"));
        assertFalse(RecipeRegistry.byId().containsKey("Rubber"));
        assertEquals(de.stevee.greggame.domain.machine.Machines.COKE_OVEN,
                RecipeRegistry.byId().get("Coal Carbonization and Tar Recovery").getRequiredMachine());
        var cokeRoute = new RecipeChainPlanner().plan("Coke", 1, null);
        assertEquals(List.of("Coal Carbonization and Tar Recovery"),
                cokeRoute.steps().stream().map(RecipeChainPlanner.Step::recipeId).toList());
        assertTrue(new RecipeChainPlanner().plan("Chrome Ingot", 1, null).steps().stream()
                .map(RecipeChainPlanner.Step::recipeId).toList()
                .containsAll(List.of("Chromium Ore Crushing", "Chromium Concentration",
                        "Chromium Reduction", "Chrome Dust Smelting")));
    }
}
