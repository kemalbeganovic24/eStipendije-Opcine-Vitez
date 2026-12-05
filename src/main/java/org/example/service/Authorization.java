package org.example.service;

import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.util.Session;

import java.util.Arrays;


public final class Authorization {

    private Authorization() {
    }

    public static AuthUser require(Role... allowed) {
        AuthUser user = Session.getCurrentUser();
        if (user == null || !user.user().isAktivan() || !Arrays.asList(allowed).contains(user.role())) {
            throw accessDenied();
        }
        return user;
    }

    static SecurityException accessDenied() {
        return new SecurityException("Nemate pravo na ovu radnju.");
    }
}
