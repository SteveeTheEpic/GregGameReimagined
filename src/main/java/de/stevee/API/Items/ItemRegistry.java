package de.stevee.API.Items;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.lang.reflect.Modifier;
import java.util.List;

public final class ItemRegistry {
    private static final LinkedHashMap<String, Item> ITEMS = new LinkedHashMap<>();
    private static final ArrayList<Item> LEGACY_ITEMS_VIEW = new ArrayList<>();

    private ItemRegistry() { }

    static synchronized void register(Item item) {
        Item previous = ITEMS.putIfAbsent(item.id(), item);
        if (previous != null && previous != item) {
            throw new IllegalArgumentException("Duplicate item identifier: " + item.id());
        }
        if (previous == null) LEGACY_ITEMS_VIEW.add(item);
    }

    static synchronized void trackRuntime(Item item) {
        if (!LEGACY_ITEMS_VIEW.contains(item)) LEGACY_ITEMS_VIEW.add(item);
    }

    public static synchronized void removeRuntime(Item item) {
        if (item == null || ITEMS.get(item.id()) == item) {
            throw new IllegalArgumentException("Only runtime items can be removed from the legacy view");
        }
        LEGACY_ITEMS_VIEW.remove(item);
    }

    public static synchronized Item get(String id) {
        return ITEMS.get(id);
    }

    public static synchronized Collection<Item> all() {
        return Collections.unmodifiableList(new ArrayList<>(ITEMS.values()));
    }

    public static synchronized Map<String, Item> byId() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(ITEMS));
    }

    public static synchronized java.util.List<String> validateStaticReferences() {
        List<String> errors = new ArrayList<>();
        for (Class<?> owner : java.util.List.of(Items.class, de.stevee.API.Machine.Machines.class)) {
            for (var field : owner.getDeclaredFields()) {
                if (!Modifier.isPublic(field.getModifiers()) || !Modifier.isStatic(field.getModifiers())
                        || !Item.class.isAssignableFrom(field.getType())) continue;
                try {
                    Item item = (Item) field.get(null);
                    if (item == null || ITEMS.get(item.id()) != item) {
                        errors.add("Static item reference is not registered canonically: "
                                + owner.getSimpleName() + "." + field.getName());
                    }
                } catch (IllegalAccessException exception) {
                    throw new IllegalStateException("Cannot inspect registered item reference " + field, exception);
                }
            }
        }
        return List.copyOf(errors);
    }

    static ArrayList<Item> legacyItemsView() {
        return LEGACY_ITEMS_VIEW;
    }

    static List<Item> legacyItemsReadOnlyView() {
        return Collections.unmodifiableList(LEGACY_ITEMS_VIEW);
    }
}
