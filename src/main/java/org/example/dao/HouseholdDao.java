package org.example.dao;

import org.example.model.HouseholdMember;
import org.example.model.HouseholdMember.Income;
import org.example.model.HouseholdMember.IncomeType;
import org.example.model.HouseholdMember.MemberStatus;
import org.example.model.HouseholdMember.Relation;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class HouseholdDao {

    public List<HouseholdMember> findByApplication(Connection c, long applicationId) throws SQLException {
        Map<Long, List<Income>> incomes = new HashMap<>();
        try (var statement = c.prepareStatement("""
                SELECT p.* FROM primanja_clanova p JOIN clanovi_domacinstva m ON m.id = p.clan_domacinstva_id
                WHERE m.prijava_id = ? ORDER BY p.id
                """)) {
            statement.setLong(1, applicationId);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    incomes.computeIfAbsent(rows.getLong("clan_domacinstva_id"), id -> new ArrayList<>())
                            .add(new Income(JdbcQueries.readEnum(rows, "vrsta_primanja", IncomeType.class),
                                    rows.getString("opis"), rows.getBigDecimal("mjesecni_iznos")));
                }
            }
        }
        return JdbcQueries.findAll(c, """
                SELECT * FROM clanovi_domacinstva WHERE prijava_id = ? ORDER BY je_podnosilac DESC, id
                """, row -> new HouseholdMember(row.getLong("id"), row.getString("ime_prezime"),
                JdbcQueries.readEnum(row, "srodstvo", Relation.class), row.getInt("godina_rodjenja"),
                JdbcQueries.readEnum(row, "status_clana", MemberStatus.class), row.getBoolean("je_podnosilac"),
                incomes.getOrDefault(row.getLong("id"), List.of())), applicationId);
    }

    public long insert(Connection c, long applicationId, HouseholdMember member) throws SQLException {
        return JdbcQueries.insert(c, """
                INSERT INTO clanovi_domacinstva (prijava_id, ime_prezime, srodstvo, godina_rodjenja,
                                                 status_clana, je_podnosilac) VALUES (?, ?, ?, ?, ?, ?)
                """, applicationId, member.name(), member.relation(), member.birthYear(), member.status(), member.applicant());
    }

    public void update(Connection c, long applicationId, HouseholdMember member) throws SQLException {
        JdbcQueries.modify(c, """
                UPDATE clanovi_domacinstva SET ime_prezime = ?, srodstvo = ?, godina_rodjenja = ?, status_clana = ?
                WHERE prijava_id = ? AND id = ?
                """, member.name(), member.relation(), member.birthYear(), member.status(), applicationId, member.key());
    }

    public void replaceIncomes(Connection c, long memberId, List<Income> incomes) throws SQLException {
        JdbcQueries.modifyAny(c, "DELETE FROM primanja_clanova WHERE clan_domacinstva_id = ?", memberId);
        for (Income income : incomes) {
            JdbcQueries.modify(c, """
                    INSERT INTO primanja_clanova (clan_domacinstva_id, vrsta_primanja, opis, mjesecni_iznos)
                    VALUES (?, ?, ?, ?)
                    """, memberId, income.type(), income.description(), income.amount());
        }
    }

    public void delete(Connection c, long applicationId, long memberId) throws SQLException {
        replaceIncomes(c, memberId, List.of());
        JdbcQueries.modify(c, "DELETE FROM clanovi_domacinstva WHERE prijava_id = ? AND id = ?", applicationId, memberId);
    }
}
