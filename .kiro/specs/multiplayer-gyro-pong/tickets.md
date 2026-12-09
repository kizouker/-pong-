# Kiro Tickets — Multiplayer Vertical Gyro Pong

En ticket per Kiro-krav (eller tätt kopplad grupp), med spårbarhet till EARS-acceptanskriterier.

| Ticket | Title | Requirements | Priority | Depends on |
| --- | --- | --- | --- | --- |
| `KIRO-01` | Enhetlig ingångspunkt & CORS | `11.1`, `11.2` | Must | — |
| `KIRO-02` | Valfri åtkomstkontroll med delad hemlighet | `12.1`, `12.2` | Should | `KIRO-01` |
| `KIRO-03` | Skapa, lista och inspektera matchrum | `1.1–1.3`, `3.1–3.2` | Must | `KIRO-01` |
| `KIRO-04` | Zero-login inbjudningslänk & snabbspel | `2.1–2.3` | Must | `KIRO-03` |
| `KIRO-05` | Spelarparkoppling & automatisk matchstart | `4.1–4.4` | Must | `KIRO-03` |
| `KIRO-06` | Gyro-, touch- och knappstyrning av paddel | `5.1–5.5` | Must | `KIRO-05` |
| `KIRO-07` | Auktoritativ fysik, spinn, poäng & matchslut | `6.1–6.5` | Must | `KIRO-06` |
| `KIRO-08` | Livstecken (`PING`/`PONG`) & frånkoppling | `7.1–7.3` | Must | `KIRO-05` |
| `KIRO-09` | Tillförlitlig & idempotent matchlagring med Elo | `8.1–8.5` | Must | `KIRO-07` |
| `KIRO-10` | Spelarprofiler & automatisk gästprofil | `9.1–9.4` | Should | `KIRO-01` |
| `KIRO-11` | Global Elo-topplista & matchhistorik | `10.1`, `10.2` | Must | `KIRO-09`, `KIRO-10` |

## Acceptance Mapping
- Varje ticket verifieras direkt mot respektive numrerade EARS-kriterier i `.kiro/specs/multiplayer-gyro-pong/requirements.md`.
- Spårbarhet till OpenSpec: `KIRO-01`..`KIRO-11` motsvarar 1-till-1 `PONG-T-01`..`PONG-T-11` i `openspec/tickets.md`.
