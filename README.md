# BasketCheck

[![CI](https://github.com/barakes/BasketCheck/actions/workflows/ci.yml/badge.svg)](https://github.com/barakes/BasketCheck/actions/workflows/ci.yml)

**Where is my shopping basket cheapest?** Compares the real prices of the supermarkets in Haifa and the Krayot,
for the products you actually buy, in the branches you actually go to.

Israel's price transparency law makes every chain publish its prices, every day, as XML files.
They are public, but nobody can read them: thousands of files, each chain in its own format.
BasketCheck reads them every night and turns them into one answer.

## Status

- [x] Nightly import (Java, inside the server as a separate run mode, started by GitHub Actions):
  - Shufersal from its own site; Rami Levy, Osher Ad and Yochananof from the shared portal (sign-in with a CSRF token)
  - Files read as a stream, never whole in memory: gzip, zip (even when named .gz), UTF-8 or UTF-16 whatever the header says,
    and every chain's own element names (ItemName or ItemNm, STOREID or StoreId)
  - Only the branches in the area: Haifa, Kiryat Ata, Kiryat Bialik, Kiryat Motzkin, Kiryat Yam, Tirat Carmel, Nesher,
    whether the city is written in words (in any spelling) or as its official number
  - The same barcode in two chains is one product, so they can be compared; a chain's internal codes stay its own
  - Price history kept only when a price changes (a PostgreSQL trigger), so it fits a free database
  - A chain that fails doesn't stop the others; an empty file never empties a branch
- [ ] Product search (PostgreSQL pg_trgm, for names like "חלב תנו")
- [ ] My branches and my basket: the total in each branch
- [ ] The page (Angular)

## Tests

- **Server (JUnit 5 + Testcontainers):** reading every chain's format, the area's cities, file names;
  whole imports into a real PostgreSQL with fake chain sites.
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
