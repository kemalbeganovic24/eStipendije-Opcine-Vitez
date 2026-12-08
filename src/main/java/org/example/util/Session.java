
package org.example.util;

import org.example.model.AuthUser;
import org.example.model.SessionUser;

import java.util.Objects;

public final class Session {

    private static volatile SessionUser current;

    private Session() {
    }

    public static SessionUser getCurrentUser() {
        return current;
    }

    public static synchronized void setCurrentUser(AuthUser user) {
        Objects.requireNonNull(user, "Korisnik je obavezan.");
        current = SessionUser.from(user);
    }

    public static synchronized void clear() {
        current = null;
    }


    public static boolean isCurrent(SessionUser expected) {
        return expected != null && current == expected;
    }
    public static synchronized boolean clearIfCurrent(SessionUser expected) {
        if (expected == null || current != expected) {
            return false;
        }

        current = null;
        return true;
    }


}
