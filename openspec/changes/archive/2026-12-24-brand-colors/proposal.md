# Proposal

Issue: #51

## Why

The interface is black and gray and has nothing in common with the new app icon. A little of the icon's colors ties them together without changing the plain look.

## What Changes

- The dark blue of the icon replaces black as the primary color: buttons, the active navigation entry, calendar bars and the „zu prüfen“ marker.
- The green of the icon marks what is done: bookings „Abgerechnet“ and invoices „bestätigt“.
- Layout, fonts, gray tones, warnings and chart colors stay as they are.

## Capabilities

### New Capabilities

### Modified Capabilities
- `app-shell`: restrained use of the icon's colors.

## Impact

- Frontend only: theme variables in `index.css`, badge variant `success`, status badges of bookings and invoices, active entry in the sidebar.
