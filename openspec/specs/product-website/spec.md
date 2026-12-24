# product-website Specification

## Purpose

The public product website shows people who do not know Logis what it does and how to install it.

## Requirements

### Requirement: Public product page
The repository SHALL contain a German product page that describes the vacation rental, the long-term rental, the finances, the sharing model and the installation of Logis, and links to the source code and the setup instructions. It MUST be readable on phones and desktops without scrolling the page sideways.

#### Scenario: Visit on a phone
- **WHEN** a visitor opens the page on a screen 320 pixels wide
- **THEN** all sections are readable and the page does not scroll sideways

### Requirement: No real data and no third parties
Images and videos on the page MUST show invented data only. The page MUST NOT set cookies and MUST NOT load anything from other hosts.

#### Scenario: Loading the page
- **WHEN** a visitor opens the page
- **THEN** every request goes to the host of the page itself

### Requirement: Publishing
A push to `main` that changes the website SHALL publish it to GitHub Pages. Pull requests MUST NOT publish it.

#### Scenario: Merged change
- **WHEN** a change to `website/` is merged into `main`
- **THEN** the published page shows it after the workflow has finished
