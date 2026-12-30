CREATE TABLE uloge (id INT PRIMARY KEY, sifra VARCHAR NOT NULL UNIQUE);
CREATE TABLE korisnici (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    uloga_id INT NOT NULL REFERENCES uloge(id),
    ime VARCHAR NOT NULL, prezime VARCHAR NOT NULL,
    korisnicko_ime VARCHAR NOT NULL UNIQUE, email VARCHAR NOT NULL UNIQUE,
    lozinka_hash VARCHAR NOT NULL, aktivan BOOLEAN NOT NULL DEFAULT TRUE,
    neuspjeli_pokusaji INT NOT NULL DEFAULT 0, zakljucan_do TIMESTAMP
);
CREATE TABLE audit_log (
    korisnik_id BIGINT REFERENCES korisnici(id), akcija VARCHAR, entitet VARCHAR,
    entitet_id BIGINT, opis VARCHAR
);

INSERT INTO uloge VALUES (1, 'ADMIN'), (2, 'KOMISIJA'), (3, 'STUDENT');
INSERT INTO korisnici (id, uloga_id, ime, prezime, korisnicko_ime, email, lozinka_hash, aktivan) VALUES
    (1, 1, 'Ema', 'Marić', 'admin', 'admin@example.invalid', 'admin-hash', TRUE),
    (2, 2, 'Dino', 'Delić', 'komisija', 'komisija@example.invalid', 'komisija-hash', TRUE),
    (3, 3, 'Ena', 'Primjer', 'student', 'student@example.invalid', 'student-hash', TRUE),
    (4, 2, 'Ana', 'Anić', 'neaktivan', 'neaktivan@example.invalid', 'neaktivan-hash', FALSE);
UPDATE korisnici SET neuspjeli_pokusaji = 5, zakljucan_do = CURRENT_TIMESTAMP + INTERVAL '1' DAY WHERE id = 3;
