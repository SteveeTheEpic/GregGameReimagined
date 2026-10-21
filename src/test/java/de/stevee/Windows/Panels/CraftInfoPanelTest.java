package de.stevee.Windows.Panels;

import de.stevee.API.Craft.RecipeRegistry;
import de.stevee.API.Craft.CraftMultiplier;

import de.stevee.API.Registry.ContentBootstrap;
import de.stevee.API.Craft.Recipe;
import de.stevee.API.Craft.RecipeCatalog;
import de.stevee.API.Autocrafting.RecipeChainPlanner;
import de.stevee.API.Render.UI.ModifierState;
import de.stevee.API.Items.Item;
import de.stevee.API.Items.Items;
import de.stevee.API.Machine.Machines;
import de.stevee.API.Process.ProcessManager;
import de.stevee.API.Render.CraftabilityStyle;
import com.googlecode.lanterna.TextColor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

class CraftInfoPanelTest {
    @Test
    void craftRowsProvideTheirActionListLabelToTheRenderer() {
        ContentBootstrap.initialize();
        CraftPanel panel = new CraftPanel(new CraftInfoPanel());
        Runnable selectedRow = panel.getResults().getSelectedItem();

        assertNotNull(selectedRow);
        String label = selectedRow.toString();
        assertTrue(label.matches("\\[[^]]+\\] .+"),
                "ActionListBox row toString() carries the label consumed by its renderer");
        assertFalse(label.isBlank());
        assertFalse(label.contains(" EU"));
        assertFalse(label.contains(" ms"));
    }

    @Test
    void menuAndDetailsUseCanonicalNamesAndSearchIgnoresInternalMachineRecipeIds() {
        ContentBootstrap.initialize();
        assertTrue(RecipeCatalog.validate().isEmpty(),
                () -> String.join("\n", RecipeCatalog.validate()));
        CraftInfoPanel information = new CraftInfoPanel();
        CraftPanel panel = new CraftPanel(information);
        java.util.Set<String> displayedNames = new java.util.HashSet<>();
        for (int index = 0; index < panel.getRecipeList().getItemCount(); index++) {
            String label = panel.getRecipeList().getItemAt(index).toString();
            assertTrue(label.matches("\\[[A-Z ]+\\] .+"), label);
            String name = label.substring(label.indexOf(']') + 2);
            assertTrue(displayedNames.add(name), "Duplicate menu display name: " + name);
            Recipe entry = RecipeRegistry.all().stream()
                    .filter(craft -> craft.displayName().equals(name)).findFirst().orElseThrow();
            assertEquals(entry.getReadiness().status().label() + " " + name, label);
        }
        Recipe turbineRecipe = RecipeRegistry.byId().get("ULV Generator");

        assertNotNull(turbineRecipe);
        assertEquals("Steam Turbine", turbineRecipe.displayName());
        panel.getSearchBox().setText("steam turbine");

        assertEquals(1, panel.getRecipeList().getItemCount());
        Runnable turbineRow = panel.getRecipeList().getItemAt(0);
        assertEquals(turbineRecipe.getReadiness().status().label() + " Steam Turbine",
                turbineRow.toString());
        assertSame(turbineRecipe, panel.getSelectedRecipe());
        assertEquals("Steam Turbine", information.getVisibleLines(100, 40).getFirst());
        assertTrue(String.join("\n", information.getVisibleLines(100, 40))
                .contains("Availability: " + turbineRecipe.getReadiness().status().label()));

        panel.getSearchBox().setText("LV Macerator");
        assertEquals(1, panel.getRecipeList().getItemCount());
        Recipe macerator = RecipeRegistry.all().stream()
                .filter(craft -> craft.displayName().equals("LV Macerator")).findFirst().orElseThrow();
        assertEquals(macerator.getReadiness().status().label() + " LV Macerator",
                panel.getRecipeList().getItemAt(0).toString());
        assertEquals("LV Macerator", information.getVisibleLines(100, 40).getFirst());
    }

