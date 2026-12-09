-- Today's promotions in each branch: "buy min_qty of these products for bundle_price together".
-- Replaced whole every night (the chains publish them whole), so there's no history here.
create table promotions (
    id                 bigserial primary key,
    store_id           bigint        not null references stores (id) on delete cascade,
    chain_promotion_id text          not null,
    description        text          not null,
    starts_at          timestamptz,
    ends_at            timestamptz   not null,
    min_qty            int           not null check (min_qty between 1 and 99),
    bundle_price       numeric(10, 2) not null check (bundle_price > 0),
    unique (store_id, chain_promotion_id)
);

-- The products in each promotion: only ones the branch sells (a promotion on anything else can't be used).
create table promotion_products (
    promotion_id bigint not null references promotions (id) on delete cascade,
    product_id   bigint not null references products (id) on delete cascade,
    primary key (promotion_id, product_id)
);

create index promotion_products_product on promotion_products (product_id);
