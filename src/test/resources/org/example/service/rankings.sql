CREATE TABLE kategorije_stipendija (
    id BIGINT PRIMARY KEY, konkurs_id BIGINT, naziv VARCHAR, opis VARCHAR,
    kvota_stipendija INT NOT NULL, min_prosjek DECIMAL(4,2), aktivna BOOLEAN DEFAULT TRUE
);
CREATE TABLE korisnici (id BIGINT PRIMARY KEY, ime VARCHAR, prezime VARCHAR);
CREATE TABLE studenti (id BIGINT PRIMARY KEY, korisnik_id BIGINT REFERENCES korisnici(id));
CREATE TABLE prijave (
    id BIGINT PRIMARY KEY, student_id BIGINT REFERENCES studenti(id), kategorija_id BIGINT, status VARCHAR,
    prosjek_ocjena_snapshot DECIMAL(4,2), godina_studija_snapshot INT, vrijeme_zaprimanja TIMESTAMP,
    broj_protokola VARCHAR, fakultet_snapshot VARCHAR
);
CREATE TABLE bodovi_prijave (
    prijava_id BIGINT REFERENCES prijave(id), kriterij_id BIGINT, automatski_bodovi DECIMAL(8,2),
    korigovani_bodovi DECIMAL(8,2), konacni_bodovi DECIMAL(8,2) NOT NULL,
    PRIMARY KEY (prijava_id, kriterij_id)
);
CREATE TABLE clanovi_domacinstva (
    id BIGINT PRIMARY KEY, prijava_id BIGINT, ime_prezime VARCHAR, srodstvo VARCHAR,
    godina_rodjenja INT, status_clana VARCHAR, je_podnosilac BOOLEAN
);
CREATE TABLE primanja_clanova (
    id BIGINT PRIMARY KEY, clan_domacinstva_id BIGINT, vrsta_primanja VARCHAR, opis VARCHAR, mjesecni_iznos DECIMAL(12,2)
);
CREATE TABLE pravila_izjednacenja (konkurs_id BIGINT, kategorija_id BIGINT, prioritet INT, pravilo VARCHAR);
CREATE TABLE rang_liste (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, kategorija_id BIGINT REFERENCES kategorije_stipendija(id),
    verzija_broj INT NOT NULL, tip_liste VARCHAR NOT NULL, status VARCHAR DEFAULT 'NACRT',
    kreirao_korisnik_id BIGINT, potvrdio_korisnik_id BIGINT, objavio_korisnik_id BIGINT,
    kreirano_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, UNIQUE (kategorija_id, verzija_broj)
);
CREATE TABLE rang_lista_stavke (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, rang_lista_id BIGINT REFERENCES rang_liste(id),
    prijava_id BIGINT REFERENCES prijave(id), pozicija INT, ukupno_bodova DECIMAL(10,2),
    ime_studenta_snapshot VARCHAR, prezime_studenta_snapshot VARCHAR, prosjek_snapshot DECIMAL(4,2),
    prihod_po_clanu_snapshot DECIMAL(14,2), godina_studija_snapshot INT, vrijeme_zaprimanja_snapshot TIMESTAMP,
    status_stipendije VARCHAR, primijenjen_tie_breaker VARCHAR,
    UNIQUE (rang_lista_id, prijava_id), UNIQUE (rang_lista_id, pozicija)
);
CREATE TABLE audit_log (korisnik_id BIGINT, akcija VARCHAR, entitet VARCHAR, entitet_id BIGINT, opis VARCHAR);

INSERT INTO kategorije_stipendija (id, konkurs_id, naziv, kvota_stipendija) VALUES
    (10, 1, 'Uspjeh', 2), (20, 1, 'Sport', 1), (30, 1, 'Bez prijava', 3);
INSERT INTO korisnici VALUES
    (1, 'Ana', 'Anić'), (2, 'Boris', 'Babić'), (3, 'Dina', 'Delić'),
    (4, 'Ema', 'Emić'), (5, 'Filip', 'Filipić'), (6, 'Hana', 'Hadžić');
INSERT INTO studenti VALUES (11, 1), (12, 2), (13, 3), (14, 4), (15, 5), (16, 6);
INSERT INTO prijave VALUES
    (101, 11, 10, 'PROVJERENA',    8.00, 1, '2027-10-01 10:00:00', 'P-1', 'Pravo'),
    (102, 12, 10, 'BODOVANA',      9.50, 2, '2027-10-01 11:00:00', 'P-2', 'Medicina'),
    (103, 13, 10, 'NA_RANG_LISTI', 9.00, 3, '2027-10-01 12:00:00', 'P-3', 'Ekonomija'),
    (104, 14, 10, 'BODOVANA',      9.80, 4, '2027-10-01 13:00:00', 'P-4', 'Pravo'),
    (105, 15, 10, 'PROVJERENA',    9.90, 4, '2027-10-01 14:00:00', 'P-5', 'Medicina'),
    (106, 16, 20, 'BODOVANA',     10.00, 5, '2027-10-01 15:00:00', 'P-6', 'Ekonomija');

-- Prijava 101 vodi tek nakon korekcije. Prijava 104 ima nula bodova, a 105 nije bodovana.
INSERT INTO bodovi_prijave VALUES
    (101, 1, 10.00, 70.25, 70.25), (101, 2, 20.00, NULL, 20.00),
    (102, 1, 80.00, NULL, 80.00), (103, 1, 80.00, NULL, 80.00),
    (104, 1, 0.00, NULL, 0.00), (106, 1, 99.00, NULL, 99.00);
INSERT INTO clanovi_domacinstva VALUES
    (21, 102, 'Boris Babić', 'STUDENT', 2006, 'STUDENT_UCENIK', TRUE),
    (22, 103, 'Dina Delić', 'STUDENT', 2005, 'STUDENT_UCENIK', TRUE),
    (23, 103, 'Ivo Delić', 'OTAC', 1977, 'ZAPOSLEN', FALSE);
INSERT INTO primanja_clanova VALUES
    (31, 21, 'HONORAR', NULL, 500.00), (32, 23, 'PLATA', NULL, 600.00);
