package in.macromeal.identity.repository;

import in.macromeal.identity.api.Role;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import java.time.Instant;

@Entity
public class AppUser {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String phone;
    private String name;
    @Enumerated(EnumType.STRING)
    private Role role = Role.CUSTOMER;
    private Instant createdAt;

    protected AppUser() {}

    public AppUser(String phone, Instant createdAt) {
        this.phone = phone;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public String getPhone() { return phone; }
    public String getName() { return name; }
    public Role getRole() { return role; }
    public void setName(String name) { this.name = name; }
    public void setRole(Role role) { this.role = role; }
}
