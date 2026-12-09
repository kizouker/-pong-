# Requirements Document

## Introduction
Multiplayer Vertical Gyro Pong låter två spelare spela en realtidsmatch i Pong på varsin mobiltelefon genom att luta enheten eller använda touch/knappar, utan att skapa konto eller installera en app. Detta kravdokument bryter ner de befintliga kraven från `README.md`, `Microservices.puml`, `shared/openapi/game-engine-api.yaml`, `shared/openapi/scoreboard-api.yaml` och `vision.md` i Kiro-format med testbara EARS-acceptanskriterier (Mode B).

## Glossary
- **Pong System**: Hela spelsystemet som hanterar inbjudningar, matchrum, fysiksimulering, spelarprofiler och topplista.
- **Player**: En deltagare med ett unikt spelar-ID (`playerId`), visningsnamn, antal vinster/förluster och Elo-rating.
- **Match Room**: En spelsession med ett unikt match-ID (`matchId`), två sidor (`BOTTOM` och `TOP`), status (`WAITING`, `ACTIVE`, `FINISHED`) och målpoäng (`winningScore`).
- **Arena**: Den normaliserade vertikala spelplanen (`0.0..1.0` i både X- och Y-led) där spelarna försvarar över- och underkant.
- **Player Input**: Styrkommando från en spelare (lutning, vänster/höger, stopp, direkt X-position eller livstecken).
- **Match Result**: Slutresultatet från en avslutad match med båda spelarnas poäng, vinnare, varaktighet och sluttid.

## Requirements

### Requirement 1 – Create and List Match Rooms
**User Story:** As a player or client application, I want to create and list match rooms, so that players can start or discover matches.  
**Priority:** Must · **Source:** `shared/openapi/game-engine-api.yaml`, `Microservices.puml`

#### Acceptance Criteria
1.1. WHEN a player requests a new match room with a valid player identifier THE Pong System SHALL create a match room in status `WAITING` with a unique `matchId` and a default `winningScore` of 7.  
1.2. WHERE a custom `winningScore` between 1 and 21 is provided THE Pong System SHALL configure the match room to end when a player reaches that score.  
1.3. WHEN a client requests the list of matches THE Pong System SHALL return summaries of all current match rooms held in memory (including waiting, active and finished rooms).

### Requirement 2 – Zero-Login Invite and Quick Play
**User Story:** As a mobile player, I want to join a match through a single link without logging in, so that I can start playing immediately.  
**Priority:** Must · **Source:** `README.md` (Smart Invite), `vision.md`

#### Acceptance Criteria
2.1. WHEN a player opens a match invite link containing a `matchId` THE Pong System SHALL present the playable game interface bound to that match without requiring account login.  
2.2. WHEN a player opens the quick-play link without a `matchId` THE Pong System SHALL pair the player with an available waiting match or create a new waiting match.  
2.3. IF a visiting player has no stored player identifier THEN THE Pong System SHALL generate and remember a guest identifier automatically on the client device.

### Requirement 3 – Inspect Match Status
**User Story:** As a player or client application, I want to inspect the current status of a specific match, so that I can see scores and participants.  
**Priority:** Must · **Source:** `shared/openapi/game-engine-api.yaml`

#### Acceptance Criteria
3.1. WHEN a client queries a match by an existing `matchId` THE Pong System SHALL return the match status, participating players, current scores, winning score and winner if finished.  
3.2. IF a client queries a `matchId` that does not exist THEN THE Pong System SHALL respond with a not-found error.

### Requirement 4 – Player Pairing and Automatic Match Start
**User Story:** As a player joining a match room, I want to be assigned a side and have the match start automatically when my opponent joins, so that gameplay begins without manual coordination.  
**Priority:** Must · **Source:** `Microservices.puml` (Starta match), `GameRoom.java`

#### Acceptance Criteria
4.1. WHEN the first player connects to a waiting match room THE Pong System SHALL assign that player to the `BOTTOM` side and notify them that they are waiting for an opponent.  
4.2. WHEN a second distinct player connects to the waiting match room THE Pong System SHALL assign that player to the `TOP` side, transition the match to `ACTIVE`, notify both players of match start and begin the simulation.  
4.3. IF a third distinct player attempts to join a match room that already has two players THEN THE Pong System SHALL reject the join attempt.  
4.4. IF a player attempts to join a match room in status `FINISHED` THEN THE Pong System SHALL reject the join attempt.

### Requirement 5 – Gyro, Touch and Button Paddle Control
**User Story:** As a player, I want to move my paddle smoothly by tilting my phone or using touch/buttons, so that I can control the game naturally from my own perspective.  
**Priority:** Must · **Source:** `README.md`, `PongPhysicsTuning.java`, `GameRoom.java`

