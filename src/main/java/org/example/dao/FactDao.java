package org.example.dao;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;

/** Činjenice prijave (tabela cinjenice_prijave) koje unosi komisija, npr. invaliditet ili nagrade. */
public final class FactDao {
    public record Fact(BigDecimal number, Boolean flag, String text, boolean verified) {}

    public Map<String, Fact> findByApplication(Connection connection, long applicationId) throws SQLException {
        Map<String, Fact> facts = new HashMap<>();
        for (var entry : JdbcQueries.findAll(connection, """
                SELECT izvor_sifra, vrijednost_broj, vrijednost_bool, vrijednost_tekst, verifikovano
                FROM cinjenice_prijave WHERE prijava_id = ?
                """, row -> Map.entry(row.getString("izvor_sifra"),
                new Fact(row.getBigDecimal("vrijednost_broj"), row.getObject("vrijednost_bool", Boolean.class),
                        row.getString("vrijednost_tekst"), row.getBoolean("verifikovano"))), applicationId)) {
            facts.put(entry.getKey(), entry.getValue());
        }
        return facts;
    }
}
