package de.stevee.greggame.domain.progression;

import de.stevee.greggame.domain.item.ItemStack;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.progression.Progression.Tier;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public enum GeologicalDeposit {
    RIVER_GRAVEL_BAR("River Gravel Bar", Tier.LV, 80),
    SALT_FLATS("Salt Flats", Tier.LV, 120),
    IRON_RIDGE("Iron Ridge", Tier.MV, 100),
    COPPER_BASIN("Copper Basin", Tier.MV, 140),
    TUNGSTEN_RANGE("Tungsten Range", Tier.HV, 180),
    LEAD_SILVER_BASIN("Lead-Silver Basin", Tier.HV, 130);

    private final String siteName;
    private final Tier tier;
    private final int extractionTicks;

    GeologicalDeposit(String siteName, Tier tier, int extractionTicks) {
        this.siteName = siteName;
        this.tier = tier;
        this.extractionTicks = extractionTicks;
    }

    public String siteName() { return siteName; }
    public Tier tier() { return tier; }
    public int extractionTicks() { return extractionTicks; }
    public long waterPerBatch() {
        return switch (this) {
            case RIVER_GRAVEL_BAR -> 500;
            case SALT_FLATS -> 1_000;
            default -> 0;
        };
    }

    public List<ItemStack> yields() {
        return switch (this) {
            case RIVER_GRAVEL_BAR -> List.of(Items.Gravel.getAmount(12), Items.Flint.getAmount(3));
            case SALT_FLATS -> List.of(Items.Salt.getAmount(8), Items.Sulfur.getAmount(3), Items.Limestone.getAmount(2));
            case IRON_RIDGE -> List.of(Items.IRON_ORE.getAmount(16), Items.NICKEL_ORE.getAmount(4), Items.COPPER_ORE.getAmount(2));
            case COPPER_BASIN -> List.of(Items.COPPER_ORE.getAmount(16), Items.TIN_ORE.getAmount(6), Items.GOLD_ORE.getAmount(1));
            case TUNGSTEN_RANGE -> List.of(Items.Coal.getAmount(24), Items.TUNGSTEN_ORE.getAmount(8), Items.CHROME_ORE.getAmount(2));
            case LEAD_SILVER_BASIN -> List.of(Items.LEAD_ORE.getAmount(12), Items.SILVER_ORE.getAmount(4), Items.ZINC_ORE.getAmount(6));
        };
    }

    public String yieldDescription() {
        return yields().stream().map(stack -> "%d %s".formatted(stack.quantity(), stack.item().displayName()))
                .collect(Collectors.joining(", "));
    }

    public String surveyRecipe() { return "Prospect " + siteName; }
    public String extractionRecipe() { return tier.getVoltage() + " " + siteName + " Survey"; }
    public String unlock() { return "deposit." + name().toLowerCase(Locale.ROOT).replace('_', '-'); }
    public String questId() { return "side." + unlock(); }
}
