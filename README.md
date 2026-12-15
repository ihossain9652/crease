# Crease

A cricket scoring app for Android: ball-by-ball scoring for league matches, with player career stats, charts and shareable scorecards.

- **Formats:** T20, T10, ODI, Tests (two innings, follow-on), tape-ball/gully rules, or custom
- **Scoring:** runs, wides, no-balls, byes, leg byes, every dismissal type, free hits, retirements, penalty runs, revised targets, undo
- **Records:** batting, bowling and fielding careers built from every match
- **Charts:** Manhattan, worm, run rate and wagon wheels
- **Sharing:** scorecard as an image or PDF

Built with Kotlin + Jetpack Compose. Every push to `main` builds a signed APK in GitHub Actions and publishes it as a release.

The scoring engine (`app/src/main/java/com/crease/app/engine`) is plain Kotlin with no Android dependencies. Matches are stored as an event list and replayed, so undo is exact.
