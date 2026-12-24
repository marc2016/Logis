# Design

## Context

The repository is public and GitHub Pages is enabled. The website describes the application to people who do not know it; the README stays the manual for operators.

## Goals / Non-Goals

**Goals:** one page that works without a build step, on desktop and phone, in the colors of the app icon.

**Non-Goals:** a hosted demo, an English version, a copy of the manual.

## Decisions

- **Plain HTML and CSS.** One page needs no generator, and nothing has to be updated. A generator can follow once there are several pages.
- **Own workflow with the Pages actions** instead of publishing a branch folder, because GitHub only offers the root or `docs/` there.
- **Everything is self-hosted**, including the font, so that visitors' browsers contact no third party.
- **The explainer video is in the repository** in 720p (15 MB). It costs every clone those 15 MB; new versions should therefore be rare. The original stays outside the repository.
- **Screenshots come from the development data**, which is invented.

## Risks

- Screenshots and texts age with the app. The README names how to renew the screenshots.
