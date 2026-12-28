package org.example.service;

import org.example.model.StatusDodjele;
import org.example.model.StatusKonkursa;
import org.example.model.StatusPrijave;

/** Contest configuration is never writable by the committee; only processing is phase-dependent. */
public final class CommitteeWorkPolicy {
    private CommitteeWorkPolicy() {}

    public static boolean canWrite(StatusKonkursa status) {
        return status == StatusKonkursa.ZATVOREN;
    }

    /** Ranking is a separate workflow; published competitions can still require a final list after appeals. */
    public static boolean canGenerateRanking(StatusKonkursa status) {
        return status == StatusKonkursa.ZATVOREN || status == StatusKonkursa.OBJAVLJEN;
    }

    public static boolean canScore(StatusKonkursa contest, StatusDodjele assignment, StatusPrijave application) {
        return canWrite(contest)
                && (assignment == StatusDodjele.DODIJELJENA || assignment == StatusDodjele.U_OBRADI)
                && application != null && application != StatusPrijave.DRAFT
                && application != StatusPrijave.POVUCENA && application != StatusPrijave.KONACNA;
    }
}
