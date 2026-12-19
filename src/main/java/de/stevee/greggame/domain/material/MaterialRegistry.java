package de.stevee.greggame.domain.material;

import static de.stevee.greggame.shared.util.StreamLists.toReadOnlyList;

import de.stevee.greggame.infrastructure.content.Registry;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.ItemRegistry;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.progression.Progression;

import java.util.*;
import java.lang.reflect.Modifier;
import java.lang.reflect.Field;

public class MaterialRegistry implements Registry<Material> {
    private final Map<String, Material> materials = new LinkedHashMap<>();
    private final Map<String, Material> materialsByItemId = new LinkedHashMap<>();

    @Override
    public Material register(Material m) {
        Objects.requireNonNull(m, "material");
        if (materials.containsKey(m.id()))
            throw new IllegalArgumentException("Duplicate material: " + m.id());
        List<Map.Entry<Material.FLAGS, Item>> forms = new ArrayList<>();
        for (Material.FLAGS flag : m.flags().stream().sorted().collect(toReadOnlyList())) {
            String itemName = "%s %s".formatted(m.id(), flag.displayName());
            Item item = Items.find(itemName);
            if (item == null) throw new IllegalStateException("Missing canonical material item: " + itemName);
            forms.add(Map.entry(flag, item));
        }
        for (Map.Entry<Material.FLAGS, Item> form : forms) {
            Material.FLAGS flag = form.getKey();
            Item item = form.getValue();
            if (flag == Material.FLAGS.ORE && m.isOreFarmable()) {
                item.setRequiredTier(m.getRequiredTier());
            }
            item.setDisplayName("%s %s".formatted(m.displayName(), flag.displayName()));
            item.setMaterial(m);
            materialsByItemId.put(item.name, m);
        }
        m.freeze();
        materials.put(m.id(), m);
        return m;
    }

    public Material get(String id) {
        return materials.get(id);
    }

    public Collection<Material> all() {
        return Collections.unmodifiableCollection(materials.values());
    }

    public Material forItem(Item item) {
        return item == null ? null : materialsByItemId.get(item.name);
    }

    public List<String> validateStaticReferences() {
        List<String> errors = new ArrayList<>();
        Set<Material> referenced = Collections.newSetFromMap(new IdentityHashMap<>());
        for (var field : Materials.class.getDeclaredFields()) {
            if (!Modifier.isPublic(field.getModifiers()) || !Modifier.isStatic(field.getModifiers())
                    || !Material.class.isAssignableFrom(field.getType())) continue;
            try {
                referenced.add((Material) field.get(null));
            } catch (IllegalAccessException exception) {
                throw new IllegalStateException("Cannot inspect registered material reference " + field, exception);
            }
        }
        materials.values().stream().filter(material -> !referenced.contains(material))
                .map(material -> "Material has no public static reference: " + material.id()).forEach(errors::add);
        for (Material material : materials.values()) {
            if (!Progression.getInstance().getMaterialTiers().containsKey(material.id())) {
                errors.add("Material has no progression tier: " + material.id());
            }
            for (Material.FLAGS form : material.flags()) {
                if (form == Material.FLAGS.HAND_CRAFTABLE) {
                    errors.add("Material form has no canonical item representation: "
                            + material.id() + " / " + form);
                    continue;
                }
                String itemId = "%s %s".formatted(material.id(), form.displayName());
                Item item = Items.find(itemId);
                if (item == null || ItemRegistry.get(itemId) != item) {
                    errors.add("Material form is not registered canonically: " + itemId);
                } else if (item.material() != material || materialsByItemId.get(itemId) != material) {
                    errors.add("Material form resolves to the wrong material: " + itemId);
                } else if (MaterialTags.forForm(form).get(material) != item) {
                    errors.add("Material tag resolves to the wrong canonical item: " + itemId);
                }
            }
        }
        Set<String> tagIds = new HashSet<>();
        Set<Material.FLAGS> taggedForms = new HashSet<>();
        for (Field field : MaterialTags.class.getDeclaredFields()) {
            if (!Modifier.isPublic(field.getModifiers()) || !Modifier.isStatic(field.getModifiers())
                    || !MaterialFormTag.class.isAssignableFrom(field.getType())) continue;
            try {
                MaterialFormTag tag = (MaterialFormTag) field.get(null);
                if (!tagIds.add(tag.id())) errors.add("Duplicate material tag ID: " + tag.id());
                if (!taggedForms.add(tag.form())) errors.add("Duplicate material tag form: " + tag.form());
            } catch (IllegalAccessException exception) {
                throw new IllegalStateException("Cannot inspect material tag " + field, exception);
            }
        }
        for (Material.FLAGS form : Material.FLAGS.values()) {
            if (form != Material.FLAGS.HAND_CRAFTABLE && !taggedForms.contains(form)) {
                errors.add("Material form has no tag: " + form);
            }
        }
        for (Item item : ItemRegistry.all()) {
            if (item.material() != null && materialsByItemId.get(item.id()) != item.material()) {
                errors.add("Item has an invalid material mapping: " + item.id());
            }
        }
        return List.copyOf(errors);
    }
}
