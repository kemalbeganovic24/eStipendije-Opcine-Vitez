
package org.example.service;

import org.example.dao.AuditDao;
import org.example.dao.UserDao;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.User;
import org.example.util.PasswordUtil;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthServiceLockoutTest {

    @Test
    void unknownAndDeactivatedAccountsAreAuditedWithoutCheckingPasswords() throws SQLException {
        var users = mock(UserDao.class);
        var audit = mock(AuditDao.class);
        var service = new AuthService(users, audit);
        var user = new User(3, "Test", "Student", "inactive", null, null, false);
        user.setId(42L);
        when(users.findByUsername("inactive")).thenReturn(Optional.of(new AuthUser(user, Role.STUDENT)));

        assertTrue(service.login("unknown", "test-password").isEmpty());
        assertTrue(service.login("  inactive  ", "test-password").isEmpty());

        verify(audit).log(null, "LOGIN_FAILED", "korisnici", null, "Nepoznato korisnicko ime");
        verify(audit).log(42L, "LOGIN_FAILED", "korisnici", 42L, "Deaktiviran racun");
        verify(users).findByUsername("unknown");
        verify(users).findByUsername("inactive");
        verifyNoMoreInteractions(users, audit);
    }

    @Test
    void logoutRecordsTheCorrectIdentityForBothEntryPointsAndPropagatesAuditFailure() throws SQLException {
        var audit = mock(AuditDao.class);
        var service = new AuthService(mock(UserDao.class), audit);
        var user = new User(2, "Test", "Član", "member", null, null, true);
        user.setId(17L);
        var session = new SessionUser(24L, "student", "Test", "Student", null, Role.STUDENT);
        service.logout(new AuthUser(user, Role.KOMISIJA));
        service.logout(session);
        verify(audit).log(17L, "LOGOUT", "korisnici", 17L, "Odjava");
        verify(audit).log(24L, "LOGOUT", "korisnici", 24L, "Odjava");
        assertThrows(NullPointerException.class, () -> service.logout((SessionUser) null));
        assertThrows(NullPointerException.class, () -> service.logout((AuthUser) null));
        verifyNoMoreInteractions(audit);

        var failure = new SQLException("Audit nije dostupan");
        doThrow(failure).when(audit).log(24L, "LOGOUT", "korisnici", 24L, "Odjava");
        assertSame(failure, assertThrows(SQLException.class, () -> service.logout(session)));
    }

    @Test
    void zakljucanKorisnikNeMozeSePrijaviti() throws Exception {

        UserDao userDao = mock(UserDao.class);
        AuditDao auditDao = mock(AuditDao.class);

        User user = new User(
                1,
                "Test",
                "Korisnik",
                "test.korisnik",
                "test@example.com",
                null,
                true
        );

        user.setId(10L);
        user.setLozinkaHash(PasswordUtil.hash("Test123!Demo"));

        AuthUser authUser = new AuthUser(user, Role.ADMIN);

        when(userDao.findByUsername("test.korisnik"))
                .thenReturn(Optional.of(authUser));

        when(userDao.isLocked(10L)).thenReturn(true);

        AuthService service = new AuthService(userDao, auditDao);

        assertThrows(
                AccountLockedException.class,
                () -> service.login("test.korisnik", "Test123!Demo")
        );

        verify(userDao, never()).registerSuccessfulLogin(anyLong(), anyString());
        verify(auditDao).log(10L, "LOGIN_FAILED", "korisnici", 10L, "Racun je zakljucan");
        verify(userDao, never()).registerFailedLogin(
                anyLong(), anyString(), anyInt(), anyInt()
        );
    }


    @Test
    void pogresnaLozinkaEvidentiraNeuspjeliPokusaj()
            throws Exception {

        UserDao userDao = mock(UserDao.class);
        AuditDao auditDao = mock(AuditDao.class);

        User user = new User(
                1,
                "Test",
                "Korisnik",
                "test.korisnik",
                "test@example.com",
                null,
                true
        );

        user.setId(10L);

        String hash = PasswordUtil.hash("Test123!Demo");
        user.setLozinkaHash(hash);

        AuthUser authUser = new AuthUser(user, Role.ADMIN);

        when(userDao.findByUsername("test.korisnik"))
                .thenReturn(Optional.of(authUser));

        when(userDao.isLocked(10L)).thenReturn(false);

        AuthService service = new AuthService(userDao, auditDao);

        Optional<AuthUser> rezultat =
                service.login("test.korisnik", "PogresnaLozinka");

        assertTrue(rezultat.isEmpty());

        verify(userDao).registerFailedLogin(
                10L,
                hash,
                5,
                15
        );

        verify(userDao, never())
                .registerSuccessfulLogin(anyLong(), anyString());

        verify(auditDao).log(
                10L,
                "LOGIN_FAILED",
                "korisnici",
                10L,
                "Pogresna lozinka"
        );
    }




    @Test
    void uspjesnaPrijavaResetujeNeuspjelePokusaje()
            throws Exception {

        UserDao userDao = mock(UserDao.class);
        AuditDao auditDao = mock(AuditDao.class);

        User user = new User(
                1,
                "Test",
                "Korisnik",
                "test.korisnik",
                "test@example.com",
                null,
                true
        );

        user.setId(10L);

        String hash = PasswordUtil.hash("Test123!Demo");
        user.setLozinkaHash(hash);

        AuthUser authUser = new AuthUser(user, Role.ADMIN);

        when(userDao.findByUsername("test.korisnik"))
                .thenReturn(Optional.of(authUser));

        when(userDao.isLocked(10L)).thenReturn(false);

        when(userDao.registerSuccessfulLogin(10L, hash))
                .thenReturn(true);

        AuthService service = new AuthService(userDao, auditDao);

        Optional<AuthUser> rezultat =
                service.login("test.korisnik", "Test123!Demo");

        assertTrue(rezultat.isPresent());

        verify(userDao).registerSuccessfulLogin(10L, hash);

        verify(userDao, never()).registerFailedLogin(
                anyLong(), anyString(), anyInt(), anyInt()
        );

        verify(auditDao).log(
                10L,
                "LOGIN",
                "korisnici",
                10L,
                "Uspjesna prijava"
        );
    }





    @Test
    void prijavaSeOdbijaAkoDaoNePotvrdiUspjesnuPrijavu()
            throws Exception {

        UserDao userDao = mock(UserDao.class);
        AuditDao auditDao = mock(AuditDao.class);

        User user = new User(
                1,
                "Test",
                "Korisnik",
                "test.korisnik",
                "test@example.com",
                null,
                true
        );

        user.setId(10L);

        String hash = PasswordUtil.hash("Test123!Demo");
        user.setLozinkaHash(hash);

        AuthUser authUser = new AuthUser(user, Role.ADMIN);

        when(userDao.findByUsername("test.korisnik"))
                .thenReturn(Optional.of(authUser));

        when(userDao.isLocked(10L)).thenReturn(false);

        // Simuliramo da je stanje računa promijenjeno
        // prije potvrde uspješne prijave.
        when(userDao.registerSuccessfulLogin(10L, hash))
                .thenReturn(false);

        AuthService service = new AuthService(userDao, auditDao);

        Optional<AuthUser> rezultat =
                service.login("test.korisnik", "Test123!Demo");

        assertTrue(rezultat.isEmpty());

        verify(userDao).registerSuccessfulLogin(10L, hash);

        verify(userDao, never()).registerFailedLogin(
                anyLong(), anyString(), anyInt(), anyInt()
        );

        verify(auditDao, never()).log(
                eq(10L),
                eq("LOGIN"),
                eq("korisnici"),
                eq(10L),
                anyString()
        );
    }

}
