# BasketCheck

[![CI](https://github.com/barakes/BasketCheck/actions/workflows/ci.yml/badge.svg)](https://github.com/barakes/BasketCheck/actions/workflows/ci.yml)

**Live:** [basketcheck.onrender.com](https://basketcheck.onrender.com) (in Hebrew; the free server sleeps when unused, so the first search can take up to a minute)

**Where is my shopping basket cheapest?** Compares the real prices of the supermarkets in Haifa and the Krayot,
for the products you actually buy, in the branches you actually go to.

Israel's price transparency law makes every chain publish its prices, every day, as XML files.
They are public, but nobody can read them: thousands of files, each chain in its own format.
BasketCheck reads them every night and turns them into one answer.

## Status

- [x] Nightly import (Java, inside the server as a separate run mode, started by GitHub Actions):
  - Shufersal from its own site; Rami Levy, Osher Ad, Yochananof and Salach Dabach from the shared portal
    (sign-in with a CSRF token)
  - Files read as a stream, never whole in memory: gzip, zip (even when named .gz), UTF-8 or UTF-16 whatever the header says,
    and every chain's own element names (ItemName or ItemNm, STOREID or StoreId)
  - Only the branches in the area: Haifa, Kiryat Ata, Kiryat Bialik, Kiryat Motzkin, Kiryat Yam, Tirat Carmel, Nesher,
    Ein HaMifratz,
    whether the city is written in words (in any spelling) or as its official number
  - The same barcode in two chains is one product, so they can be compared; a chain's internal codes stay its own
  - Price history kept only when a price changes (a PostgreSQL trigger), so it fits a free database
  - A chain that fails doesn't stop the others; an empty file never empties a branch
  - Promotions too, in both of the chains' formats: only what any shopper gets (no club-only prices, coupons,
    whole-basket deals or gifts), replaced every night
- [x] The API (public, read-only):
  - `GET /api/stores`: the branches in the area
  - `GET /api/products?q=חלב תנו&stores=3,7`: search by name (every word, anywhere in it) or by barcode;
    with a typo, the closest names (PostgreSQL pg_trgm, `במבה אסם` finds `במבה אוסם`).
    Each product with its cheapest and dearest price and how many branches sell it, in my branches only when given
  - `GET /api/products/{id}/prices?stores=3,7`: one product's price in each branch, cheapest first
  - `POST /api/basket`: my branches and my list, back the basket's total in each branch (complete baskets first,
    and what each branch doesn't sell), and the cheapest way when buying each product where it's cheapest.
    Promotions count: "4 for 10", also mixed ("any 4 of these"), the dearest units into the bundles as at the till,
    the better promotion when two share a product
    Nothing is saved: the list lives in the user's browser
- [x] The page (Angular 22, in Hebrew, phone first):
  - My branches: chosen from the area's branches by city, kept in the browser
  - Search as you type, each product with its price range in my branches; the list with + and − (half kilos for
    products sold by weight), kept in the browser
  - The comparison: the cheapest complete basket as a shelf price label, what each other branch costs or lacks,
    and buying in several branches when that's really cheaper
- [x] Live on Render, with the prices imported every night

## Deploy

Render: the server as a Docker web service (`backend/`), the page as a static site (`frontend/`, with a rewrite
of `/*` to `/index.html`). Neon for PostgreSQL. The server needs `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` and
`FRONTEND_ORIGIN`, set in Render only; the nightly import gets the same database details from GitHub's secrets.

## Tests

- **Server (JUnit 5 + Testcontainers):** reading every chain's format (as the real files turned out to be),
  the area's cities, file names; whole imports into a real PostgreSQL with fake chain sites;
  the API through real HTTP requests: search by words, typos and barcodes, my branches only, prices, baskets
  (totals, missing products, by the kilo, the cheapest split), bad requests, CORS.
- **Page (Vitest, 29 tests):** prices and amounts in Hebrew, my branches and my list (kept, limited, broken storage),
  the branches page, search and adding, the comparison and when it's out of date.
- **CI:** GitHub Actions runs the tests and builds the page on every push.

## Run the import on your computer

With DB_URL, DB_USERNAME and DB_PASSWORD set (never in a file in this repository):

```
cd backend
./gradlew bootRun --args='--spring.profiles.active=ingest'
```

Only some chains:

```
./gradlew bootRun --args='--spring.profiles.active=ingest --ingest.chains=shufersal,ramilevy'
```
