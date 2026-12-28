package org.example.service;

import org.example.dao.ApplicationDao;
import org.example.model.StatusPrijave;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.example.model.StatusPrijave.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ApplicationStatusServiceTest {
    private static final Map<StatusPrijave, Set<StatusPrijave>> EXPECTED = Map.ofEntries(
            Map.entry(DRAFT, Set.of(PODNESENA)),
            Map.entry(PODNESENA, Set.of(U_PROVJERI, DOPUNA_TRAZENA, POVUCENA)),
            Map.entry(U_PROVJERI, Set.of(DOPUNA_TRAZENA, PROVJERENA)),
            Map.entry(DOPUNA_TRAZENA, Set.of(U_PROVJERI, POVUCENA)),
            Map.entry(PROVJERENA, Set.of(BODOVANA, DOPUNA_TRAZENA)),
            Map.entry(BODOVANA, Set.of(NA_RANG_LISTI)),
            Map.entry(NA_RANG_LISTI, Set.of(ZALBA, ODOBRENA, ODBIJENA)),
            Map.entry(ZALBA, Set.of(NA_RANG_LISTI)),
            Map.entry(ODOBRENA, Set.of(KONACNA)),
            Map.entry(ODBIJENA, Set.of(KONACNA)),
            Map.entry(KONACNA, Set.of()),
            Map.entry(POVUCENA, Set.of())
    );

    static Stream<Arguments> statusPairs() {
        return Stream.of(StatusPrijave.values()).flatMap(from ->
                Stream.of(StatusPrijave.values()).map(to -> Arguments.of(from, to)));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @MethodSource("statusPairs")
    void validatesEveryStatusPair(StatusPrijave from, StatusPrijave to) {
        boolean expected = EXPECTED.get(from).contains(to);
        assertEquals(expected, ApplicationStatusService.canTransition(from, to));
        assertEquals(expected, from.canTransitionTo(to));
        if (expected) {
            assertDoesNotThrow(() -> ApplicationStatusService.requireTransition(from, to));
        } else {
            assertThrows(IllegalArgumentException.class,
                    () -> ApplicationStatusService.requireTransition(from, to));
        }
    }

    @Test
    void exposesCompleteImmutableRules() {
        assertEquals(Set.of(StatusPrijave.values()), EXPECTED.keySet());
        EXPECTED.forEach((from, targets) ->
                assertEquals(targets, ApplicationStatusService.allowedTransitions(from)));
        assertThrows(UnsupportedOperationException.class,
                () -> ApplicationStatusService.allowedTransitions(DRAFT).add(KONACNA));
    }

    @Test
    void rejectsMissingStatuses() {
        assertTrue(ApplicationStatusService.allowedTransitions(null).isEmpty());
        assertFalse(ApplicationStatusService.canTransition(null, PODNESENA));
        assertFalse(ApplicationStatusService.canTransition(DRAFT, null));
        assertFalse(ApplicationStatusService.canTransition(null, null));
        assertThrows(IllegalArgumentException.class,
                () -> ApplicationStatusService.requireTransition(null, null));
    }

    @Test
    void delegatesValidTransitionInsideExistingTransaction() throws SQLException {
        var connection = mock(Connection.class);
        var dao = mock(ApplicationDao.class);
        when(dao.updateStatus(connection, 42L, DRAFT, PODNESENA)).thenReturn(true);

        ApplicationStatusService.transition(connection, dao, 42L, DRAFT, PODNESENA);

        verify(dao).updateStatus(connection, 42L, DRAFT, PODNESENA);
        verifyNoMoreInteractions(dao);
        verifyNoInteractions(connection);
    }

    @Test
    void rejectsInvalidTransitionAndIdBeforeCallingDao() {
        var connection = mock(Connection.class);
        var dao = mock(ApplicationDao.class);

        assertThrows(IllegalArgumentException.class,
                () -> ApplicationStatusService.transition(connection, dao, 42L, DRAFT, KONACNA));
        assertThrows(IllegalArgumentException.class,
                () -> ApplicationStatusService.transition(connection, dao, 0L, DRAFT, PODNESENA));
        assertThrows(IllegalArgumentException.class,
                () -> ApplicationStatusService.transition(connection, dao, 42L, KONACNA, DRAFT));
        verifyNoInteractions(dao, connection);
    }

    @Test
    void rejectsStaleStatusOrMissingApplication() throws SQLException {
        var connection = mock(Connection.class);
        var dao = mock(ApplicationDao.class);
        when(dao.updateStatus(connection, 42L, DRAFT, PODNESENA)).thenReturn(false);

        assertThrows(IllegalArgumentException.class,
                () -> ApplicationStatusService.transition(connection, dao, 42L, DRAFT, PODNESENA));
        verify(dao).updateStatus(connection, 42L, DRAFT, PODNESENA);
        verifyNoInteractions(connection);
    }

    @Test
    void propagatesSqlFailureToTransactionOwner() throws SQLException {
        var connection = mock(Connection.class);
        var dao = mock(ApplicationDao.class);
        var failure = new SQLException("test");
        when(dao.updateStatus(connection, 42L, DRAFT, PODNESENA)).thenThrow(failure);

        assertSame(failure, assertThrows(SQLException.class,
                () -> ApplicationStatusService.transition(connection, dao, 42L, DRAFT, PODNESENA)));
        verifyNoInteractions(connection);
    }
}
