package org.example.util;

import org.example.model.AuthUser;

public class Session {

    private static volatile AuthUser current;

    private Session() {
    }

    public static AuthUser getCurrentUser() {
        return current;
    }

    public static void setCurrentUser(AuthUser user) {
        current = user;
    }

    public static void clear() {
        current = null;
    }
}
