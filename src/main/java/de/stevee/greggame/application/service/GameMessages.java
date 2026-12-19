package de.stevee.greggame.application.service;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class GameMessages {
    private record Listener(Consumer<String> consumer, boolean showFarmingSuccess) {}

    private static volatile Listener listener = new Listener(message -> { }, true);
    private static final ThreadLocal<Boolean> muted = new ThreadLocal<>();

    private GameMessages() { }

    public static void setListener(Consumer<String> listener) {
        setListener(listener, true);
    }

    public static void setListener(Consumer<String> listener, boolean showFarmingSuccess) {
        GameMessages.listener = new Listener(Objects.requireNonNull(listener), showFarmingSuccess);
    }

    public static void publish(String message) {
        if (!notificationsMuted()) listener.consumer().accept(message);
    }

    public static void publishFarmingSuccess(String message) {
        Listener current = listener;
        if (current.showFarmingSuccess() && !notificationsMuted()) current.consumer().accept(message);
    }

    public static boolean notificationsMuted() {
        return Boolean.TRUE.equals(muted.get());
    }

    public static <T> T withoutNotifications(Supplier<T> action) {
        if (notificationsMuted()) return action.get();
        muted.set(true);
        try {
            return action.get();
        } finally {
            muted.remove();
        }
    }
}
