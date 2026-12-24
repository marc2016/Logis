# Design

## Context

The frontend is a Vite app served by nginx with a strict content security policy (`default-src 'self'`). The only icon is `public/favicon.svg`.

## Goals / Non-Goals

**Goals:**
- One source file, so that the motif can be replaced without touching code.

**Non-Goals:**
- Service worker and offline mode.
- A dark variant: the interface is light only.

## Decisions

- **D1: `public/favicon.svg` is the source.** The interface shows the same file through `Logo`, so tab, home screen and interface cannot drift apart.
- **D2: Generated icons are committed.** `npm run icons` renders them with `sharp`. Rendering during the build would add a native dependency to the image build for files that hardly ever change.
- **D3: Sizes.** `favicon.ico` (16, 32, 48) for programs without SVG support, `apple-touch-icon.png` (180), `icon-192.png` and `icon-512.png`, and `icon-maskable-512.png` for Android. The Apple and maskable icons fill the corners, because these systems apply their own mask. `icon-pushover-72.png` is for the Pushover application and is uploaded there by hand.
- **D4: `manifest.json` instead of `.webmanifest`.** nginx does not know the type of `.webmanifest` and all responses carry `nosniff`.
- **D5: `theme_color` is white**, matching the header of the light interface.

## Risks / Trade-offs

- A home screen shortcut created before this change keeps its old picture until it is created again.
- An app added to the home screen opens without the browser's address bar and may ask for a new sign-in once.