#### Acceptance Criteria
5.1. WHILE a match is `ACTIVE` THE Pong System SHALL clamp both paddles horizontally inside the playable arena boundaries (`[0.12, 0.88]`).  
5.2. WHEN a player sends a tilt input strictly within the deadzone `(-0.05, +0.05)` THE Pong System SHALL set that player's paddle horizontal velocity to zero.  
5.3. WHEN a player sends a tilt input at or outside the deadzone boundary THE Pong System SHALL apply a clamped non-linear velocity curve to move the paddle smoothly.  
5.4. WHEN the `TOP` player sends directional or direct-position input THE Pong System SHALL mirror the horizontal direction so that left and right match the player's own screen orientation.  
5.5. WHEN a player sends button movement (`MOVE_LEFT`, `MOVE_RIGHT`, `STOP`) or direct position (`SET_X`) input THE Pong System SHALL update that player's paddle movement accordingly.

### Requirement 6 – Authoritative Real-Time Physics, Scoring and Game Over
**User Story:** As a player, I want fair real-time ball physics, spin on paddle hits and clear scoring, so that every match is competitive and deterministic.  
**Priority:** Must · **Source:** `Microservices.puml` (Spel pågår / Match slut), `GameRoom.java`

#### Acceptance Criteria
6.1. WHILE a match is `ACTIVE` THE Pong System SHALL update ball and paddle positions at a fixed simulation rate and broadcast the updated game state to both players.  
6.2. WHEN the ball hits the left or right arena wall THE Pong System SHALL reflect the ball's horizontal velocity back into the arena.  
6.3. WHEN the ball collides with a player's paddle THE Pong System SHALL reverse the ball's vertical direction, increase vertical speed by 5% up to the maximum speed limit, and apply horizontal spin proportional to the hit offset from the paddle center.  
6.4. WHEN the ball passes beyond the top edge (`y < 0.0`) or bottom edge (`y > 1.0`) THE Pong System SHALL increment the scoring player's score, reset the ball to the center and notify both players of the goal.  
6.5. WHEN either player's score reaches `winningScore` THE Pong System SHALL transition the match to `FINISHED`, stop the simulation, notify both players of `GAME_OVER` with the winner and emit the completed match result exactly once.

### Requirement 7 – Keep-Alive and Disconnect Handling
**User Story:** As a player, I want connection health checks and clean disconnect handling, so that a dropped opponent does not freeze my match.  
**Priority:** Must · **Source:** `GameRoom.java`

#### Acceptance Criteria
7.1. WHEN a connected player sends a keep-alive `PING` message THE Pong System SHALL reply to that player with a `PONG` message.  
7.2. IF a player disconnects while a match is `ACTIVE` THEN THE Pong System SHALL notify the remaining player of the disconnect, award the win to the remaining player, transition the match to `FINISHED` and emit the match result.  
7.3. IF the waiting player disconnects while a match is `WAITING` THEN THE Pong System SHALL close the match room without recording a match result.

### Requirement 8 – Reliable and Idempotent Match Result Recording
**User Story:** As the system operator, I want completed matches to be recorded reliably and never double-counted, so that player statistics and rankings stay accurate.  
**Priority:** Must · **Source:** `Microservices.puml`, `docs/SAD-Kubernetes.md` §3.3, `ScoreboardService.java`

#### Acceptance Criteria
8.1. WHEN a match finishes THE Pong System SHALL deliver the match result asynchronously to the scoreboard component.  
8.2. IF asynchronous result delivery is unavailable or fails THEN THE Pong System SHALL fall back to direct synchronous result submission so the match result is not lost.  
8.3. WHEN a match result is recorded for a new `matchId` THE Pong System SHALL increment the winner's wins, increment the loser's losses, recalculate both players' Elo ratings (K-factor 32) and store the match result.  
8.4. IF a match result with an already recorded `matchId` is received again THEN THE Pong System SHALL return the existing record without modifying wins, losses or Elo ratings.  
8.5. IF a submitted match result specifies a `winnerId` that matches neither `player1Id` nor `player2Id` THEN THE Pong System SHALL reject the submission with a validation error.

### Requirement 9 – Player Profile Management
**User Story:** As a player, I want to register or look up my profile, so that my name and statistics are preserved across matches.  
**Priority:** Should · **Source:** `shared/openapi/scoreboard-api.yaml`

