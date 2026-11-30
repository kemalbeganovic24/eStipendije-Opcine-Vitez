package org.example.service;

import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.User;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AuthorizationTest {

    private static AuthUser korisnik(Role role) {
        User user = new User(1, "Test", "Korisnik", "test", "test@example.invalid", "x", true);
        return new AuthUser(user, role);
    }

    @AfterEach
    void logout() {
        Session.clear();
    }

    @Test
    void adminJeDozvoljen() {
        Session.setCurrentUser(korisnik(Role.ADMIN));
        assertDoesNotThrow(() -> Authorization.require(Role.ADMIN));
    }

    @Test
    void studentNeMozeAdminRadnju() {
        Session.setCurrentUser(korisnik(Role.STUDENT));
        assertThrows(SecurityException.class, () -> Authorization.require(Role.ADMIN));
    }

    @Test
    void komisijaJeDozvoljenaKadJeNavedena() {
        Session.setCurrentUser(korisnik(Role.KOMISIJA));
        assertDoesNotThrow(() -> Authorization.require(Role.ADMIN, Role.KOMISIJA));
    }

    @Test
    void neprijavljenJeOdbijen() {
        Session.clear();
        assertThrows(SecurityException.class, () -> Authorization.require(Role.ADMIN, Role.KOMISIJA));
    }
}
