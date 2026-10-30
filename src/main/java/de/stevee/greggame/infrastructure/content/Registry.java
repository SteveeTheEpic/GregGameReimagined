package de.stevee.greggame.infrastructure.content;

import java.util.Collection;

public interface Registry<T> {
    T register(T t);
    T get(String id);
    Collection<T> all();
}