#### Acceptance Criteria
9.1. WHEN a client submits a valid player registration with a `username` (2–32 characters) and optional `playerId`/`displayName` THE Pong System SHALL create or update the player profile and return it.  
9.2. WHEN a match result references a `playerId` that has no profile yet THE Pong System SHALL automatically create a guest player profile for that identifier.  
9.3. WHEN a client requests a player profile by an existing `playerId` THE Pong System SHALL return that player's profile including wins, losses and Elo rating.  
9.4. IF a client requests a player profile for an unknown `playerId` THEN THE Pong System SHALL return a not-found error.

### Requirement 10 – Global Elo Leaderboard and Match History
**User Story:** As a player, I want to view global Elo rankings and recent matches, so that I can compare my performance with others.  
**Priority:** Must · **Source:** `shared/openapi/scoreboard-api.yaml`

#### Acceptance Criteria
10.1. WHEN a client requests the global rankings with an optional `limit` (1–100, default 20) THE Pong System SHALL return players ordered by Elo rating descending, including rank, wins, losses and calculated win rate.  
10.2. WHEN a client requests recent completed matches with an optional `limit` (1–100, default 20) THE Pong System SHALL return the most recently finished matches up to the requested limit.

### Requirement 11 – Single Unified Entry Point
**User Story:** As a player or client integrator, I want all game pages, real-time sessions and scoreboard queries to be accessed through one single entry point, so that clients do not need to manage multiple hosts or ports.  
**Priority:** Must · **Source:** `README.md`, `api-gateway/src/main/resources/application.yml`

#### Acceptance Criteria
11.1. THE Pong System SHALL route match management, invite links, real-time gameplay connections, player profiles and scoreboard queries through a single public entry point.  
11.2. THE Pong System SHALL permit cross-origin browser requests to the public entry point so web and mobile clients can call the APIs cleanly.

### Requirement 12 – Configurable Access Protection
**User Story:** As an operator, I want the option to enable shared-secret access control at the entry point, so that I can protect APIs when running outside an open demo.  
**Priority:** Should · **Source:** `GatewayAuthFilter.java`, `application.yml`

#### Acceptance Criteria
12.1. WHERE access protection is disabled (default) THE Pong System SHALL allow unauthenticated access to invite links, gameplay sessions, match management, player profiles and scoreboard queries.  
12.2. WHERE access protection is enabled THE Pong System SHALL exempt health checks and public leaderboard reads from authentication.  
12.3. WHERE access protection is enabled IF a request to invite links, gameplay sessions, match management, player profiles or scoreboard writes does not present the configured shared secret THEN THE Pong System SHALL reject the request as unauthorized.

---

## Walking Skeleton Slice
För den minsta körbara end-to-end-versionen (enligt `vision.md`): `Requirement 1`, `Requirement 2`, `Requirement 4`, `Requirement 5`, `Requirement 6`, `Requirement 7`, `Requirement 8`, `Requirement 10`, `Requirement 11`.

## Out of Scope
- Användarkonton, lösenord och OAuth2-inloggning.
- Åskådarläge och återanslutning efter tappad anslutning mitt i match.
- Horisontell delning av aktiva matchrum mellan flera instanser.

## Open Questions
- Icke-funktionella mål (max samtidiga matcher, p95-latens, drifttid, budget) — needs input from customer/PM — see `/req-non-functional` (`docs/non-functional-requirements.md`).
- Ska inbjudningslänkar (`/j/**`) alltid undantas om valfri åtkomstkontroll (`Requirement 12`) aktiveras?

## Traceability Table

| Source | Requirement |
| --- | --- |
| `shared/openapi/game-engine-api.yaml` (`POST/GET /api/v1/matches`) | Requirement 1 |
| `README.md` (Smart Invite `/j/{matchId}`, `/j`), `vision.md` | Requirement 2 |
| `shared/openapi/game-engine-api.yaml` (`GET /api/v1/matches/{matchId}`) | Requirement 3 |
| `Microservices.puml` (Starta match), `GameRoom.java` | Requirement 4 |
| `README.md`, `PongPhysicsTuning.java`, `GameRoom.java` | Requirement 5 |
| `Microservices.puml` (Spel pågår / Match slut), `GameRoom.java` | Requirement 6 |
| `GameRoom.java` (`PING`/`PONG`, `handleDisconnect`) | Requirement 7 |
| `Microservices.puml` (`postResult`), `docs/SAD-Kubernetes.md` §3.3, `ScoreboardService.java` | Requirement 8 |
| `shared/openapi/scoreboard-api.yaml` (`/api/v1/players`) | Requirement 9 |
| `shared/openapi/scoreboard-api.yaml` (`/api/v1/scoreboard/rankings`, `/matches`) | Requirement 10 |
| `README.md`, `api-gateway/src/main/resources/application.yml` | Requirement 11 |
| `GatewayAuthFilter.java`, `application.yml` | Requirement 12 |
