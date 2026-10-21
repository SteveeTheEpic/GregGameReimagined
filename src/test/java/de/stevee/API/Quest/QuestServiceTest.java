package de.stevee.API.Quest;


import de.stevee.API.Progression.Progression;
import de.stevee.API.services.QuestService;
import de.stevee.API.Craft.RecipeRegistry;

import de.stevee.API.Craft.Recipe;
import de.stevee.API.Registry.ContentBootstrap;
import de.stevee.API.Items.Items;
import de.stevee.API.Machine.Machines;
import de.stevee.API.Progression.Progression.Tier;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class QuestServiceTest {
    private final QuestService quests = QuestService.getInstance();

    @Test
    void campaignIsValidAndStarterObjectivesDoNotCascadeAcrossEvents() {
        ContentBootstrap.initialize();
        var original = quests.snapshot();
        AtomicInteger completions = new AtomicInteger();
        try {
            assertTrue(quests.validate().isEmpty());
            assertTrue(quests.getDefinitions().stream().map(QuestDefinition::id).toList()
                    .containsAll(java.util.List.of("side.chemical-feedstocks", "side.sulfuric-acid",
                            "side.polymer-chemistry", "side.hydrometallurgy",
                            "side.semiconductor-fabrication", "main.lv-fuel", "main.mv-fuel",
                            "main.zpm-fuel", "side.naquadah-fuel")));
            assertTrue(quests.getDefinition("main.lv-infrastructure")
                    .prerequisites().contains("main.lv-fuel"));
            assertTrue(quests.getDefinition("main.mv-infrastructure")
                    .prerequisites().contains("main.mv-fuel"));
            assertTrue(quests.getDefinition("main.zpm-infrastructure")
                    .prerequisites().containsAll(java.util.List.of(
                            "main.zpm-fuel", "side.naquadah-fuel")));
            assertEquals(QuestDefinition.PrerequisiteMode.ANY,
                    quests.getDefinition("main.zpm-infrastructure").prerequisiteMode());
            assertFalse(quests.getDefinition("main.zpm-fuel").mandatory(),
                    "Plasma is one of two optional ZPM fuel branches");
            assertFalse(quests.getDefinition("side.naquadah-fuel").mandatory(),
                    "Naquadah fuel is an optional alternative to the plasma generator path");
            assertEquals(java.util.List.of("main.zpm-components", "side.platinum-industry",
                            "side.enriched-naquadah"),
                    quests.getDefinition("side.naquadah-fuel").prerequisites());
            var zpmComponents = QuestTestState.through("main.zpm-components").completed();
            QuestDefinition zpmInfrastructure = quests.getDefinition("main.zpm-infrastructure");
            assertFalse(zpmInfrastructure.prerequisitesMet(zpmComponents));
            var plasmaPath = new java.util.HashSet<>(zpmComponents);
            plasmaPath.add("main.zpm-fuel");
            assertTrue(zpmInfrastructure.prerequisitesMet(plasmaPath));
            var naquadahPath = new java.util.HashSet<>(zpmComponents);
            naquadahPath.add("side.naquadah-fuel");
            assertTrue(zpmInfrastructure.prerequisitesMet(naquadahPath));
            assertTrue(quests.getDefinition("main.first-generator").rewards()
                    .contains("tier.lv.machines"));
            assertTrue(quests.getDefinition("main.first-generator").rewards()
                    .contains("tier.lv.parts"));
            assertEquals("tier.lv.machines",
                    RecipeRegistry.byId().get(Machines.COKE_OVEN.getName()).getRequiredUnlockKey());
            assertNull(de.stevee.API.Craft.RecipeRegistry.get("Rubber"),
                    "Natural rubber is a raw feedstock, not a charcoal-and-copper synthesis product");
            quests.restore(QuestService.ProgressSnapshot.empty());
            quests.setCompletionListener(ignored -> completions.incrementAndGet());

            assertEquals(QuestService.Status.AVAILABLE, quests.getStatus("main.starter-wood"));
            assertEquals(QuestService.Status.HIDDEN, quests.getStatus("main.first-tools"));
            quests.recordItemProduced("Wood", 5);

            assertEquals(QuestService.Status.COMPLETED, quests.getStatus("main.starter-wood"));
            assertEquals(QuestService.Status.AVAILABLE, quests.getStatus("main.first-tools"));
            assertEquals(QuestService.Status.HIDDEN, quests.getStatus("main.essentials"));
            assertEquals(1, completions.get(), "One event batch should complete only the quest eligible at its start");

            quests.recordItemProduced("Wood", 5);
            assertEquals(1, completions.get(), "Completed quests must not be completed twice");
        } finally {
            quests.setCompletionListener(null);
            quests.restore(original);
        }
    }

    @Test
    void objectiveProgressSurvivesSnapshotRestore() {
        ContentBootstrap.initialize();
        var original = quests.snapshot();
        try {
            quests.restore(QuestService.ProgressSnapshot.empty());
            quests.recordItemProduced("Wood", 2);
            var saved = quests.snapshot();

            quests.restore(QuestService.ProgressSnapshot.empty());
            quests.restore(saved);
            assertEquals(2, quests.getProgress("main.starter-wood", 0));
            assertEquals(QuestService.Status.IN_PROGRESS, quests.getStatus("main.starter-wood"));

            quests.recordItemProduced("Wood", 3);
            assertEquals(QuestService.Status.COMPLETED, quests.getStatus("main.starter-wood"));
        } finally {
            quests.restore(original);
        }
    }

    @Test
    void matrixRecipeIsLockedUntilMvInfrastructureIsCompleted() {
        ContentBootstrap.initialize();
        var original = quests.snapshot();
        try {
            quests.restore(QuestService.ProgressSnapshot.empty());
            Recipe matrixRecipe = RecipeRegistry.byId().get("Titanium Pattern Matrix");
            assertNotNull(matrixRecipe);
            assertEquals(Progression.tierKey(Progression.Tier.MV, "factory"),
                    matrixRecipe.getRequiredUnlockKey());
            assertFalse(matrixRecipe.isProgressionUnlocked());

            quests.restore(QuestTestState.through("main.mv-infrastructure"));
            assertTrue(matrixRecipe.isProgressionUnlocked());
        } finally {
            quests.restore(original);
        }
    }
}
