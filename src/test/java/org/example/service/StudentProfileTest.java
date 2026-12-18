package org.example.service;

import org.example.dao.AuditDao;
import org.example.dao.StudentDao;
import org.example.dao.UserDao;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.Student;
import org.example.model.User;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StudentProfileTest {

    private final UserDao users = mock(UserDao.class);
    private final StudentDao students = mock(StudentDao.class);
    private final AuditDao audit = mock(AuditDao.class);
    private final Connection connection = mock(Connection.class);
    private final StudentService service = new StudentService(users, students, audit, () -> connection);

    @AfterEach
    void clearSession() {
        Session.clear();
    }

    private void login(Role role) {
        User user = new User();
        user.setId(7L);
        user.setIme("Demo");
        user.setPrezime("Kandidat");
        user.setKorisnickoIme("demo.kandidat");
        Session.setCurrentUser(new AuthUser(user, role));
    }

    private void loginStudent() throws SQLException {
        login(Role.STUDENT);
        when(users.lockActiveAccount(connection, 7L, Role.STUDENT)).thenReturn(Optional.of("hash"));
    }

    private Student profile() {
        Student student = new Student(7L, LocalDate.of(2000, 2, 29), "Testna 1", "Vitez", "Vitez");
        student.setJmbg("2902000990010");
        student.setId(12L);
        return student;
    }

    @Test
    void createsOnlyForCurrentUserAndAuditsSavedId() throws Exception {
        loginStudent();
        Student input = profile();
        input.setKorisnikId(99L);
        input.setId(88L);
        input.setNazivFakulteta("  Testni fakultet  ");
        Student saved = profile();
        when(students.findByUserId(connection, 7L))
                .thenReturn(Optional.empty()).thenReturn(Optional.empty()).thenReturn(Optional.of(saved));

        assertTrue(service.findOwnProfile().isEmpty());
        assertSame(saved, service.createOwnProfile(input));

        var created = ArgumentCaptor.forClass(Student.class);
        verify(students).insert(eq(connection), eq(7L), created.capture());
        assertNull(created.getValue().getId());
        assertNull(created.getValue().getKorisnikId());
        assertEquals(saved.getJmbg(), created.getValue().getJmbg());
        assertEquals(saved.getDatumRodjenja(), created.getValue().getDatumRodjenja());
        assertEquals("Testni fakultet", created.getValue().getNazivFakulteta());
        verify(audit).log(eq(connection), eq(7L), eq("INSERT"), eq("studenti"), eq(12L), anyString());
    }

    @Test
    void existingProfileCannotBeOverwrittenThroughCreation() throws Exception {
        loginStudent();
        when(students.findByUserId(connection, 7L)).thenReturn(Optional.of(profile()));

        assertThrows(IllegalArgumentException.class, () -> service.createOwnProfile(profile()));
        verify(students, never()).insert(any(), anyLong(), any());
        verify(students, never()).update(any(), anyLong(), any());
        verifyNoInteractions(audit);
    }

    @Test
    void updatePreservesIdentityAndAuditsCurrentProfile() throws Exception {
        loginStudent();
        Student saved = profile();
        when(students.findByUserId(connection, 7L)).thenReturn(Optional.of(saved));
        Student input = profile();
        input.setId(44L);
        input.setKorisnikId(99L);
        input.setJmbg("other");
        input.setDatumRodjenja(LocalDate.now());
        input.setProsjekOcjena(new BigDecimal("8.50"));

        assertSame(saved, service.updateOwnProfile(input));
        var changes = ArgumentCaptor.forClass(Student.class);
        verify(students).update(eq(connection), eq(7L), changes.capture());
        assertNull(changes.getValue().getJmbg());
        assertNull(changes.getValue().getDatumRodjenja());
        assertEquals(input.getProsjekOcjena(), changes.getValue().getProsjekOcjena());
        verify(audit).log(eq(connection), eq(7L), eq("UPDATE"), eq("studenti"), eq(12L), anyString());
    }

    @Test
    void invalidIdentityOrMissingAddressPreventsCreation() throws Exception {
        loginStudent();
        Student input = profile();
        input.setJmbg("123");
        assertThrows(IllegalArgumentException.class, () -> service.createOwnProfile(input));
        input.setJmbg(profile().getJmbg());
        input.setAdresa(" ");
        assertThrows(IllegalArgumentException.class, () -> service.createOwnProfile(input));
        verifyNoInteractions(students, audit);
    }

    @Test
    void duplicateJmbgRollsBackWithoutExposingPersonalData() throws Exception {
        loginStudent();
        when(students.findByUserId(connection, 7L)).thenReturn(Optional.empty());
        doThrow(new SQLException("Duplicate entry '2902000990010' for key 'studenti.uq_studenti_jmbg'", "23000", 1062))
                .when(students).insert(eq(connection), eq(7L), any());

        var error = assertThrows(IllegalArgumentException.class, () -> service.createOwnProfile(profile()));
        assertEquals("Za uneseni JMBG već postoji račun.", error.getMessage());
        verify(connection).rollback();
        verifyNoInteractions(audit);
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"ADMIN", "KOMISIJA"})
    void staffCannotEnterOrChangeCandidateData(Role role) {
        login(role);
        assertThrows(SecurityException.class, service::findOwnProfile);
        assertThrows(SecurityException.class, () -> service.createOwnProfile(profile()));
        assertThrows(SecurityException.class, () -> service.updateOwnProfile(profile()));
        verifyNoInteractions(connection, students, audit);
    }

    @Test
    void inactiveStudentIsNotTreatedAsMissingProfile() {
        login(Role.STUDENT);
        assertThrows(SecurityException.class, service::findOwnProfile);
        assertThrows(SecurityException.class, () -> service.createOwnProfile(profile()));
        assertThrows(SecurityException.class, () -> service.updateOwnProfile(profile()));
        verifyNoInteractions(students, audit);
    }
}
