package io.github.mohsenbernaoui.helpdesk.user;

import io.github.mohsenbernaoui.helpdesk.ticket.Team;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import java.time.Instant;
import org.hibernate.annotations.DynamicUpdate;

@Entity
// Only changed columns are written, so routing cannot undo an availability change made at the same time.
@DynamicUpdate
public class UserAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String username;
    private String displayName;
    private String passwordHash;
    @Enumerated(EnumType.STRING)
    private Role role;
    @ManyToOne(fetch = FetchType.LAZY)
    private Team team;
    private boolean available = true;
    private Instant lastAssignedAt;

    protected UserAccount() {
    }

    public UserAccount(String username, String displayName, String passwordHash, Role role, Team team) {
        this.username = username;
        this.displayName = displayName;
        this.passwordHash = passwordHash;
        this.role = role;
        this.team = team;
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getDisplayName() { return displayName; }
    public String getPasswordHash() { return passwordHash; }
    public Role getRole() { return role; }
    public Team getTeam() { return team; }
    public boolean isAvailable() { return available; }
    public Instant getLastAssignedAt() { return lastAssignedAt; }

    public void setAvailable(boolean available) { this.available = available; }
    public void assignedAt(Instant when) { this.lastAssignedAt = when; }
}
