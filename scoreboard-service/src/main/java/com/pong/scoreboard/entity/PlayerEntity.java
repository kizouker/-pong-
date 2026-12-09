package com.pong.scoreboard.entity;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

@Entity
@Table(name = "players")
public class PlayerEntity extends PanacheEntityBase {

    @Id
    @Column(name = "player_id", nullable = false, length = 64)
    public String playerId;

    @Column(name = "username", nullable = false, unique = true, length = 32)
    public String username;

    @Column(name = "display_name", length = 64)
    public String displayName;

    @Column(name = "wins", nullable = false)
    public int wins = 0;

    @Column(name = "losses", nullable = false)
    public int losses = 0;

    @Column(name = "elo_rating", nullable = false)
    public int eloRating = 1200;

    @Column(name = "created_at", nullable = false)
    public OffsetDateTime createdAt;

    public PlayerEntity() {
    }

    public PlayerEntity(String playerId, String username, String displayName) {
        this.playerId = playerId;
        this.username = username;
        this.displayName = displayName != null ? displayName : username;
    }

    @PrePersist
    public void prePersist() {
        if (this.createdAt == null) {
            this.createdAt = OffsetDateTime.now(ZoneOffset.UTC);
        }
        if (this.displayName == null) {
            this.displayName = this.username;
        }
    }

    public static Optional<PlayerEntity> findByUsername(String username) {
        return find("username", username).firstResultOptional();
    }

    public static List<PlayerEntity> findTopRanked(int limit) {
        return findAll(Sort.descending("eloRating", "wins"))
                .page(Page.ofSize(limit))
                .list();
    }
}
