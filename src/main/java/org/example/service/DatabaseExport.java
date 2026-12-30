package org.example.service;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPOutputStream;

/**
 * Izvoz podataka svih tabela u SQL INSERT naredbe (gzip). Izvozi samo podatke: struktura i okidači su u db/ folderu.
 * Generisane kolone se preskaču jer se ne mogu upisivati.
 */
final class DatabaseExport {
    private static final int ROWS_PER_INSERT = 200;

    private DatabaseExport() {}

    static void write(Connection connection, Path target) throws SQLException, IOException {
        try (var out = new GZIPOutputStream(Files.newOutputStream(target));
             var writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8))) {
            writer.write("-- eStipendija Vitez: izvoz podataka\n");
            writer.write("-- Sadrzi licne podatke i hash-eve lozinki: cuvati na sigurnom mjestu.\n");
            writer.write("SET NAMES utf8mb4;\nSET FOREIGN_KEY_CHECKS=0;\n\n");
            for (String table : tables(connection)) {
                exportTable(connection, table, writer);
            }
            writer.write("SET FOREIGN_KEY_CHECKS=1;\n");
        }
    }

    private static List<String> tables(Connection connection) throws SQLException {
        List<String> tables = new ArrayList<>();
        try (var statement = connection.prepareStatement("""
                SELECT table_name AS naziv FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE' ORDER BY table_name
                """); ResultSet rows = statement.executeQuery()) {
            while (rows.next()) tables.add(rows.getString("naziv"));
        }
        return tables;
    }

    private static List<String> columns(Connection connection, String table) throws SQLException {
        List<String> columns = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT column_name AS naziv, extra AS dodatno FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = ? ORDER BY ordinal_position
                """)) {
            statement.setString(1, table);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    String extra = rows.getString("dodatno");
                    // DEFAULT_GENERATED je zadana vrijednost obične kolone, npr. datum kreiranja.
                    if (extra == null || !(extra.contains("STORED GENERATED") || extra.contains("VIRTUAL GENERATED"))) {
                        columns.add(rows.getString("naziv"));
                    }
                }
            }
        }
        return columns;
    }

    private static void exportTable(Connection connection, String table, BufferedWriter writer)
            throws SQLException, IOException {
        List<String> columns = columns(connection, table);
        if (columns.isEmpty()) return;
        String names = String.join(", ", columns.stream().map(DatabaseExport::identifier).toList());
        writer.write("-- " + table + "\n");
        try (var statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT " + names + " FROM " + identifier(table))) {
            ResultSetMetaData meta = rows.getMetaData();
            int inBatch = 0;
            while (rows.next()) {
                writer.write(inBatch == 0
                        ? "INSERT INTO " + identifier(table) + " (" + names + ") VALUES\n("
                        : ",\n(");
                for (int index = 1; index <= meta.getColumnCount(); index++) {
                    if (index > 1) writer.write(", ");
                    writer.write(value(rows, meta, index));
                }
                writer.write(")");
                if (++inBatch == ROWS_PER_INSERT) {
                    writer.write(";\n");
                    inBatch = 0;
                }
            }
            if (inBatch > 0) writer.write(";\n");
        }
        writer.write("\n");
    }

    private static String value(ResultSet rows, ResultSetMetaData meta, int index) throws SQLException {
        int type = meta.getColumnType(index);
        switch (type) {
            case Types.BIT, Types.BOOLEAN -> {
                boolean flag = rows.getBoolean(index);
                return rows.wasNull() ? "NULL" : flag ? "1" : "0";
            }
            case Types.TINYINT, Types.SMALLINT, Types.INTEGER, Types.BIGINT, Types.DECIMAL, Types.NUMERIC,
                 Types.FLOAT, Types.REAL, Types.DOUBLE -> {
                String number = rows.getString(index);
                return number == null ? "NULL" : number;
            }
            case Types.BINARY, Types.VARBINARY, Types.LONGVARBINARY, Types.BLOB -> {
                byte[] bytes = rows.getBytes(index);
                if (bytes == null) return "NULL";
                StringBuilder hex = new StringBuilder("0x");
                for (byte b : bytes) hex.append(String.format("%02x", b));
                return bytes.length == 0 ? "''" : hex.toString();
            }
            default -> {
                String text = rows.getString(index);
                return text == null ? "NULL" : quote(text);
            }
        }
    }

    static String identifier(String name) {
        return "`" + name.replace("`", "``") + "`";
    }

    static String quote(String text) {
        StringBuilder out = new StringBuilder("'");
        for (char c : text.toCharArray()) {
            switch (c) {
                case '\\' -> out.append("\\\\");
                case '\'' -> out.append("\\'");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\0' -> out.append("\\0");
                case 0x1a -> out.append("\\Z");
                default -> out.append(c);
            }
        }
        return out.append('\'').toString();
    }
}
