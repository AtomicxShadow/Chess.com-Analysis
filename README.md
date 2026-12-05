# Chess.com Analysis

Android chess-game archive viewer and on-device analysis app.

## Implemented
- Native Android WebView shell with a local HTML/CSS/JavaScript interface.
- Public Chess.com profile and monthly archive loading.
- Recent six-month game list and full-archive loading.
- PGN parsing, chessboard display, and move navigation.
- Stockfish 19 UCI integration point; the APK workflow packages the official Android ARM64 release.

## Build
Push to `main` or run **Actions → Android APK → Run workflow**. The workflow downloads the pinned Chess.js browser build and official Stockfish 19 Android ARM64 archive, then builds a debug APK. Download the artifact named `ChessComAnalysis-debug-apk`.

## Roadmap / current limitations
- First APK is ARM64-only; 32-bit-only Android devices are not supported yet.
- The engine can analyze a supplied move sequence, but full per-ply evaluation and the requested move classifications are still in progress.
- Chess.com data must be public. This independent project is not affiliated with Chess.com.
- Stockfish is GPL-licensed. Keep its license and source notices with distributed builds.
