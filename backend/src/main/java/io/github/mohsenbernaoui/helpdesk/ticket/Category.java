package io.github.mohsenbernaoui.helpdesk.ticket;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

@Entity
public class Category {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    @ManyToOne(fetch = FetchType.LAZY)
    private Team team;

    protected Category() {
    }

    public Category(String name, Team team) {
        this.name = name;
        this.team = team;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public Team getTeam() { return team; }
}
