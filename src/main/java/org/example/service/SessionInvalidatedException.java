
package org.example.service;

public final class SessionInvalidatedException
        extends SecurityException {

    public SessionInvalidatedException() {
        super("Vaša sesija više nije važeća. Prijavite se ponovo.");
    }
}
