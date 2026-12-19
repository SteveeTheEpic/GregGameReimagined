package de.stevee.greggame.data.recipe;

import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.item.Tool;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.progression.Progression.Tier;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class EndgameRecipeCosts {
    private EndgameRecipeCosts() { }

    static void apply(List<Recipe> recipes) {
        var progression = Progression.getInstance();
        Map<Item, Tier> productTiers = new HashMap<>();
        for (Tier tier : Tier.values()) {
            productTiers.put(progression.casing(tier), tier);
            productTiers.put(progression.circuit(tier), tier);
        }
        productTiers.put(Items.MAX_CASING, Tier.MAX);
        productTiers.put(Items.NANOCHIP_MESH_CASING, Tier.UEV);
        Items.NANOCHIP_MODULES.values().forEach(module -> productTiers.put(module, Tier.UEV));

        for (Recipe recipe : recipes) {
            // Alloy dust mixes retain their chemical composition. Bulk stock is charged at smelting.
            if (recipe.isResourceExtraction() || recipe.id().endsWith(" Alloy Dust")) continue;
            Tier tier = Tier.ULV;
            for (Item product : recipe.itemOutputs().keySet()) {
                Tier productTier = productTier(product, recipe, productTiers, progression);
                if (productTier.ordinal() > tier.ordinal()) tier = productTier;
            }
            if (tier.bulkFoundryStockPerBatch() > 0) {
                recipe.addItem(Items.FOUNDRY_STOCK.getAmount(tier.bulkFoundryStockPerBatch()));
            }
        }
    }

    private static Tier productTier(Item item, Recipe recipe, Map<Item, Tier> productTiers, Progression progression) {
        Tier known = productTiers.get(item);
        if (known != null) return known;
        if (item instanceof Machine machine) return progression.tierForVoltage(machine.getVoltageTier().ordinal());
        if (item instanceof Tool tool) return tool.getProgressionTier();
        if (item.material() != null) return progression.materialTier(item.material().id());
        return progression.tierForVoltage(recipe.voltage().ordinal());
    }
}
