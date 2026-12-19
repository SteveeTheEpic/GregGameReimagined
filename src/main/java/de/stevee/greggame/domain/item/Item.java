package de.stevee.greggame.domain.item;

import de.stevee.greggame.application.service.GameMessages;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.state.GameStateLock;
import de.stevee.greggame.domain.quest.QuestService;
import lombok.Setter;

public class Item {

    private final String id;
    public final String name;
    private String displayName;
    public boolean showing;
    public int prevQuantity;
    public int quantity;
    private int capacity = Integer.MAX_VALUE;
    private int reservedInput;
    private int reservedOutput;
    public boolean farmable = false;
    @Setter
    public int requiredTier;
    private de.stevee.greggame.domain.material.Material material;

    public ItemStack getAmount(int amount) {
        return new ItemStack(this, amount);
    }

    public Item(String name) {
        this(name, name, false, 0);
    }

    public Item(String name, boolean showing) {
        this(name, name, showing, 0);
    }

    public Item(String name, boolean showing, int requiresTier) {
        this(name, name, showing, requiresTier);
        this.farmable = true;
    }

    public Item(String id, String displayName, boolean showing, int requiredTier) {
        this(id, displayName, showing, requiredTier, true);
    }

    protected Item(String id, String displayName, boolean showing, int requiredTier, boolean registerCanonical) {
        this(id, displayName, showing, requiredTier, registerCanonical, true);
    }

    protected Item(String id, String displayName, boolean showing, int requiredTier,
                   boolean registerCanonical, boolean trackRuntime) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Item identifier is required");
        if (displayName == null || displayName.isBlank()) throw new IllegalArgumentException("Item display name is required");
        if (requiredTier < 0) throw new IllegalArgumentException("Required tier cannot be negative");
        this.id = id;
        this.name = id;
        this.displayName = displayName;
        this.quantity = 0;
        this.requiredTier = requiredTier;
        this.showing = showing;
        if (registerCanonical) ItemRegistry.register(this);
        else if (trackRuntime) ItemRegistry.trackRuntime(this);
    }

    public void addQuantity(int Quantity) {
        synchronized (GameStateLock.LOCK) {
            if (Quantity < 0 || (long) quantity + Quantity > capacity - reservedOutput) {
                throw new IllegalStateException("Insufficient output capacity for " + name);
            }
            prevQuantity = quantity;
            quantity += Quantity;
        }
    }

    public void subQuantity(int Quantity) {
        synchronized (GameStateLock.LOCK) {
            if (Quantity < 0 || Quantity > getAvailableQuantity()) {
                throw new IllegalArgumentException("Quantity exceeds available stock for " + name);
            }
            prevQuantity = quantity;
            quantity -= Quantity;
        }
    }

    public int getAvailableQuantity() {
        synchronized (GameStateLock.LOCK) { return Math.max(0, quantity - reservedInput); }
    }
    public int getAvailableOutputCapacity() {
        synchronized (GameStateLock.LOCK) { return Math.max(0, capacity - quantity - reservedOutput); }
    }
    public int getCapacity() {
        synchronized (GameStateLock.LOCK) { return capacity; }
    }
    public int getQuantity() {
        synchronized (GameStateLock.LOCK) { return quantity; }
    }

    public void restoreQuantity(int restoredQuantity) {
        synchronized (GameStateLock.LOCK) {
            if (restoredQuantity < 0 || restoredQuantity > capacity || reservedInput != 0 || reservedOutput != 0) {
                throw new IllegalArgumentException("Cannot restore quantity for " + name);
            }
            prevQuantity = quantity;
            quantity = restoredQuantity;
        }
    }

    public Item setCapacity(int capacity) {
        synchronized (GameStateLock.LOCK) {
            if (capacity < 0 || (long) capacity < (long) quantity + reservedOutput) {
                throw new IllegalArgumentException("Capacity cannot be below current or reserved quantity");
            }
            this.capacity = capacity;
            return this;
        }
    }

    public Item setDisplayName(String displayName) {
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("Item display name is required");
        }
        this.displayName = displayName;
        return this;
    }

    public String displayName() {
        return displayName;
    }

    public String id() { return id; }

    public de.stevee.greggame.domain.material.Material material() { return material; }

    public Item setMaterial(de.stevee.greggame.domain.material.Material material) {
        if (this.material != null && this.material != material) {
            throw new IllegalStateException("Material is already assigned for " + id);
        }
        this.material = material;
        return this;
    }

    public boolean reserveInput(int amount) {
        synchronized (GameStateLock.LOCK) {
            if (amount < 0 || amount > getAvailableQuantity()) return false;
            reservedInput += amount;
            return true;
        }
    }

    public void releaseInput(int amount) {
        synchronized (GameStateLock.LOCK) {
            if (amount < 0 || amount > reservedInput) throw new IllegalStateException("Invalid input reservation");
            reservedInput -= amount;
        }
    }

    public void commitInput(int amount) {
        synchronized (GameStateLock.LOCK) {
            if (amount < 0 || amount > reservedInput || amount > quantity) {
                throw new IllegalStateException("Invalid input reservation");
            }
            reservedInput -= amount;
            prevQuantity = quantity;
            quantity -= amount;
        }
    }

    public boolean reserveOutput(int amount) {
        synchronized (GameStateLock.LOCK) {
            if (amount < 0 || amount > getAvailableOutputCapacity()) return false;
            reservedOutput += amount;
            return true;
        }
    }

    public void releaseOutput(int amount) {
        synchronized (GameStateLock.LOCK) {
            if (amount < 0 || amount > reservedOutput) throw new IllegalStateException("Invalid output reservation");
            reservedOutput -= amount;
        }
    }

    public void commitOutput(int amount) {
        synchronized (GameStateLock.LOCK) {
            if (amount < 0 || amount > reservedOutput || (long) quantity + amount > capacity) {
                throw new IllegalStateException("Invalid output reservation");
            }
            reservedOutput -= amount;
            prevQuantity = quantity;
            quantity += amount;
        }
    }

    public Item setShowing(boolean showing) {
        this.showing = showing;
        return this;
    }

    public void update() {
        synchronized (GameStateLock.LOCK) {
            prevQuantity = quantity;
            if (quantity != 0 || showing) showing = true;
        }
    }

    public boolean updateAndShouldShow() {
        update();
        return showing;
    }

    public void farm() {
        farm(1);
    }

    public void farm(int amount) {
        if (amount < 1) throw new IllegalArgumentException("Gather quantity must be positive");
        synchronized (GameStateLock.LOCK) {
            if (hasFarmingTool()) {
                recordHarvest(amount);
                GameMessages.publishFarmingSuccess("%s: %d -> %d".formatted(displayName,
                        prevQuantity, quantity));
            } else {
                GameMessages.publish("Required Omni Tool tier: " + farmingRequirement());
            }
        }
    }

    public boolean hasFarmingTool() {
        Progression.Tier availableTier = Items.highestOmnitoolTier();
        return availableTier != null && availableTier.ordinal() >= requiredTier;
    }

    public String farmingRequirement() {
        var tiers = Progression.Tier.values();
        return requiredTier >= 0 && requiredTier < tiers.length
                ? tiers[requiredTier].toString() : Integer.toString(requiredTier);
    }

    void recordHarvest(int amount) {
        update();
        addQuantity(amount);
        QuestService.getInstance().recordItemProduced(name, amount);
    }
}
