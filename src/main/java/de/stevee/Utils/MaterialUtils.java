package de.stevee.Utils;

import de.stevee.API.Items.Item;
import de.stevee.API.Items.Items;
import de.stevee.API.Material.Material;

public final class MaterialUtils {
    private MaterialUtils() {}

    public static Item getMaterial(Material.FLAGS flag, Material material) {
        if (material == null || flag == null) return Items.None;
        String wanted = "%s %s".formatted(material.id(), flag.displayName());
        return Items.Items_List.stream()
                .filter(item -> item.name.equals(wanted))
                .findFirst()
                .orElse(Items.None);
    }
}
