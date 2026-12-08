
package org.example.model;

import java.util.Objects;

public record SessionUser(
        Long id,
        String korisnickoIme,
        String ime,
        String prezime,
        String email,
        Role role
) {
    public SessionUser {
        Objects.requireNonNull(id, "ID korisnika je obavezan.");
        Objects.requireNonNull(korisnickoIme, "Korisničko ime je obavezno.");
        Objects.requireNonNull(ime, "Ime je obavezno.");
        Objects.requireNonNull(prezime, "Prezime je obavezno.");
        Objects.requireNonNull(role, "Uloga je obavezna.");

        if (id <= 0) {
            throw new IllegalArgumentException("ID korisnika mora biti pozitivan.");
        }
    }

    public static SessionUser from(AuthUser auth) {
        Objects.requireNonNull(auth, "Autentifikovani korisnik je obavezan.");
        User user = Objects.requireNonNull(auth.user(), "Podaci korisnika su obavezni.");

        return new SessionUser(
                user.getId(),
                user.getKorisnickoIme(),
                user.getIme(),
                user.getPrezime(),
                user.getEmail(),
                auth.role()
        );
    }

    public String fullName() {
        return ime + " " + prezime;
    }
}
