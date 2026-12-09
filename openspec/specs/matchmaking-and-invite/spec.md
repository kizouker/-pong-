# Matchmaking & Zero-Login Invite Specification

## Purpose
Låter spelare skapa, hitta och gå med i en Pong-match via REST-API eller en enkel mobil-inbjudningslänk utan inloggning. Bygger på `Microservices.puml`, `README.md` och `shared/openapi/game-engine-api.yaml`.

## User stories
- `PONG-US-001`: As a player or client app, I want to create and list Pong matches via API, so that two players can be paired into a match room. (Must)
- `PONG-US-002`: As a mobile player, I want to open a single invite link without logging in, so that I can start playing immediately on my phone. (Must)

## Requirements

### Requirement: PONG-REQ-001 Create and list match rooms
The system SHALL allow creating a new match room with a `playerId` and a configurable `winningScore` (1–21, default 7) and listing all match rooms currently held in memory (including `WAITING`, `ACTIVE` and `FINISHED`). Note that REST `MatchSummary` exposes scores as `leftScore`/`rightScore` (corresponding to `bottomScore`/`topScore` in WebSocket `GameStateMessage`). (Story: `PONG-US-001`)

#### Scenario: Create a match with default winning score
- **WHEN** a client sends `POST /api/v1/matches` with `{"playerId": "guest-1"}`
- **THEN** the system returns HTTP `201` with a `MatchSummary` containing a unique `matchId`, `status: "WAITING"`, `player1Id: null` (populated when the first player connects over WebSocket), `winningScore: 7`, `leftScore: 0`, `rightScore: 0` and `websocketPath: "/ws/game/{matchId}"`

#### Scenario: List current match rooms
- **WHEN** a client sends `GET /api/v1/matches`
- **THEN** the system returns HTTP `200` with a JSON array of `MatchSummary` objects for all rooms currently in memory (including `WAITING`, `ACTIVE` and `FINISHED`)

### Requirement: PONG-REQ-002 Zero-login smart invite and quick play
The system SHALL serve the mobile gyro PWA page directly at `/j/{matchId}`, `/play/{matchId}`, `/j` and `/play` without requiring user login, generating a guest identifier in the browser when none exists. (Story: `PONG-US-002`)

#### Scenario: Join specific match via friend invite link
- **WHEN** Player 2 opens `https://<host>/j/{matchId}` on a mobile browser
- **THEN** the system serves `play.html` bound to `{matchId}` and prompts to enable gyroscope/play without a login screen

#### Scenario: Quick play auto-matchmaking
- **WHEN** a player opens `https://<host>/j` without a `matchId`
- **THEN** the system serves `play.html` and pairs the player with a waiting match or creates a new waiting match

### Requirement: PONG-REQ-003 Inspect match status
The system SHALL return the current status, players, scores (`leftScore`/`rightScore` in REST `MatchSummary`, mapped from `bottomScore`/`topScore` in WebSocket `GameStateMessage`) and winner of a specific match room by `matchId`. (Story: `PONG-US-001`)

#### Scenario: Fetch existing match
- **WHEN** a client sends `GET /api/v1/matches/{matchId}` for an existing room
- **THEN** the system returns HTTP `200` with the current `MatchSummary`

#### Scenario: Fetch unknown match
- **WHEN** a client sends `GET /api/v1/matches/unknown-id`
- **THEN** the system returns HTTP `404`
