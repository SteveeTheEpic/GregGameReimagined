package de.stevee.API.Material;

import de.stevee.API.Items.Item;
import de.stevee.API.Items.ItemRegistry;

import java.util.List;
import java.util.Objects;

/** Explicit lookup for one supported canonical material form. */
public record MaterialFormTag(String id, Material.FLAGS form) {
    public MaterialFormTag {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Material tag ID is required");
        Objects.requireNonNull(form, "material form");
    }

    public Item get(Material material) {
        Objects.requireNonNull(material, "material");
        if (!material.hasFlag(form)) {
            throw new IllegalArgumentException("Material %s does not support form %s"
                    .formatted(material.id(), id));
        }
        String itemId = "%s %s".formatted(material.id(), form.displayName());
        Item item = ItemRegistry.get(itemId);
        if (item == null || Materials.materialRegistry.forItem(item) != material) {
            throw new IllegalStateException("Material form %s is not registered for %s"
                    .formatted(id, material.id()));
        }
        return item;
    }

    public List<Item> members() {
        return Materials.materialRegistry.all().stream()
                .filter(material -> material.hasFlag(form))
                .map(this::get)
                .toList();
    }

    public boolean contains(Item item) {
        if (item == null) return false;
        Material material = Materials.materialRegistry.forItem(item);
        return material != null && material.hasFlag(form) && get(material) == item;
    }
}
