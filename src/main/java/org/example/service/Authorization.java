package ba.vitez.estipendija.service;

import ba.vitez.estipendija.model.Role;
import ba.vitez.estipendija.model.User;
import ba.vitez.estipendija.util.Session;

import java.util.Arrays;

/** Provjera prava u servisnom sloju (meni samo sakriva dugmad, ovo je prava zastita). */
public final class Authorization {

    private Authorization() {
    }

    public static void require(Role... allowed) {
        User user = Session.getCurrentUser();
        if (user == null || !Arrays.asList(allowed).contains(user.role())) {
            throw new SecurityException("Nemate pravo na ovu radnju.");
        }
    }
}
