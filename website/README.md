# Purrdo website

A plain static site (no build step) served by a Cloudflare Worker with static assets.
Everything the site serves is in `public/`.

## Deploy with Cloudflare Workers Builds (every push to main)

1. Cloudflare dashboard > Workers & Pages > Create > Import a repository.
2. Pick `thangkieu/tick-android` (the GitHub app needs access to it).
3. Settings:
   - Project name: `purrdo-site` (must match `name` in `wrangler.jsonc`)
   - Root directory: `website`
   - Build command: leave empty
   - Deploy command: `npx wrangler deploy`
4. The address `purrdo.purrspective.uk` is set in `wrangler.jsonc` (`routes`, `custom_domain: true`),
   so the deploy adds it to the Worker with its DNS record and certificate. If the deploy says the
   name already has a DNS record, delete that record in the purrspective.uk DNS page and deploy again.

## Deploy from a computer

```
cd website
npm install
npx wrangler login
npm run deploy
```

`npm run dev` serves it locally.

## Swapping in real screenshots

The phones show live HTML copies of the app design for now. To use a real screenshot,
put the image in `public/assets/` (portrait, about 1080x2340) and replace the
`<div class="app">…</div>` inside that phone's `<div class="screen">` with
`<img src="assets/your-shot.webp" alt="…">`. The CSS already sizes `.screen > img`.

Pushes that only change `website/` don't run the Android build.