    @Test
    void boilerPreEnergyUsesTheRegisteredReachableMotorUnderItsCanonicalName() {
        ContentBootstrap.initialize();
        Recipe boiler = de.stevee.API.Craft.RecipeRegistry.get("Boiler");
        Recipe motor = de.stevee.API.Craft.RecipeRegistry.get("Primitive Motor");
        assertNotNull(boiler);
        assertNotNull(motor);
        assertSame(Items.Motor, boiler.itemInputs().keySet().stream()
                .filter(Items.Motor::equals).findFirst().orElse(null));
        assertEquals(1, boiler.itemInputs().get(Items.Motor));
        assertEquals("Electric Motor", Items.Motor.id());
        assertEquals("Electric Motor", Items.Motor.displayName());
        assertSame(Items.Motor, de.stevee.API.Items.ItemRegistry.get("Electric Motor"));
        assertSame(Items.Motor, motor.itemOutputs().keySet().stream()
                .filter(Items.Motor::equals).findFirst().orElse(null));
        assertEquals("Primitive Motor", motor.id());
        assertEquals("Electric Motor", motor.displayName());
        assertEquals("Electric Motor", RecipeRegistry.byId().get("Primitive Motor").displayName());
        assertEquals(0, boiler.energyPerTick());
        assertEquals(de.stevee.API.Machine.Machines.CRAFTING_TABLE, boiler.machine());

        RecipeChainPlanner.Plan motorPlan = new RecipeChainPlanner()
                .plan("Electric Motor", 1, "Primitive Motor");
        assertTrue(motorPlan.steps().stream()
                .anyMatch(step -> step.recipeId().equals("Primitive Motor")));

        CraftInfoPanel information = new CraftInfoPanel();
        CraftPanel panel = new CraftPanel(information);
        panel.getSearchBox().setText("Electric Motor");
        assertEquals(1, panel.getRecipeList().getItemCount());
        Recipe motorCraft = RecipeRegistry.byId().get("Primitive Motor");
        assertEquals("[MISSING INPUTS] Electric Motor", panel.getRecipeList().getItemAt(0).toString());
        assertSame(RecipeRegistry.byId().get("Primitive Motor"), panel.getSelectedRecipe());
        assertEquals("Electric Motor", information.getVisibleLines(100, 40).getFirst());
        Map<Item, Integer> previous = new java.util.LinkedHashMap<>();
        motor.itemInputs().keySet().forEach(item -> previous.put(item, item.getQuantity()));
        try {
            motor.itemInputs().forEach((item, amount) -> item.restoreQuantity(amount));
            panel.refreshAvailabilityNow();
            assertEquals("[READY] Electric Motor", panel.getRecipeList().getItemAt(0).toString());
            assertTrue(String.join("\n", information.getVisibleLines(100, 40))
                    .contains("Availability: [READY]"));
            motor.itemInputs().forEach((item, amount) -> item.subQuantity(amount));
            panel.refreshAvailabilityNow();
            assertEquals("[MISSING INPUTS] Electric Motor", panel.getRecipeList().getItemAt(0).toString());
        } finally {
            previous.forEach(Item::restoreQuantity);
        }
    }

    @Test
    void informationPanelHasAVisibleLayoutAndUsesTheSelectedRecipePlan() {
        CraftInfoPanel panel = new CraftInfoPanel();
        int originalWood = Items.Wood.getQuantity();
        try {
            Items.Wood.restoreQuantity(1);
            panel.setInformation(RecipeRegistry.byId().get("Planks"));

            assertTrue(panel.getRoot().getPreferredSize().getColumns() >= 24);
            assertTrue(panel.getRoot().getPreferredSize().getRows() >= 1);
            assertEquals(1, panel.getRoot().getChildCount(),
                    "The information content is part of the crafting layout, not a hidden floating window");
            assertTrue(RecipeRegistry.byId().get("Planks").getPlan().craftable());
            assertEquals(TextColor.ANSI.GREEN_BRIGHT, panel.getAvailabilityColor());
            assertEquals(TextColor.ANSI.GREEN_BRIGHT, CraftabilityStyle.foreground(true));

            Items.Wood.restoreQuantity(0);
            panel.setInformation(RecipeRegistry.byId().get("Planks"));
            assertFalse(RecipeRegistry.byId().get("Planks").getPlan().craftable());
            assertEquals(TextColor.ANSI.WHITE, panel.getAvailabilityColor());
            assertEquals(TextColor.ANSI.WHITE, CraftabilityStyle.foreground(false));
        } finally {
            Items.Wood.restoreQuantity(originalWood);
        }
    }

