package de.stevee.greggame.domain.quest;


import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.crafting.RecipeRegistry;

import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.item.Items;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class QuestServiceTest {
    private final QuestService quests = QuestService.getInstance();

    @Test
    void factoryMilestoneRequiresACompletedRecipeAtTheStationsRatedVoltage() {
        ContentBootstrap.initialize();
        var original = quests.snapshot();
        var lvFactory = Quests.MAIN_LV_FACTORY;
        try {
            quests.restore(QuestTestState.through(Quests.MAIN_LV_INFRASTRUCTURE.id()));
            var recipe = RecipeRegistry.get("Aluminium Plate Forming");
            assertTrue(recipe.commissions(Machines.BENDER));

            quests.recordRecipeCompleted(recipe.id(), Machines.MACERATOR, java.util.Map.of(), 200);
            quests.recordRecipeCompleted(recipe.id(), Machines.BENDER, java.util.Map.of(), 0);
            assertFalse(quests.isObjectiveComplete(lvFactory.id(), 0));
            assertFalse(quests.hasUnlock(Progression.tierKey(Progression.Tier.MV, "parts")));

            quests.recordRecipeCompleted(recipe.id(), Machines.BENDER, java.util.Map.of(), 200);
            assertEquals(QuestService.Status.COMPLETED, quests.getStatus(lvFactory.id()));
            assertTrue(quests.hasUnlock(Progression.tierKey(Progression.Tier.MV, "parts")));
            var saved = quests.snapshot();
            quests.restore(QuestService.ProgressSnapshot.empty());
            quests.restore(saved);
            assertEquals(QuestService.Status.COMPLETED, quests.getStatus(lvFactory.id()));
        } finally {
            quests.restore(original);
        }
    }

    @Test
    void rewardClaimAddsOneChapterEvenWithFullInventory() {
        ContentBootstrap.initialize();
        var original = quests.snapshot();
        int planks = Items.Planks.getQuantity();
        int coal = Items.Coal.getQuantity();
        String questId = Quests.MAIN_STARTER_WOOD.id();
        try {
            Items.Planks.restoreQuantity(0);
            Items.Coal.restoreQuantity(Items.Coal.getCapacity());
            quests.restore(QuestService.ProgressSnapshot.empty());
            assertThrows(IllegalStateException.class, () -> quests.claimReward(questId));

            quests.recordItemProduced(Items.Wood.id(), 5);
            assertTrue(quests.hasUnlock("tools.starter"));
            assertEquals(QuestService.RewardStatus.AVAILABLE, quests.getRewardStatus(questId));
            assertNull(StoryArchive.claimedReward(questId));

            assertTrue(quests.claimReward(questId));
            assertFalse(quests.claimReward(questId));
            assertEquals("last-shift", StoryArchive.claimedReward(questId).id());
            assertEquals(0, Items.Planks.getQuantity());
            assertEquals(Items.Coal.getCapacity(), Items.Coal.getQuantity());
            assertEquals(QuestService.RewardStatus.CLAIMED, quests.getRewardStatus(questId));
        } finally {
            Items.Planks.restoreQuantity(planks);
            Items.Coal.restoreQuantity(coal);
            quests.restore(original);
        }
    }

    @Test
    void campaignIsValidAndStarterObjectiveAwardsOnlyOnce() {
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
            assertNull(de.stevee.greggame.domain.crafting.RecipeRegistry.get("Rubber"),
                    "Natural rubber is a raw feedstock, not a charcoal-and-copper synthesis product");
            quests.restore(QuestService.ProgressSnapshot.empty());
            quests.setCompletionListener(ignored -> completions.incrementAndGet());

            assertEquals(QuestService.Status.AVAILABLE, quests.getStatus("main.starter-wood"));
            assertEquals(QuestService.Status.HIDDEN, quests.getStatus("main.first-tools"));
            quests.recordItemProduced("Wood", 5);

            assertEquals(QuestService.Status.COMPLETED, quests.getStatus("main.starter-wood"));
            assertEquals(QuestService.Status.AVAILABLE, quests.getStatus("main.first-tools"));
            assertEquals(QuestService.Status.HIDDEN, quests.getStatus("main.essentials"));
            assertEquals(1, completions.get(), "Gathering wood should only award the wood quest");

            quests.recordItemProduced("Wood", 5);
            assertEquals(1, completions.get(), "Completed quests must not be completed twice");
        } finally {
            quests.setCompletionListener(null);
            quests.restore(original);
        }
    }

    @Test
    void earlyObjectivesUnlockAfterTheirPrerequisitesAndEarnAchievementsAcrossRestore() {
        ContentBootstrap.initialize();
        var original = quests.snapshot();
        var tool = Achievements.visible().stream()
                .filter(achievement -> achievement.milestone() == Quests.MAIN_FIRST_TOOLS)
                .findFirst().orElseThrow();
        AtomicInteger completions = new AtomicInteger();
        try {
            quests.restore(QuestService.ProgressSnapshot.empty());
            quests.recordRecipeCompleted("Omnitool Wooden", Machines.CRAFTING_TABLE, java.util.Map.of(), 0);
            String toolQuest = Quests.MAIN_FIRST_TOOLS.id();
            assertEquals(QuestService.Status.HIDDEN, quests.getStatus(toolQuest));
            assertEquals(1, quests.getProgress(toolQuest, 0));
            assertFalse(tool.earned());

            var saved = quests.snapshot();
            quests.restore(QuestService.ProgressSnapshot.empty());
            quests.restore(saved);
            quests.setCompletionListener(ignored -> completions.incrementAndGet());
            quests.recordItemProduced("Wood", 5);

            assertEquals(2, completions.get(), "Both milestones should be awarded exactly once");
            assertTrue(tool.earned());
            var completed = quests.snapshot();
            quests.restore(QuestService.ProgressSnapshot.empty());
            quests.restore(completed);
            assertTrue(tool.earned());
            assertTrue(quests.isObjectiveComplete(toolQuest, 0));
            assertEquals(2, completions.get(), "Loading the world should not re-award milestones");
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
