package com.nidaam.homesense.security;

import com.nidaam.homesense.model.entity.Enums;

/** The caller behind a request, rebuilt from the JWT on every call. */
public record AuthUser(Long id, String email, String fullName, Enums.Role role) {

    public boolean isAdmin() {
        return role == Enums.Role.ADMIN;
    }

    public String firstName() {
        return fullName.split(" ")[0];
    }
}
