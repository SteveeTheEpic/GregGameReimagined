package de.stevee.greggame.domain.item;

import de.stevee.greggame.domain.state.GameStateLock;

import java.util.LinkedHashMap;
import java.util.Map;

/** Finite machine-local item storage shared by recipe inputs and outputs. */
public final class ItemBuffer {
    private final int capacity;
    private final LinkedHashMap<Item, Integer> contents = new LinkedHashMap<>();
    private final LinkedHashMap<Item, Integer> reservedInput = new LinkedHashMap<>();
    private final LinkedHashMap<Item, Integer> reservedOutput = new LinkedHashMap<>();

    public ItemBuffer(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("Item buffer capacity must be positive");
        this.capacity = capacity;
    }

    public int capacity() { return capacity; }
    public int quantity(Item item) { synchronized (GameStateLock.LOCK) { return contents.getOrDefault(item, 0); } }
    public int available(Item item) {
        synchronized (GameStateLock.LOCK) {
            return Math.max(0, quantity(item) - reservedInput.getOrDefault(item, 0));
        }
    }
    public int availableCapacity() {
        synchronized (GameStateLock.LOCK) {
            return Math.max(0, capacity - total(contents) - total(reservedOutput));
        }
    }

    public Map<String, Integer> snapshot() {
        synchronized (GameStateLock.LOCK) {
            LinkedHashMap<String, Integer> result = new LinkedHashMap<>();
            contents.forEach((item, amount) -> result.put(item.id(), amount));
            return Map.copyOf(result);
        }
    }

    public boolean reserveInput(Item item, int amount) {
        synchronized (GameStateLock.LOCK) {
            if (item == null || amount < 1 || available(item) < amount) return false;
            reservedInput.merge(item, amount, Math::addExact);
            return true;
        }
    }

    public boolean reserveOutput(Item item, int amount) {
        synchronized (GameStateLock.LOCK) {
            if (item == null || amount < 1 || availableCapacity() < amount) return false;
            reservedOutput.merge(item, amount, Math::addExact);
            return true;
        }
    }

    public void releaseInput(Item item, int amount) { synchronized (GameStateLock.LOCK) { release(reservedInput, item, amount); } }
    public void releaseOutput(Item item, int amount) { synchronized (GameStateLock.LOCK) { release(reservedOutput, item, amount); } }

    public void commitInput(Item item, int amount) {
        synchronized (GameStateLock.LOCK) {
            release(reservedInput, item, amount);
            int remaining = contents.getOrDefault(item, 0) - amount;
            if (remaining < 0) throw new IllegalStateException("Item input reservation exceeds buffer contents");
            if (remaining == 0) contents.remove(item); else contents.put(item, remaining);
        }
    }

    public void commitOutput(Item item, int amount) {
        synchronized (GameStateLock.LOCK) {
            release(reservedOutput, item, amount);
            if (availableCapacity() < amount) throw new IllegalStateException("Item output exceeds buffer capacity");
            contents.merge(item, amount, Math::addExact);
        }
    }

    public int transferTo(ItemBuffer destination, Item item, int maximumAmount) {
        synchronized (GameStateLock.LOCK) {
            if (destination == null || destination == this || item == null || maximumAmount < 1) {
                throw new IllegalArgumentException("A different destination, item, and positive transfer are required");
            }
            int amount = Math.min(maximumAmount, Math.min(available(item), destination.availableCapacity()));
            if (amount == 0) return 0;
            remove(item, amount);
            destination.insert(item, amount);
            return amount;
        }
    }

    public int transferFromInventory(Item item, int maximumAmount) {
        synchronized (GameStateLock.LOCK) {
            int amount = Math.min(maximumAmount, Math.min(item.getAvailableQuantity(), availableCapacity()));
            if (amount == 0) return 0;
            item.subQuantity(amount);
            insert(item, amount);
            return amount;
        }
    }

    public int transferToInventory(Item item, int maximumAmount) {
        synchronized (GameStateLock.LOCK) {
            int amount = Math.min(maximumAmount, Math.min(available(item), item.getAvailableOutputCapacity()));
            if (amount == 0) return 0;
            remove(item, amount);
            item.addQuantity(amount);
            return amount;
        }
    }

    public void restore(Map<String, Integer> snapshot) {
        synchronized (GameStateLock.LOCK) {
            if (!reservedInput.isEmpty() || !reservedOutput.isEmpty()) {
                throw new IllegalStateException("Cannot restore an item buffer with active reservations");
            }
            LinkedHashMap<Item, Integer> restored = new LinkedHashMap<>();
            int total = 0;
            for (Map.Entry<String, Integer> entry : snapshot.entrySet()) {
                Item item = ItemRegistry.get(entry.getKey());
                Integer amount = entry.getValue();
                if (item == null || amount == null || amount < 1) {
                    throw new IllegalArgumentException("Invalid saved buffer item: " + entry.getKey());
                }
                total = Math.addExact(total, amount);
                restored.put(item, amount);
            }
            if (total > capacity) throw new IllegalArgumentException("Saved items exceed machine buffer capacity");
            contents.clear();
            contents.putAll(restored);
        }
    }

    private void insert(Item item, int amount) {
        if (amount < 1 || availableCapacity() < amount) throw new IllegalStateException("Item buffer is full");
        contents.merge(item, amount, Math::addExact);
    }

    private void remove(Item item, int amount) {
        if (amount < 1 || available(item) < amount) throw new IllegalStateException("Insufficient unreserved items");
        int remaining = contents.get(item) - amount;
        if (remaining == 0) contents.remove(item); else contents.put(item, remaining);
    }

    private static void release(Map<Item, Integer> reservations, Item item, int amount) {
        Integer reserved = reservations.get(item);
        if (item == null || amount < 1 || reserved == null || reserved < amount) {
            throw new IllegalStateException("Invalid item buffer reservation");
        }
        int remaining = reserved - amount;
        if (remaining == 0) reservations.remove(item); else reservations.put(item, remaining);
    }

    private static int total(Map<Item, Integer> quantities) {
        int result = 0;
        for (int amount : quantities.values()) result = Math.addExact(result, amount);
        return result;
    }
}
