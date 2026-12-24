# Proposal

Issue: #51

## Why

Logis uses a stock landmark symbol as favicon and in the interface. On a phone's home screen it has no icon at all, only a letter or a screenshot.

## What Changes

- Logis gets its own icon: a dark tile with a small grid whose last field is a house.
- The browser tab, the home screen of phones and an installed app show it.
- The sign-in page, the password link page and the sidebar show it in place of the landmark symbol.
- An icon file for the Pushover application is included; the admin uploads it at Pushover by hand.
- Logis can be installed as an app from the browser and then opens in its own window. There is no offline mode.

## Capabilities

### New Capabilities

### Modified Capabilities
- `app-shell`: own icon in the browser, on the home screen and in the interface.

## Impact

- Frontend: `public/favicon.svg` and the icons generated from it, `public/manifest.json`, `index.html`, `Logo` component, `npm run icons`.
- New development dependency `sharp`, used only by `npm run icons`.
- No change to backend, database or nginx.
