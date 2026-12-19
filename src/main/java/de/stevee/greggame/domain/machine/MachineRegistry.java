package de.stevee.greggame.domain.machine;

import static de.stevee.greggame.shared.util.StreamLists.toReadOnlyList;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.lang.reflect.Modifier;
import java.util.List;

public final class MachineRegistry {
    private static final LinkedHashMap<String, Machine> MACHINES = new LinkedHashMap<>();
    private static final ArrayList<Machine> LEGACY_MACHINES_VIEW = new ArrayList<>();

    private MachineRegistry() { }

    static synchronized void register(Machine machine) {
        Machine previous = MACHINES.putIfAbsent(machine.id(), machine);
        if (previous != null && previous != machine) {
            throw new IllegalArgumentException("Duplicate machine identifier: " + machine.id());
        }
        if (previous == null) LEGACY_MACHINES_VIEW.add(machine);
    }

    public static synchronized Machine get(String id) { return MACHINES.get(id); }

    public static synchronized Collection<Machine> all() {
        return List.copyOf(MACHINES.values());
    }

    public static List<Machine> allInstances() {
        List<Machine> definitions = List.copyOf(all());
        return definitions.stream()
                .flatMap(definition -> definition.getOwnedInstances().stream())
                .collect(toReadOnlyList());
    }

    public static Machine definitionForInstanceId(String id) {
        if (id == null) return null;
        Machine canonical = get(id);
        if (canonical != null) return canonical;
        int separator = id.lastIndexOf(".instance.");
        if (separator < 0) return null;
        Machine definition = get(id.substring(0, separator));
        if (definition == null) return null;
        String ordinal = id.substring(separator + ".instance.".length());
        try {
            long instanceNumber = Long.parseLong(ordinal);
            return instanceNumber > 0 ? definition : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    public static Machine instanceById(String id) {
        Machine definition = definitionForInstanceId(id);
        if (definition == null || definition.id().equals(id)) return null;
        int separator = id.lastIndexOf(".instance.");
        try {
            return definition.getOwnedInstance(Long.parseLong(id.substring(separator + ".instance.".length())));
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    public static synchronized Map<String, Machine> byId() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(MACHINES));
    }

    public static synchronized java.util.List<String> validateStaticReferences() {
        List<String> errors = new ArrayList<>();
        for (var field : Machines.class.getDeclaredFields()) {
            if (!Modifier.isPublic(field.getModifiers()) || !Modifier.isStatic(field.getModifiers())
                    || !Machine.class.isAssignableFrom(field.getType())) continue;
            try {
                Machine machine = (Machine) field.get(null);
                if (machine == null || MACHINES.get(machine.id()) != machine) {
                    errors.add("Static machine reference is not registered canonically: "
                            + field.getName());
                }
            } catch (IllegalAccessException exception) {
                throw new IllegalStateException("Cannot inspect registered machine reference " + field, exception);
            }
        }
        return List.copyOf(errors);
    }

    static List<Machine> legacyMachinesView() { return Collections.unmodifiableList(LEGACY_MACHINES_VIEW); }
}