    @Test
    void informationPanelScrollsThroughEveryInputAndOutputAndResetsForNewRecipes() {
        CraftInfoPanel panel = new CraftInfoPanel();
        Recipe recipe = new Recipe("Scroll test " + UUID.randomUUID());
        List<Item> inputs = new ArrayList<>();
        List<Item> outputs = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            Item input = new Item("Scroll Input " + i);
            input.addQuantity(1);
            Item output = new Item("Scroll Output " + i);
            recipe.addItem(input, 1).addOutput(output, 1);
            inputs.add(input);
            outputs.add(output);
        }
        panel.setInformation(recipe);

        var oneRow = panel.getVisibleLines(32, 1);
        assertEquals(1, oneRow.size());
        assertFalse(oneRow.getFirst().isBlank());

        List<String> pages = new ArrayList<>();
        for (int page = 0; page < 40; page++) {
            pages.addAll(panel.getVisibleLines(32, 4));
            panel.scrollBy(3);
        }
        String rendered = String.join("\n", pages);
        inputs.forEach(item -> assertTrue(rendered.contains(item.name), item.name));
        outputs.forEach(item -> assertTrue(rendered.contains(item.name), item.name));

        Recipe next = new Recipe("Next scroll test").addItem(
                new Item("Next input"), 1).addOutput(new Item("Next output"), 1);
        panel.setInformation(next);
        List<String> resetView = panel.getVisibleLines(80, 4);
        assertEquals("Next scroll test", resetView.getFirst());
        assertTrue(String.join("\n", resetView).contains("Next scroll"));
    }

    @Test
    void customMultiplierAndKeyboardModifiersRefreshTheExactPreviewAndRejectOverflow() {
        Item input = new Item("Multiplier preview input " + UUID.randomUUID());
        Item output = new Item("Multiplier preview output " + UUID.randomUUID());
        input.addQuantity(1_024);
        Recipe recipe = new Recipe("Multiplier preview " + UUID.randomUUID())
                .addItem(input, 1).addOutput(output, 2)
                .setMaximumParallel(1_024).setCraftDurationTicks(50);
        CraftInfoPanel information = new CraftInfoPanel();
        ModifierState modifiers = new ModifierState();
        CraftPanel panel = new CraftPanel(information, modifiers);
        for (int index = 0; index < panel.getRecipeList().getItemCount(); index++) {
            if (panel.getRecipeList().getItemAt(index).toString().endsWith("] " + recipe.getId())) {
                panel.getRecipeList().setSelectedIndex(index);
                break;
            }
        }
        try {
            panel.getMultiplierInput().setText("4");
            modifiers.observe(new com.googlecode.lanterna.input.KeyStroke('x', true, true, false));
            panel.refreshMultiplierState();
            List<String> lines = information.getVisibleLines(100, 40);
            String rendered = String.join("\n", lines);
            assertTrue(rendered.contains("Requested crafts: x800"));
            assertTrue(rendered.contains(input.displayName() + " x1 -> x800"));
            assertTrue(rendered.contains(output.displayName() + " x2 -> x1600"));
            assertEquals("Effective: x800", panel.getMultiplierStatus().getText());

            modifiers.resetKeyboardModifiers();
            panel.getMultiplierInput().setText("3Bb");
            panel.refreshMultiplierState();
            assertEquals(3_000_000_000L, panel.effectiveMultiplier());
            assertEquals("Effective: x3000000000", panel.getMultiplierStatus().getText());

            modifiers.observe(new com.googlecode.lanterna.input.KeyStroke('x', true, true, false));
            panel.getMultiplierInput().setText("9223372036854775807");
            panel.refreshMultiplierState();
            assertTrue(panel.getMultiplierStatus().getText().contains("exceeds "
                    + CraftMultiplier.MAXIMUM));
            assertTrue(String.join("\n", information.getVisibleLines(100, 40))
                    .contains("INVALID MULTIPLIER"));
            ProcessManager.getInstance().clearHistory();
            panel.craftSelected();
            assertTrue(ProcessManager.getInstance().getActive().isEmpty());
            assertEquals(1_024, input.getQuantity());
            assertEquals(0, output.getQuantity());
        } finally {
            ProcessManager.getInstance().cancelAll();
            ProcessManager.getInstance().clearHistory();
            modifiers.reset();
            input.restoreQuantity(0);
            output.restoreQuantity(0);
        }
    }
}
