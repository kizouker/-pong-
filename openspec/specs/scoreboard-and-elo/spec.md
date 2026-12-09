# Scoreboard, Profiles & Elo Specification

## Purpose
Lagrar spelare och slutförda matchresultat på ett idempotent sätt, beräknar Elo-rating och exponerar topplista och matchhistorik enligt `shared/openapi/scoreboard-api.yaml` och `docs/SAD-Kubernetes.md`.

## User stories
- `PONG-US-005`: As the game engine, I want completed matches to be recorded reliably even if the event broker is temporarily unavailable, so that no match result is lost. (Must)
- `PONG-US-006`: As a player, I want to register or view my profile, see recent matches and check global Elo rankings, so that I can track my progress. (Must)

## Requirements

### Requirement: PONG-REQ-008 Event-driven match result recording with REST fallback and idempotency
The system SHALL publish completed match results to Kafka topic `pong.match-completed` (keyed by `matchId`), fall back to `POST /api/v1/scoreboard/matches` if Kafka is disabled or fails, and persist each `matchId` at most once while updating wins, losses and Elo ratings (K-factor = 32). (Story: `PONG-US-005`)

#### Scenario: Match result processed via Kafka
- **WHEN** a match finishes and Kafka is reachable
- **THEN** `game-engine-service` publishes the JSON payload to `pong.match-completed` and `scoreboard-service` consumes it, persists the match result, increments winner wins and loser losses, and updates both players' Elo ratings

#### Scenario: Duplicate match result delivery is idempotent
- **WHEN** a match result with an already stored `matchId` is received via Kafka or `POST /api/v1/scoreboard/matches`
- **THEN** the system returns the existing `MatchResultResponse` (with HTTP `201` on `POST /api/v1/scoreboard/matches`) without double-counting wins, losses or Elo changes

#### Scenario: Invalid winnerId rejected
- **WHEN** a client posts a match result whose `winnerId` matches neither `player1Id` nor `player2Id`
- **THEN** the system rejects the request with HTTP `400` and an `ErrorResponse`

### Requirement: PONG-REQ-009 Player profile registration and lookup
The system SHALL allow registering or upserting a player profile (`POST /api/v1/players`) with `username` (2–32 chars) and optional `playerId`/`displayName`, auto-creating guest profiles on match recording when unknown, and fetching a profile by `playerId` (`GET /api/v1/players/{playerId}`). (Story: `PONG-US-006`)

#### Scenario: Register new player
- **WHEN** a client sends `POST /api/v1/players` with `{"username": "rickard", "displayName": "Rickard"}`
- **THEN** the system returns HTTP `201` with a `PlayerProfile` including initial `wins: 0`, `losses: 0` and default Elo rating

#### Scenario: Fetch non-existent player
- **WHEN** a client sends `GET /api/v1/players/does-not-exist`
- **THEN** the system returns HTTP `404` with a structured `ErrorResponse`

### Requirement: PONG-REQ-010 Global Elo leaderboard and recent matches
The system SHALL expose global player rankings (`GET /api/v1/scoreboard/rankings?limit=N`, 1–100, default 20) with rank, wins, losses, `winRate` and `eloRating`, and recent completed matches (`GET /api/v1/scoreboard/matches?limit=N`, 1–100, default 20). (Story: `PONG-US-006`)

#### Scenario: Query top 10 rankings
- **WHEN** a client sends `GET /api/v1/scoreboard/rankings?limit=10`
- **THEN** the system returns HTTP `200` with `generatedAt` and up to 10 `PlayerRanking` entries ordered by `eloRating` descending

#### Scenario: Query recent matches
- **WHEN** a client sends `GET /api/v1/scoreboard/matches?limit=5`
- **THEN** the system returns HTTP `200` with up to 5 most recently finished `MatchResultResponse` entries
