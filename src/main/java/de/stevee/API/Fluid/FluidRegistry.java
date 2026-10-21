package de.stevee.API.Fluid;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.lang.reflect.Modifier;
import java.util.List;

public final class FluidRegistry {
    private static final LinkedHashMap<String, Fluid> FLUIDS = new LinkedHashMap<>();

    private FluidRegistry() { }

    static synchronized void register(Fluid fluid) {
        Fluid previous = FLUIDS.putIfAbsent(fluid.id(), fluid);
        if (previous != null && previous != fluid) {
            throw new IllegalArgumentException("Duplicate fluid identifier: " + fluid.id());
        }
    }

    public static synchronized Fluid get(String id) { return FLUIDS.get(id); }

    public static synchronized Collection<Fluid> all() {
        return Collections.unmodifiableList(new ArrayList<>(FLUIDS.values()));
    }

    public static synchronized Map<String, Fluid> byId() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(FLUIDS));
    }

    public static synchronized java.util.List<String> validateStaticReferences() {
        List<String> errors = new ArrayList<>();
        for (var field : Fluids.class.getDeclaredFields()) {
            if (!Modifier.isPublic(field.getModifiers()) || !Modifier.isStatic(field.getModifiers())
                    || !Fluid.class.isAssignableFrom(field.getType())) continue;
            try {
                Fluid fluid = (Fluid) field.get(null);
                if (fluid == null || FLUIDS.get(fluid.id()) != fluid) {
                    errors.add("Static fluid reference is not registered canonically: "
                            + field.getName());
                }
            } catch (IllegalAccessException exception) {
                throw new IllegalStateException("Cannot inspect registered fluid reference " + field, exception);
            }
        }
        return List.copyOf(errors);
    }
}
