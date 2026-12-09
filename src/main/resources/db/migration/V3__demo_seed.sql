-- DEMONSTRATION DATA, not real complaints.
-- Two earlier tickets of one customer, so that the demo case "third time the same" reaches the
-- repeated-complaint rule (97% of Olist customers bought only once). Reset with: docker compose down -v
insert into tickets (order_id, message, status, category, urgency, legal_threat, language, summary,
                     route, priority, justification, reply, created_at)
values ('000e63d38ae8c00bbcb5a30573b99628', '[DEMO] The product stopped working after two days.', 'TRIAGED',
        'DAMAGED', 'NORMAL', false, 'EN', 'The product stopped working after two days.',
        'AGENT', 'NORMAL', 'Demonstration data (V3 demo seed), not a real complaint.', null,
        '2018-03-20 10:00:00+00'),
       ('000e63d38ae8c00bbcb5a30573b99628', '[DEMO] Still broken and nobody answered me.', 'TRIAGED',
        'DAMAGED', 'HIGH', false, 'EN', 'The product is still broken and the customer got no answer.',
        'AGENT', 'HIGH', 'Demonstration data (V3 demo seed), not a real complaint.', null,
        '2018-03-27 10:00:00+00');
