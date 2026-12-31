CREATE TABLE korisnici (id BIGINT PRIMARY KEY, ime VARCHAR, prezime VARCHAR);
CREATE TABLE studenti (
    id BIGINT PRIMARY KEY, korisnik_id BIGINT, broj_racuna VARCHAR, naziv_banke VARCHAR,
    adresa VARCHAR, mjesto VARCHAR
);
CREATE TABLE konkursi (id BIGINT PRIMARY KEY, naziv VARCHAR, akademska_godina VARCHAR);
CREATE TABLE kategorije_stipendija (id BIGINT PRIMARY KEY, naziv VARCHAR);
CREATE TABLE prijave (
    id BIGINT PRIMARY KEY, student_id BIGINT, broj_protokola VARCHAR, kategorija_id BIGINT, konkurs_id BIGINT
);
CREATE TABLE rang_liste (id BIGINT PRIMARY KEY, tip_liste VARCHAR, status VARCHAR);
CREATE TABLE rang_lista_stavke (
    id BIGINT PRIMARY KEY, rang_lista_id BIGINT, prijava_id BIGINT, pozicija INT, ukupno_bodova DECIMAL(10,2),
    ime_studenta_snapshot VARCHAR, prezime_studenta_snapshot VARCHAR, status_stipendije VARCHAR
);
CREATE TABLE sabloni_ugovora (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, naziv VARCHAR, verzija INT, sadrzaj_sablona VARCHAR,
    aktivan BOOLEAN DEFAULT TRUE, kreirao_korisnik_id BIGINT, kreirano_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE pdf_datoteke (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, originalni_naziv VARCHAR, sigurni_naziv VARCHAR, storage_kljuc VARCHAR,
    velicina_bajta BIGINT, mime_tip VARCHAR, sha256_hash VARCHAR, postavio_korisnik_id BIGINT,
    postavljeno_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE ugovori (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, prijava_id BIGINT NOT NULL UNIQUE REFERENCES prijave(id),
    rang_stavka_id BIGINT NOT NULL UNIQUE REFERENCES rang_lista_stavke(id),
    sablon_id BIGINT NOT NULL REFERENCES sabloni_ugovora(id), broj_ugovora VARCHAR NOT NULL UNIQUE,
    broj_racuna_snapshot VARCHAR NOT NULL, naziv_banke_snapshot VARCHAR NOT NULL,
    datum_ugovora DATE NOT NULL, datum_potpisivanja DATE, mjesecni_iznos DECIMAL(12,2), broj_rata INT,
    ukupni_iznos DECIMAL(14,2) GENERATED ALWAYS AS (mjesecni_iznos * broj_rata),
    status VARCHAR DEFAULT 'NACRT', pdf_datoteka_id BIGINT REFERENCES pdf_datoteke(id),
    kreirao_korisnik_id BIGINT NOT NULL, kreirano_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE audit_log (korisnik_id BIGINT, akcija VARCHAR, entitet VARCHAR, entitet_id BIGINT, opis VARCHAR);

INSERT INTO korisnici VALUES (1, 'Ana', 'Test'), (2, 'Ivan', 'Primjer'), (3, 'Ema', 'Primjer');
INSERT INTO studenti VALUES
    (11, 1, '  0123456789  ', '  Test banka  ', 'Ulica 1', 'Vitez'),
    (12, 2, '1234567890123456', 'Banka B', 'Ulica 2', 'Vitez'),
    (13, 3, '9876543210123456', 'Banka C', 'Ulica 3', 'Vitez');
INSERT INTO konkursi VALUES (20, 'Stipendije 2027', '2027/2028');
INSERT INTO kategorije_stipendija VALUES (30, 'Uspjeh');
INSERT INTO prijave VALUES (41, 11, 'P-41', 30, 20), (42, 12, 'P-42', 30, 20), (43, 13, 'P-43', 30, 20);
INSERT INTO rang_liste VALUES
    (51, 'PRELIMINARNA', 'OBJAVLJENA'),
    (52, 'KONACNA', 'NACRT'),
    (53, 'KONACNA', 'POTVRDJENA'),
    (54, 'KONACNA', 'OBJAVLJENA');
INSERT INTO rang_lista_stavke VALUES
    (61, 51, 41, 1, 92.75, 'Ana', 'Test', 'OSTVARIO'),
    (62, 52, 41, 1, 92.75, 'Ana', 'Test', 'OSTVARIO'),
    (63, 53, 41, 1, 92.75, 'Ana', 'Test', 'OSTVARIO'),
    (64, 54, 41, 1, 92.75, 'Ana', 'Test', 'OSTVARIO'),
    (65, 54, 42, 2, 70.00, 'Ivan', 'Primjer', 'ISPOD_CRTE'),
    (66, 54, 43, 3, 50.00, 'Ema', 'Primjer', 'ODBIJEN');
