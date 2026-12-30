CREATE TABLE uloge (id INT PRIMARY KEY, sifra VARCHAR);
CREATE TABLE korisnici (
    id BIGINT PRIMARY KEY, uloga_id INT, ime VARCHAR, prezime VARCHAR,
    korisnicko_ime VARCHAR, email VARCHAR, aktivan BOOLEAN DEFAULT TRUE
);
CREATE TABLE audit_log (
    id BIGINT PRIMARY KEY, korisnik_id BIGINT, uloga_snapshot VARCHAR, akcija VARCHAR,
    entitet VARCHAR, entitet_id BIGINT, opis VARCHAR, ip_adresa VARCHAR,
    stara_vrijednost VARCHAR, nova_vrijednost VARCHAR, vrijeme_akcije TIMESTAMP(6)
);

INSERT INTO uloge VALUES (1, 'ADMIN'), (2, 'KOMISIJA'), (3, 'STUDENT');
INSERT INTO korisnici (id, uloga_id, ime, prezime, korisnicko_ime) VALUES
    (1, 1, 'Ana', 'Marić', 'admin_vitez'),
    (2, 2, 'Dino', 'Delić', 'clan02'),
    (3, 3, 'Ema', 'Ivić', 'student03');

INSERT INTO audit_log (id, korisnik_id, uloga_snapshot, akcija, entitet, entitet_id, vrijeme_akcije) VALUES
    (1, 1, 'ADMIN', 'UPDATE', 'prijave', 11, '2026-05-10 08:59:59.999999'),
    (2, 1, 'ADMIN', 'UPDATE', 'prijave', 12, '2026-05-10 09:00:00'),
    (3, 2, 'KOMISIJA', 'UPDATE', 'prijave', 13, '2026-05-10 10:00:00'),
    (4, 1, 'ADMIN', 'INSERT', 'prijave', 14, '2026-05-10 11:00:00'),
    (5, 1, 'ADMIN', 'UPDATE', 'konkursi', 15, '2026-05-10 12:00:00'),
    (6, 1, 'ADMIN', 'UPDATE', 'prijave', 16, '2026-05-10 13:00:00'),
    (7, 1, 'ADMIN', 'UPDATE', 'prijave', 17, '2026-05-10 13:00:00.000001'),
    (8, 3, 'STUDENT', 'LOGIN', 'korisnici', 3, '2026-05-10 14:00:00'),
    (9, NULL, 'SISTEM', 'LOGIN_FAILED', 'korisnici', NULL, '2026-05-10 15:00:00');
