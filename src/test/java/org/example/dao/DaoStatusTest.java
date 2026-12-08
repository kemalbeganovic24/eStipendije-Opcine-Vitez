package org.example.dao;

import org.example.model.Application;
import org.example.model.StatusDokumenta;
import org.example.model.StatusPrijave;
import org.example.model.StatusZalbe;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DaoStatusTest {
    private final Connection connection = mock(Connection.class);

    @Test
    void applicationDaoMapsDraftWithMissingStudyDataAndNoProtocol() throws SQLException {
        PreparedStatement statement = mock(PreparedStatement.class);
        ResultSet row = mock(ResultSet.class);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(row);
        when(row.next()).thenReturn(true);
        when(row.getLong("id")).thenReturn(19L);
        when(row.getLong("student_id")).thenReturn(8L);
        when(row.getLong("konkurs_id")).thenReturn(12L);
        when(row.getLong("kategorija_id")).thenReturn(14L);
        when(row.getString("status")).thenReturn("DRAFT");

        Application draft = new ApplicationDao().findById(connection, 19L).orElseThrow();

        assertEquals(19L, draft.getId());
        assertEquals(8L, draft.getStudentId());
        assertEquals(12L, draft.getKonkursId());
        assertEquals(14L, draft.getKategorijaId());
        assertEquals(StatusPrijave.DRAFT, draft.getStatus());
        assertNull(draft.getCiklusStudijaSnapshot());
        assertNull(draft.getGodinaStudijaSnapshot());
        assertNull(draft.getBrojProtokola());
        assertNull(draft.getVrijemeZaprimanja());
        verify(statement).setObject(1, 19L);
    }

    @ParameterizedTest
    @NullSource
    @EnumSource(value = StatusDokumenta.class, names = "NA_CEKANJU")
    void documentDaoRejectsMissingReviewDecisionBeforeExecutingSql(StatusDokumenta decision) {
        DocumentDao documents = new DocumentDao();

        assertThrows(IllegalArgumentException.class,
                () -> documents.review(connection, 19L, decision, "Provjera dokumenta", 8L));

        verifyNoInteractions(connection);
    }

    @ParameterizedTest
    @NullSource
    @EnumSource(value = StatusZalbe.class, names = {"PODNESENA", "U_OBRADI"})
    void appealDaoRejectsMissingOrNonFinalDecisionBeforeExecutingSql(StatusZalbe decision) {
        AppealDao appeals = new AppealDao();

        assertThrows(IllegalArgumentException.class,
                () -> appeals.resolve(connection, 19L, decision, "Provjera žalbe", 8L));

        verifyNoInteractions(connection);
    }
}
