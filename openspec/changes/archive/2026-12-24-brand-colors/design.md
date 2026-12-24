# Design

## Context

All components take their colors from the theme variables in `frontend/src/index.css`.

## Goals / Non-Goals

**Goals:**
- Change colors in one place, without touching layout.

**Non-Goals:**
- New chart colors: the series colors were chosen for color vision deficiency and stay.

## Decisions

- **D1: `--primary` is `#1f3b57`.** Everything that was black through `primary` follows.
- **D2: The active navigation entry uses a light tint of the primary color** with text in the primary color. A filled entry would dominate the plain sidebar.
- **D3: `--success` is `#5fb3a1` and only used as a light tint** behind dark green text, because the green itself is too light for text on white.

## Risks / Trade-offs

- Green could spread to every status. It is limited to the two final states above.
