
package org.example.dao;

import org.example.model.Student;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.sql.Connection;
import java.sql.PreparedStatement;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class StudentDaoSecurityTest {

    @Test
    void sqlInjectionUnosSeProsljedjujeKaoParametar()
            throws Exception {

        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);

        when(connection.prepareStatement(anyString()))
                .thenReturn(statement);

        Student student = new Student();
        student.setAdresa("' OR '1'='1");
        student.setMjesto("Vitez");
        student.setOpcina("Vitez");

        StudentDao dao = new StudentDao();
        dao.insert(connection, 1L, student);

        verify(statement).setString(2, "' OR '1'='1");

        ArgumentCaptor<String> sqlCaptor =
                ArgumentCaptor.forClass(String.class);

        verify(connection).prepareStatement(sqlCaptor.capture());

        String sql = sqlCaptor.getValue();

        assertTrue(sql.contains("adresa = ?"));
        assertFalse(sql.contains("' OR '1'='1"));

        verify(statement).executeUpdate();
    }
}
