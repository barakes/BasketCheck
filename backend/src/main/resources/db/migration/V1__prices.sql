-- Fuzzy product-name search ("חלב תנו" finds "חלב תנובה 3%").
create extension if not exists pg_trgm;

-- The supermarket chains we read. The id is the name used in code and in links.
create table chains (
    id   text primary key,
    name text not null
);

insert into chains (id, name) values
    ('shufersal',  'שופרסל'),
    ('ramilevy',   'רמי לוי'),
    ('osherad',    'אושר עד'),
    ('yochananof', 'יוחננוף');

-- Only the branches in the area we cover (see Region in the code).
create table stores (
    id         bigserial primary key,
    chain_id   text not null references chains (id),
    store_code int  not null,            -- the branch number in the chain's own files
    name       text not null,
    address    text,
    city       text not null,            -- our spelling, e.g. 'קריית ים', whatever the file wrote
    unique (chain_id, store_code)
);

-- One row per product. code is the barcode when the chain gave a real one, so the same
-- product from two chains is one row and can be compared. A chain's internal code (e.g. vegetables by weight)
-- becomes '<chain>:<code>', since another chain's same number means a different thing.
create table products (
    id           bigserial primary key,
    code         text    not null unique,
    is_barcode   boolean not null,
    name         text    not null,
    manufacturer text,
    quantity     numeric(12, 3),         -- e.g. 1.5 ...
    unit         text,                   -- ... 'ליטר'
    is_weighted  boolean not null default false
);

create index products_name_trgm on products using gin (name gin_trgm_ops);

-- Today's price of each product in each branch.
create table prices (
    store_id   bigint        not null references stores (id) on delete cascade,
    product_id bigint        not null references products (id) on delete cascade,
    price      numeric(10, 2) not null,
    seen_at    timestamptz   not null,   -- last import that still had it; older rows are gone from the shelf
    primary key (store_id, product_id)
);

create index prices_product on prices (product_id);

-- History, only when a price really changes, so it stays small enough for the free database.
create table price_changes (
    store_id   bigint        not null references stores (id) on delete cascade,
    product_id bigint        not null references products (id) on delete cascade,
    price      numeric(10, 2) not null,
    changed_at timestamptz   not null default now()
);

create index price_changes_product on price_changes (product_id, store_id, changed_at);

create function remember_price_change() returns trigger
language plpgsql as $$
begin
    if tg_op = 'INSERT' or old.price <> new.price then
        insert into price_changes (store_id, product_id, price) values (new.store_id, new.product_id, new.price);
    end if;
    return new;
end;
$$;

create trigger prices_history
    after insert or update of price on prices
    for each row execute function remember_price_change();
