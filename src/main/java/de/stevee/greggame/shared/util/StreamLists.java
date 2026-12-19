package de.stevee.greggame.shared.util;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collector;
import java.util.stream.Collectors;

public final class StreamLists {
    private StreamLists() { }

    /** Matches Stream.toList(), including null handling, on Android's Java library. */
    public static <T> Collector<T, ?, List<T>> toReadOnlyList() {
        return Collectors.collectingAndThen(Collectors.toList(), Collections::unmodifiableList);
    }
}
