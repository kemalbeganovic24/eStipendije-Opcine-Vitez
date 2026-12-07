package org.example.dao;

import org.example.model.Student;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Optional;

/** Candidates are the student profiles already managed by StudentDao. */
public final class CandidateDao extends StudentDao {
    public Optional<Student> findById(Connection connection, long id) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM studenti WHERE id = ?", StudentDao::map, id);
    }

    public Optional<Student> findByJmbg(Connection connection, String jmbg) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM studenti WHERE jmbg = ?", StudentDao::map, jmbg);
    }
}
