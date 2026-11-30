package org.example.model;

public record AuthUser(User user, Role role) {

    public String fullName() {
        return user.getIme() + " " + user.getPrezime();
    }
}
