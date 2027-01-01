# The Studio ME CHI NE — public handbook interface prototype

This is the first static interface construction for the public visual-art-history handbook.

## Current scope
- One responsive page with a fixed top identity/navigation bar and fixed bottom notice bar.
- Three independent presentation controls: AV navigates to the interactive studio; Reading navigates to the handbook title page and reader; AI controls the visibility of the MeChi avatar and preview panel.
- Three editorial edition selectors.
- BCE/CE timeline control and period shortcuts.
- Original schematic SVG world map with explicitly illustrative historical extents.
- Region-dependent subject selector.
- Procedural CSS collage/composition board.
- Sample handbook title page and four short sample chapters.
- Local JSON resource index; external links open in new tabs.
- Studio Commons and privacy placeholders.

## Deliberate limitations
- The historical map is schematic. Highlighted shapes are illustrative extent sketches, not authoritative borders or a geospatial dataset.
- The visual board is original interface artwork. It does not yet display third-party artworks.
- Resource entries are a starting list. Access, advertising, licence and item-level reuse terms must be rechecked before integration or reproduction.
- MeChi is represented by an original inline SVG portrait. No AI provider, inference runtime, voice model or remote AI endpoint is connected. The preview panel states this.
- No accounts, forum, buyer records, analytics, advertising network, payment processing or external media embeds are included.
- Browser speech synthesis and third-party media integration are not connected.
- No claim of legal compliance, privacy guarantees, accessibility conformance or production readiness is made.

## Run locally
Open index.html through a local static HTTP server so the resource JSON can load. From this directory, run: python3 -m http.server 8000. Then open http://localhost:8000. No package installation or build step is required.

## Deployment
The files are static and can be served by a static host. Deployment, GitHub Pages configuration, custom domains and publication are not part of this prototype commit and require separate review and approval.
