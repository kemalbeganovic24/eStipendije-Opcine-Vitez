package ba.vitez.estipendija.service;

/** Racun je privremeno zakljucan zbog previse neuspjelih prijava. */
public class AccountLockedException extends RuntimeException {

    public AccountLockedException(String message) {
        super(message);
    }
}
