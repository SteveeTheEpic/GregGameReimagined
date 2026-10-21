package de.stevee.API.Machine;

import de.stevee.API.Items.Item;
import de.stevee.API.Items.Items;
import de.stevee.API.Progression.Progression;

public enum HeatingCoil {
    CUPRONICKEL("Cupronickel Coil", 1_800, 1, 1, Items.CUPRONICKEL_COIL),
    KANTHAL("Kanthal Coil", 2_700, 2, 1, Items.KANTHAL_COIL),
    NICHROME("Nichrome Coil", 3_600, 2, 2, Items.NICHROME_COIL),
    RTM_ALLOY("RTM Alloy Coil", 4_500, 4, 2, Items.RTM_ALLOY_COIL),
    HSS_G("HSS-G Coil", 5_400, 4, 4, Items.HSS_G_COIL),
    NAQUADAH("Naquadah Coil", 7_200, 8, 4, Items.NAQUADAH_COIL),
    TRINIUM("Trinium Coil", 9_001, 8, 8, Items.TRINIUM_COIL),
    TRITANIUM("Tritanium Coil", 10_800, 16, 8, Items.TRITANIUM_COIL);

    public static final int BLOCKS_PER_SET = 4;

    private final String displayName;
    private final int temperature;
    private final int level;
    private final int energyDiscount;
    private final Item item;

    HeatingCoil(String displayName, int temperature, int level, int energyDiscount, Item item) {
        this.displayName = displayName;
        this.temperature = temperature;
        this.level = level;
        this.energyDiscount = energyDiscount;
        this.item = item;
    }

    public String displayName() { return displayName; }
    public int temperature() { return temperature; }
    public int level() { return level; }
    public int energyDiscount() { return energyDiscount; }
    public Item item() { return item; }
    public int tier() { return ordinal(); }

    public static HeatingCoil fromTier(int tier) {
        if (tier < 0 || tier >= values().length) {
            throw new IllegalArgumentException("Heating coil tier is out of range");
        }
        return values()[tier];
    }

    public static int requiredTemperature(Progression.Tier materialTier) {
        int index = Math.max(0, materialTier.ordinal() - Progression.Tier.MV.ordinal());
        return values()[Math.min(index, values().length - 1)].temperature;
    }
}
