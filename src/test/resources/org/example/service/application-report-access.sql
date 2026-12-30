CREATE TABLE uloge (id INT PRIMARY KEY, sifra VARCHAR);
CREATE TABLE korisnici (
    id BIGINT PRIMARY KEY, uloga_id INT, aktivan BOOLEAN, lozinka_hash VARCHAR DEFAULT 'hash',
    ime VARCHAR, prezime VARCHAR, korisnicko_ime VARCHAR, email VARCHAR
);
CREATE TABLE studenti (
    id BIGINT PRIMARY KEY, korisnik_id BIGINT, ime_roditelja VARCHAR, jmbg VARCHAR, datum_rodjenja DATE,
    adresa VARCHAR, mjesto VARCHAR, opcina VARCHAR, telefon VARCHAR, naziv_fakulteta VARCHAR,
    naziv_univerziteta VARCHAR, smjer VARCHAR, ciklus_studija VARCHAR, godina_studija INT,
    broj_indeksa VARCHAR, prosjek_ocjena DECIMAL(4,2), broj_racuna VARCHAR, vrsta_racuna VARCHAR,
    naziv_banke VARCHAR, kreiran_at TIMESTAMP, azuriran_at TIMESTAMP
);
CREATE TABLE konkursi (
    id BIGINT PRIMARY KEY, naziv VARCHAR, akademska_godina VARCHAR, opis VARCHAR,
    ukupan_budzet DECIMAL(12,2), broj_stipendija BIGINT, datum_od TIMESTAMP, datum_do TIMESTAMP,
    rok_dopune TIMESTAMP, rok_zalbi TIMESTAMP, status VARCHAR, kreirao_korisnik_id BIGINT,
    izmijenio_korisnik_id BIGINT, kreiran_at TIMESTAMP, azuriran_at TIMESTAMP
);
CREATE TABLE kategorije_stipendija (
    id BIGINT PRIMARY KEY, konkurs_id BIGINT, naziv VARCHAR, opis VARCHAR,
    kvota_stipendija INT, min_prosjek DECIMAL(4,2), aktivna BOOLEAN
);
CREATE TABLE prijave (
    id BIGINT PRIMARY KEY, student_id BIGINT, konkurs_id BIGINT, kategorija_id BIGINT,
    fakultet_snapshot VARCHAR, univerzitet_snapshot VARCHAR, smjer_snapshot VARCHAR, ciklus_studija_snapshot VARCHAR,
    godina_studija_snapshot INT, prosjek_ocjena_snapshot DECIMAL(4,2), broj_protokola VARCHAR,
    vrijeme_zaprimanja TIMESTAMP, status VARCHAR, napomena VARCHAR, kreiran_at TIMESTAMP, azuriran_at TIMESTAMP
);
CREATE TABLE dodjele_prijava (id BIGINT PRIMARY KEY, prijava_id BIGINT, komisija_korisnik_id BIGINT, status VARCHAR);
CREATE TABLE clanovi_komisije_konkursa (konkurs_id BIGINT, korisnik_id BIGINT, aktivan BOOLEAN);
CREATE TABLE clanovi_domacinstva (
    id BIGINT PRIMARY KEY, prijava_id BIGINT, ime_prezime VARCHAR, srodstvo VARCHAR,
    godina_rodjenja INT, status_clana VARCHAR, je_podnosilac BOOLEAN
);
CREATE TABLE primanja_clanova (id BIGINT PRIMARY KEY, clan_domacinstva_id BIGINT);
CREATE TABLE tipovi_dokumenata (id INT PRIMARY KEY, sifra VARCHAR, naziv VARCHAR);
CREATE TABLE zahtjevi_dokumenata (
    id BIGINT PRIMARY KEY, konkurs_id BIGINT, kategorija_id BIGINT, tip_dokumenta_id INT, obavezan BOOLEAN,
    godina_od INT, godina_do INT, ciklus_studija VARCHAR, maksimalno_bajta BIGINT, odnosi_se_na VARCHAR,
    napomena VARCHAR, aktivan BOOLEAN
);
CREATE TABLE pdf_datoteke (id BIGINT PRIMARY KEY, originalni_naziv VARCHAR, velicina_bajta BIGINT, postavljeno_at TIMESTAMP);
CREATE TABLE dokumenti_prijave (
    id BIGINT PRIMARY KEY, prijava_id BIGINT, zahtjev_dokumenta_id BIGINT, pdf_datoteka_id BIGINT,
    clan_domacinstva_id BIGINT, subjekt_kljuc BIGINT, redni_broj INT, verzija INT, status VARCHAR,
    napomena_komisije VARCHAR, pregledao_korisnik_id BIGINT, pregledano_at TIMESTAMP
);
CREATE TABLE dodatni_zahtjevi_nacrta (id BIGINT, konkurs_id BIGINT, tip_dokumenta_id INT, obavezan BOOLEAN, napomena VARCHAR);
CREATE TABLE dodatni_prilozi_nacrta (
    id BIGINT, prijava_id BIGINT, zahtjev_dokumenta_id BIGINT, pdf_datoteka_id BIGINT, redni_broj INT, verzija INT
);
CREATE TABLE dokazi_primanja_nacrta (
    id BIGINT, prijava_id BIGINT, clan_domacinstva_id BIGINT, pdf_datoteka_id BIGINT,
    redni_broj INT, verzija INT, vrsta_primanja VARCHAR
);

