-- One row per complaint: the request, the classification and the decision.
-- Classification and decision columns stay empty while the ticket is NEW.
create table tickets (
    id             bigint generated always as identity primary key,
    order_id       varchar(32) not null,
    message        text        not null,
    status         varchar(16) not null,
    category       varchar(16),
    urgency        varchar(8),
    legal_threat   boolean,
    language       varchar(2),
    summary        text,
    route          varchar(16),
    priority       varchar(8),
    justification  text,
    reply          text,
    created_at     timestamptz not null
);

-- Earlier complaints are counted by joining tickets to Olist orders of the same customer
create index tickets_order_id_idx on tickets (order_id);
