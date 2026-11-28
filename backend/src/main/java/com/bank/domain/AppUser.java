package com.bank.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "app_users")
public class AppUser {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true)
    private String username;
    @Column(name = "password_hash", nullable = false)
    private String passwordHash;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private Enums.Role role;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "customer_id")
    private Customer customer;

    protected AppUser() {}
    public AppUser(String username, String passwordHash, Enums.Role role, Customer customer) {
        this.username = username; this.passwordHash = passwordHash; this.role = role; this.customer = customer;
    }
    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getPasswordHash() { return passwordHash; }
    public Enums.Role getRole() { return role; }
    public Customer getCustomer() { return customer; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
}
