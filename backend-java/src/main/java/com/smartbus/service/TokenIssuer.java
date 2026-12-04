package com.smartbus.service;

/** Creates login tokens (implemented with JWT in production). */
public interface TokenIssuer {
    String create(String username, String role);

    long expireSeconds();
}
