
package org.example.service;

import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.util.Session;

import java.util.Arrays;

public final class Authorization {

    private Authorization() {
    }

    public static SessionUser require(Role... allowed) {
        SessionUser user = Session.getCurrentUser();

        if (user == null
                || allowed == null
                || allowed.length == 0
                || !Arrays.asList(allowed).contains(user.role())) {
            throw accessDenied();
        }

        return user;
    }
    public static void requireCurrentSession(SessionUser expected) {
        if (!Session.isCurrent(expected)) {
            throw accessDenied();
        }
    }

    static SecurityException accessDenied() {
        return new SecurityException("Nemate pravo na ovu radnju.");
    }

}
