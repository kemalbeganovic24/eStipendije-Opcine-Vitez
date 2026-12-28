package org.example.dao;

import java.sql.Connection;
import java.sql.SQLException;

/** Current, locked permissions for committee write operations. */
public final class CommitteeWorkDao {
    public boolean lockMembership(Connection c, long competitionId, long reviewerId) throws SQLException {
        return JdbcQueries.findOne(c, """
                SELECT korisnik_id FROM clanovi_komisije_konkursa
                WHERE konkurs_id = ? AND korisnik_id = ? AND aktivan = TRUE FOR UPDATE
                """, row -> row.getLong(1), competitionId, reviewerId).isPresent();
    }

    public boolean lockScoringAssignment(Connection c, long applicationId, long reviewerId) throws SQLException {
        return JdbcQueries.findOne(c, """
                SELECT d.id FROM dodjele_prijava d
                JOIN prijave p ON p.id = d.prijava_id
                JOIN clanovi_komisije_konkursa m ON m.konkurs_id = p.konkurs_id
                    AND m.korisnik_id = d.komisija_korisnik_id
                WHERE d.prijava_id = ? AND d.komisija_korisnik_id = ? AND m.aktivan = TRUE
                    AND d.status IN ('DODIJELJENA','U_OBRADI')
                FOR UPDATE
                """, row -> row.getLong(1), applicationId, reviewerId).isPresent();
    }
}
