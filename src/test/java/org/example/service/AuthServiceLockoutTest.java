
package org.example.service;

import org.example.dao.AuditDao;
import org.example.dao.UserDao;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.User;
import org.example.util.PasswordUtil;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthServiceLockoutTest {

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
