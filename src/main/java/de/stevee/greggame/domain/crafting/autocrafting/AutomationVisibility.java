package de.stevee.greggame.domain.crafting.autocrafting;

import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.quest.QuestDefinition;

public final class AutomationVisibility {
    private AutomationVisibility() { }

    public static boolean isDiscovered() {
        return Progression.networkVoltage().ordinal() >= Energy.VF.HV.ordinal();
    }

    public static boolean isDiscoveryRecipe(Recipe recipe) {
        return recipe.id().equals(Items.TitaniumPatternMatrix.id()) || recipe.id().equals(Items.BlankPattern.id());
    }

    public static boolean showsRecipe(Recipe recipe) {
        return !isDiscoveryRecipe(recipe) || isDiscovered();
    }

    public static boolean showsItem(Item item) {
        return item != Items.TitaniumPatternMatrix && item != Items.BlankPattern
                && !(item instanceof CraftingPattern) || isDiscovered();
    }

    public static boolean showsQuest(QuestDefinition quest) {
        return !quest.chapterId().equals("automation") || isDiscovered();
    }
}
