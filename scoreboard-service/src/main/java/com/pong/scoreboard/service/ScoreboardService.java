package com.pong.scoreboard.service;

import com.pong.scoreboard.entity.MatchResultEntity;
import com.pong.scoreboard.entity.PlayerEntity;
import com.pong.scoreboard.model.CreatePlayerRequest;
import com.pong.scoreboard.model.LeaderboardResponse;
import com.pong.scoreboard.model.MatchResultRequest;
import com.pong.scoreboard.model.MatchResultResponse;
import com.pong.scoreboard.model.PlayerProfile;
import com.pong.scoreboard.model.PlayerRanking;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class ScoreboardService {

    private static final int ELO_K_FACTOR = 32;

    @Transactional
    public PlayerProfile registerPlayer(CreatePlayerRequest request) {
        String playerId = (request.getPlayerId() != null && !request.getPlayerId().isBlank())
                ? request.getPlayerId()
                : UUID.randomUUID().toString();

        PlayerEntity entity = PlayerEntity.<PlayerEntity>findByIdOptional(playerId)
                .or(() -> PlayerEntity.findByUsername(request.getUsername()))
                .orElseGet(() -> new PlayerEntity(playerId, request.getUsername(), request.getDisplayName()));

        entity.username = request.getUsername();
        if (request.getDisplayName() != null && !request.getDisplayName().isBlank()) {
            entity.displayName = request.getDisplayName();
        }
        entity.persist();
        return toPlayerProfile(entity);
    }

    public PlayerProfile getPlayerProfile(String playerId) {
        PlayerEntity entity = PlayerEntity.<PlayerEntity>findByIdOptional(playerId)
                .orElseThrow(() -> new PlayerNotFoundException(playerId));
        return toPlayerProfile(entity);
    }

    public LeaderboardResponse getRankings(int limit) {
        int boundedLimit = Math.max(1, Math.min(limit, 100));
        List<PlayerEntity> players = PlayerEntity.findTopRanked(boundedLimit);

        List<PlayerRanking> rankings = new ArrayList<>(players.size());
        for (int i = 0; i < players.size(); i++) {
            PlayerEntity p = players.get(i);
            int totalGames = p.wins + p.losses;
            double winRate = totalGames == 0 ? 0.0 : (double) p.wins / totalGames;

            PlayerRanking ranking = new PlayerRanking()
                    .rank(i + 1)
                    .playerId(p.playerId)
                    .username(p.username)
                    .displayName(p.displayName)
                    .wins(p.wins)
                    .losses(p.losses)
                    .winRate(Math.round(winRate * 10000.0) / 10000.0)
                    .eloRating(p.eloRating);
            rankings.add(ranking);
        }

        return new LeaderboardResponse()
                .generatedAt(OffsetDateTime.now(ZoneOffset.UTC))
                .rankings(rankings);
    }

    public List<MatchResultResponse> getRecentMatches(int limit) {
        int boundedLimit = Math.max(1, Math.min(limit, 100));
        return MatchResultEntity.findRecent(boundedLimit)
                .stream()
                .map(this::toMatchResultResponse)
                .toList();
    }

    @Transactional
    public MatchResultResponse recordMatchResult(MatchResultRequest request) {
        var existing = MatchResultEntity.findByMatchId(request.getMatchId());
        if (existing.isPresent()) {
            return toMatchResultResponse(existing.get());
        }

        if (!request.getWinnerId().equals(request.getPlayer1Id())
                && !request.getWinnerId().equals(request.getPlayer2Id())) {
            throw new IllegalArgumentException("winnerId must match either player1Id or player2Id");
        }

        PlayerEntity player1 = getOrCreatePlayer(request.getPlayer1Id());
        PlayerEntity player2 = getOrCreatePlayer(request.getPlayer2Id());

        boolean p1Won = request.getWinnerId().equals(player1.playerId);
        if (p1Won) {
            player1.wins += 1;
            player2.losses += 1;
        } else {
            player2.wins += 1;
            player1.losses += 1;
        }

        updateElo(player1, player2, p1Won);
        player1.persist();
        player2.persist();

        MatchResultEntity match = new MatchResultEntity();
        match.matchId = request.getMatchId();
        match.player1Id = request.getPlayer1Id();
        match.player2Id = request.getPlayer2Id();
        match.player1Score = request.getPlayer1Score();
        match.player2Score = request.getPlayer2Score();
        match.winnerId = request.getWinnerId();
        match.durationSeconds = request.getDurationSeconds();
        match.finishedAt = request.getFinishedAt() != null
                ? request.getFinishedAt()
                : OffsetDateTime.now(ZoneOffset.UTC);
        match.persist();

        return toMatchResultResponse(match);
    }

    private PlayerEntity getOrCreatePlayer(String playerId) {
        return PlayerEntity.<PlayerEntity>findByIdOptional(playerId)
                .orElseGet(() -> {
                    PlayerEntity guest = new PlayerEntity(playerId, playerId, playerId);
                    guest.persist();
                    return guest;
                });
    }

    private void updateElo(PlayerEntity p1, PlayerEntity p2, boolean p1Won) {
        double expectedP1 = 1.0 / (1.0 + Math.pow(10.0, (p2.eloRating - p1.eloRating) / 400.0));
        double expectedP2 = 1.0 - expectedP1;
        double actualP1 = p1Won ? 1.0 : 0.0;
        double actualP2 = p1Won ? 0.0 : 1.0;

        p1.eloRating = (int) Math.round(p1.eloRating + ELO_K_FACTOR * (actualP1 - expectedP1));
        p2.eloRating = (int) Math.round(p2.eloRating + ELO_K_FACTOR * (actualP2 - expectedP2));
    }

    private PlayerProfile toPlayerProfile(PlayerEntity entity) {
        return new PlayerProfile()
                .playerId(entity.playerId)
                .username(entity.username)
                .displayName(entity.displayName)
                .wins(entity.wins)
                .losses(entity.losses)
                .eloRating(entity.eloRating)
                .createdAt(entity.createdAt);
    }

    private MatchResultResponse toMatchResultResponse(MatchResultEntity entity) {
        return new MatchResultResponse()
                .id(entity.id)
                .matchId(entity.matchId)
                .player1Id(entity.player1Id)
                .player2Id(entity.player2Id)
                .player1Score(entity.player1Score)
                .player2Score(entity.player2Score)
                .winnerId(entity.winnerId)
                .durationSeconds(entity.durationSeconds)
                .finishedAt(entity.finishedAt);
    }
}
