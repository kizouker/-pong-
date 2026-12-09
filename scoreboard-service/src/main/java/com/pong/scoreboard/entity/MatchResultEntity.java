package com.pong.scoreboard.entity;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

@Entity
@Table(name = "match_results")
public class MatchResultEntity extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "match_id", nullable = false, unique = true, length = 64)
    public String matchId;

    @Column(name = "player1_id", nullable = false, length = 64)
    public String player1Id;

    @Column(name = "player2_id", nullable = false, length = 64)
    public String player2Id;

    @Column(name = "player1_score", nullable = false)
    public int player1Score;

    @Column(name = "player2_score", nullable = false)
    public int player2Score;

    @Column(name = "winner_id", nullable = false, length = 64)
    public String winnerId;

    @Column(name = "duration_seconds")
    public Integer durationSeconds;

    @Column(name = "finished_at", nullable = false)
    public OffsetDateTime finishedAt;

    public MatchResultEntity() {
    }

    @PrePersist
    public void prePersist() {
        if (this.finishedAt == null) {
            this.finishedAt = OffsetDateTime.now(ZoneOffset.UTC);
        }
    }

    public static Optional<MatchResultEntity> findByMatchId(String matchId) {
        return find("matchId", matchId).firstResultOptional();
    }

    public static List<MatchResultEntity> findRecent(int limit) {
        return findAll(Sort.descending("finishedAt"))
                .page(Page.ofSize(limit))
                .list();
    }
}
