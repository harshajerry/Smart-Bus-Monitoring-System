package com.smartbus.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "app_users")
public class AppUser {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(nullable = false, unique = true, length = 60) public String username;
    @Column(name = "password_hash", nullable = false, length = 100) public String passwordHash;
    /** ADMIN or VIEWER */
    @Column(nullable = false, length = 12) public String role;
    public boolean enabled = true;
    @Column(name = "created_at") public Instant createdAt;
}
