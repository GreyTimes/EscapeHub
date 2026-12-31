# Changelog

All notable changes to EscapeHub are documented here.

The project follows Semantic Versioning.

## [Unreleased]

### Added
- Initial development setup.
- Mission sessions: the player chooses Solo or Team; Solo starts a session directly (#24).
- Basic question-and-answer puzzle: answers are checked in the backend, progress is stored per session and the final puzzle completes the mission (#37, backend).
- Mission completion & results: the final puzzle requires the evidence listed in the mission JSON, the mission is completed once, and players see a results screen (#58).
- Inventory UI & team map positions: 5-slot personal inventory bar, collectable room items and markers for every active player on the map (#50).
- Non-linear mission acceptance tests: two exploration orders, order-independent unlocks, shared team progress, stored progress, locked-room protection and failed external data, with mocked Wikidata / Open Library clients (`./gradlew acceptanceTest`) (#55).

### Changed
- UI/UX visualisation week: room objectives with progress, clickable room objects on the investigation map, styled play mode, resume, team, lobby and results screens, stacked layout on mobile, and the External Data column only when the room has an external puzzle (#72).

### Fixed
- Player and lobby member names are shown instead of user ids, and the game header shows the mission title after resuming a mission (#72).

## [0.1.0] - YYYY-MM-DD

### Added
- Initial Spring Boot project.
- Gradle build configuration.
- Initial project structure.
- GitHub Actions CI workflow.
- JUnit testing setup.

### Added
- Team Lobby creation, join, mission start (2–6 participants) and active session abandonment.
- Investigation Map display and player movement between connected rooms.
- Mission mode resolution during session initialization: explicit `soloAlternative` and `optional` support in mission JSON (`alternativePuzzles`), Solo/Team configuration resolution (`MissionResolutionService`), progression feasibility validation, per-session resolved state persistence, and backend access blocking for unavailable puzzles (#80).
