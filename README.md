# Crease

A free cricket scoring app for Android, built for leagues: ball-by-ball scoring, fixtures, points tables, live followers, player stats and charts.

**[Download the latest APK](https://github.com/ihossain9652/crease/releases/latest)** · **[Follow a live match](https://ihossain9652.github.io/crease/)**

## Features
- **Scoring:** runs, wides, no-balls, byes, leg byes, every dismissal, free hits, retirements, penalty runs, revised targets, exact undo
- **Formats:** T20, T10, ODI, Tests (two innings, follow-on), tape-ball/gully rules, or custom
- **Leagues:** round-robin, home-and-away or group fixtures, points table with NRR and form, semi-finals and final, leaderboards (MVP, runs, wickets, highest scores, best bowling, sixes)
- **People:** admins invite scorers with a code, scoring can be handed over mid-match, players can claim their profile with Google sign-in
- **Following:** anyone can follow a league or match with a 6-letter code or a shared link, in the app or on the web, no account needed
- **Charts & sharing:** Manhattan, worm, run rate, wagon wheels; scorecards as image or PDF

## How it's built
Kotlin + Jetpack Compose, Firebase Auth (Google) and Firestore on the free Spark plan. Every push to `main` builds a signed APK in GitHub Actions and publishes a release; a second workflow renders screenshots of the main screens to the `screens` branch.

The scoring engine (`app/src/main/java/com/crease/app/engine`) is plain Kotlin with no Android dependencies. A match is stored as an event list and replayed, so undo is exact and live followers see the same state as the scorer.

The live web page is `docs/index.html` (GitHub Pages), reading public scores through Firestore's REST API. Security rules are in `firestore.rules`.
