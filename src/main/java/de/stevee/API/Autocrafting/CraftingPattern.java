package de.stevee.API.Autocrafting;

import de.stevee.API.Items.Item;
import de.stevee.API.Items.Items;

import java.util.List;
import java.util.Objects;

public final class CraftingPattern extends Item {
    public static final int FORMAT_VERSION = 1;
    private final String id;
    private int formatVersion;
    private String customName;
    private String targetItemId;
    private long targetQuantity;
    private List<String> recipeIds;
    private String invalidReason;

    public CraftingPattern(String id, String customName, String targetItemId,
                           long targetQuantity, List<String> recipeIds) {
        this(id, customName, targetItemId, targetQuantity, recipeIds, FORMAT_VERSION);
    }

    public CraftingPattern(String id, String customName, String targetItemId,
                           long targetQuantity, List<String> recipeIds, int formatVersion) {
        super("Crafting Pattern " + Objects.requireNonNull(id), "Crafting Pattern " + id,
                true, 0, false);
        this.id = id;
        this.formatVersion = formatVersion;
        this.customName = validateName(customName);
        this.targetItemId = Objects.requireNonNullElse(targetItemId, "");
        this.targetQuantity = targetQuantity;
        this.recipeIds = List.copyOf(recipeIds);
        setCapacity(1);
        restoreQuantity(1);
    }

    public String getId() { return id; }
    public int getFormatVersion() { return formatVersion; }
    public String getCustomName() { return customName; }
    public String getTargetItemId() { return targetItemId; }
    public long getTargetQuantity() { return targetQuantity; }
    public List<String> getRecipeIds() { return recipeIds; }
    public String getInvalidReason() { return invalidReason; }
    public boolean isConfigured() { return !targetItemId.isBlank() && !recipeIds.isEmpty(); }

    public void rename(String name) {
        requireUnlocked();
        customName = validateName(name);
    }

    public void configure(String targetItemId, long quantity, List<String> recipeIds) {
        requireUnlocked();
        if (targetItemId == null || targetItemId.isBlank()) throw new IllegalArgumentException("A target item is required");
        if (quantity < 1) throw new IllegalArgumentException("Pattern output quantity must be positive");
        if (recipeIds == null || recipeIds.isEmpty()) throw new IllegalArgumentException("A recipe chain is required");
        this.targetItemId = targetItemId;
        this.targetQuantity = quantity;
        this.recipeIds = List.copyOf(recipeIds);
        formatVersion = FORMAT_VERSION;
        invalidReason = null;
    }

    public void markInvalid(String reason) {
        invalidReason = Objects.requireNonNullElse(reason, "Pattern configuration is invalid");
    }

    public void markValid() {
        invalidReason = null;
    }

    private static String validateName(String name) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Pattern name cannot be empty");
        String trimmed = name.trim();
        if (trimmed.length() > 64) throw new IllegalArgumentException("Pattern name cannot exceed 64 characters");
        return trimmed;
    }

    private static void requireUnlocked() {
        if (Items.TitaniumPatternMatrix.getAvailableQuantity() < 1) {
            throw new IllegalStateException("Recipe the Titanium Pattern Matrix to configure patterns");
        }
    }
}