INSERT INTO uloge VALUES (1, 'ADMIN'), (2, 'KOMISIJA'), (3, 'STUDENT');
INSERT INTO korisnici (id, uloga_id, aktivan, ime, prezime, korisnicko_ime, email) VALUES
    (1, 1, TRUE, 'Test', 'Administrator', 'admin', 'admin@example.invalid'),
    (2, 2, TRUE, 'Ivo', 'Test', 'ivo', 'ivo@example.invalid'),
    (3, 2, TRUE, 'Ema', 'Test', 'ema', 'ema@example.invalid'),
    (4, 3, TRUE, 'Ana', 'Anić', 'ana', 'ana@example.invalid'),
    (5, 3, TRUE, 'Dino', 'Delić', 'dino', 'dino@example.invalid');
INSERT INTO studenti (id, korisnik_id, adresa) VALUES (14, 4, 'Adresa A'), (15, 5, 'Adresa B');
INSERT INTO konkursi (id, naziv, akademska_godina, status) VALUES
    (20, 'Stipendije', '2026/2027', 'ZATVOREN'), (21, 'Sport', '2026/2027', 'ZATVOREN');
INSERT INTO kategorije_stipendija (id, konkurs_id, naziv, aktivna) VALUES (30, 20, 'Uspjeh', TRUE);
INSERT INTO prijave (id, student_id, konkurs_id, kategorija_id, broj_protokola, vrijeme_zaprimanja, status) VALUES
    (101, 14, 20, 30, 'STIP-101', '2026-10-01 10:00:00', 'PODNESENA'),
    (102, 15, 20, 30, 'STIP-102', '2026-10-01 11:00:00', 'U_PROVJERI');
INSERT INTO clanovi_komisije_konkursa VALUES (20, 2, TRUE), (20, 3, TRUE), (21, 2, TRUE);
INSERT INTO dodjele_prijava VALUES (41, 101, 2, 'DODIJELJENA'), (42, 102, 3, 'U_OBRADI');
INSERT INTO tipovi_dokumenata VALUES (1, 'STUDIJ', 'Potvrda o studiranju');
INSERT INTO zahtjevi_dokumenata (id, konkurs_id, tip_dokumenta_id, obavezan, odnosi_se_na, aktivan)
    VALUES (50, 20, 1, TRUE, 'STUDENT', TRUE);
INSERT INTO pdf_datoteke VALUES
    (61, 'ana-studij.pdf', 1000, '2026-10-01 09:00:00'), (62, 'dino-studij.pdf', 1000, '2026-10-01 09:30:00');
INSERT INTO dokumenti_prijave
    (id, prijava_id, zahtjev_dokumenta_id, pdf_datoteka_id, subjekt_kljuc, redni_broj, verzija, status)
    VALUES (71, 101, 50, 61, 0, 1, 1, 'NA_CEKANJU'), (72, 102, 50, 62, 0, 1, 1, 'NA_CEKANJU');
