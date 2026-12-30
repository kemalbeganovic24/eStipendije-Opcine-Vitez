CREATE ALIAS UTC_TIMESTAMP FOR 'org.example.service.AppealServiceTest.utcTimestamp';
CREATE TABLE korisnici (id BIGINT PRIMARY KEY, ime VARCHAR, prezime VARCHAR);
CREATE TABLE studenti (id BIGINT PRIMARY KEY, korisnik_id BIGINT REFERENCES korisnici(id));
CREATE TABLE konkursi (id BIGINT PRIMARY KEY, naziv VARCHAR, rok_zalbi TIMESTAMP);
CREATE TABLE kategorije_stipendija (id BIGINT PRIMARY KEY, naziv VARCHAR);
CREATE TABLE prijave (
    id BIGINT PRIMARY KEY, student_id BIGINT REFERENCES studenti(id), konkurs_id BIGINT,
    kategorija_id BIGINT, broj_protokola VARCHAR
);
CREATE TABLE rang_liste (
    id BIGINT PRIMARY KEY, kategorija_id BIGINT, tip_liste VARCHAR, status VARCHAR,
    verzija_broj INT, datum_objave TIMESTAMP
);
CREATE TABLE rang_lista_stavke (
    rang_lista_id BIGINT, prijava_id BIGINT, pozicija INT, ukupno_bodova DECIMAL(10,2),
    status_stipendije VARCHAR, ime_studenta_snapshot VARCHAR, prezime_studenta_snapshot VARCHAR
);
CREATE TABLE clanovi_komisije_konkursa (konkurs_id BIGINT, korisnik_id BIGINT, aktivan BOOLEAN);
CREATE TABLE zalbe (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, prijava_id BIGINT NOT NULL REFERENCES prijave(id),
    rang_lista_id BIGINT NOT NULL REFERENCES rang_liste(id), tekst_zalbe VARCHAR NOT NULL,
    prilog_pdf_id BIGINT, podnesena_at TIMESTAMP DEFAULT UTC_TIMESTAMP(6), status VARCHAR DEFAULT 'PODNESENA',
    odluka_obrazlozenje VARCHAR, rijesio_korisnik_id BIGINT, rijeseno_at TIMESTAMP,
    UNIQUE (prijava_id, rang_lista_id)
);
CREATE TABLE audit_log (korisnik_id BIGINT, akcija VARCHAR, entitet VARCHAR, entitet_id BIGINT, opis VARCHAR);

INSERT INTO korisnici VALUES (1, 'Ana', 'Anić'), (2, 'Ivo', 'Ivić'), (3, 'Ema', 'Emić'), (4, 'Dino', 'Delić');
INSERT INTO studenti VALUES (11, 1), (12, 2);
INSERT INTO konkursi VALUES (20, 'Stipendije', '2026-12-28 12:00:00'), (21, 'Sport', '2026-12-29 12:00:00');
INSERT INTO kategorije_stipendija VALUES (30, 'Uspjeh'), (31, 'Sportisti');
INSERT INTO prijave VALUES (41, 11, 20, 30, 'P-41'), (42, 12, 21, 31, 'P-42');
INSERT INTO rang_liste VALUES
    (51, 30, 'PRELIMINARNA', 'OBJAVLJENA', 1, '2026-12-25 12:00:00'),
    (52, 31, 'PRELIMINARNA', 'OBJAVLJENA', 1, '2026-12-26 12:00:00'),
    (53, 30, 'KONACNA', 'OBJAVLJENA', 2, '2026-12-27 12:00:00'),
    (54, 30, 'PRELIMINARNA', 'NACRT', 3, NULL);
INSERT INTO rang_lista_stavke VALUES
    (51, 41, 3, 50.00, 'ISPOD_CRTE', 'Ana', 'Anić'),
    (52, 42, 1, 80.00, 'OSTVARIO', 'Ivo', 'Ivić'),
    (53, 41, 3, 50.00, 'ISPOD_CRTE', 'Ana', 'Anić'),
    (54, 41, 3, 50.00, 'ISPOD_CRTE', 'Ana', 'Anić');
INSERT INTO clanovi_komisije_konkursa VALUES (20, 3, TRUE), (21, 4, TRUE), (20, 4, FALSE);
