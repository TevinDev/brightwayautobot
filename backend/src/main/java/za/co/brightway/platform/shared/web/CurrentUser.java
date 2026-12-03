package za.co.brightway.platform.shared.web;

import java.util.UUID;

/** Holder for the authenticated principal of the current request. */
public final class CurrentUser {

    private static final ThreadLocal<UUID> HOLDER = new ThreadLocal<>();

    private CurrentUser() {
    }

    public static void set(UUID userId) {
        HOLDER.set(userId);
    }

    public static UUID get() {
        UUID id = HOLDER.get();
        if (id == null) {
            throw new IllegalStateException("No authenticated user in context");
        }
        return id;
    }

    public static UUID getOrNull() {
        return HOLDER.get();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
