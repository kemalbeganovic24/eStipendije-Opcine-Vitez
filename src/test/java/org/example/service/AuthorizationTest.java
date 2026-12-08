package org.example.service;

import org.example.model.AuthUser;
import org.example.model.SessionUser;
import org.example.model.Role;
import org.example.model.User;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AuthorizationTest {

    private static AuthUser korisnik(Role role) {
        User user = new User();
        user.setId(1L);
        user.setKorisnickoIme("test.user");
        user.setIme("Test");
        user.setPrezime("Korisnik");
        user.setEmail("test@example.com");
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


    @Test
    void logoutRevokesAccess() {
        Session.setCurrentUser(korisnik(Role.ADMIN));

        assertDoesNotThrow(() ->
                Authorization.require(Role.ADMIN));

        Session.clear();

        assertThrows(SecurityException.class, () ->
                Authorization.require(Role.ADMIN));
    }

    @Test
    void emptyAllowedRolesDeniesAccess() {
        Session.setCurrentUser(korisnik(Role.ADMIN));

        assertThrows(SecurityException.class, () ->
                Authorization.require());
    }

    @Test
    void currentSessionIsAccepted() {
        Session.setCurrentUser(korisnik(Role.ADMIN));
        SessionUser expected = Session.getCurrentUser();

        assertDoesNotThrow(() ->
                Authorization.requireCurrentSession(expected));
    }

    @Test
    void loggedOutSessionIsRejected() {
        Session.setCurrentUser(korisnik(Role.ADMIN));
        SessionUser previous = Session.getCurrentUser();

        Session.clear();

        assertThrows(SecurityException.class, () ->
                Authorization.requireCurrentSession(previous));
    }

    @Test
    void replacedSessionIsRejected() {
        Session.setCurrentUser(korisnik(Role.ADMIN));
        SessionUser previous = Session.getCurrentUser();

        Session.setCurrentUser(korisnik(Role.STUDENT));

        assertThrows(SecurityException.class, () ->
                Authorization.requireCurrentSession(previous));
    }



}
