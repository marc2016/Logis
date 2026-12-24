# Proposal

Issue: #53

## Why

Logis has no page that shows what it does. The README is the only description, is meant for operators and lags behind the features.

## What Changes

- A German product website in `website/`, published to GitHub Pages on every push to `main` that changes it.
- The README starts with a summary, a screenshot and a table of contents, and describes the current features and versions.

## Capabilities

### New Capabilities

- `product-website`: content, privacy and publishing of the public product website.

### Modified Capabilities

(none)

## Impact

New folder `website/`, workflow `.github/workflows/pages.yml`, `README.md`. The application is unchanged. The repository needs *Settings > Pages > Source: GitHub Actions*.
