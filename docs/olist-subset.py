"""Builds the Olist subset in src/main/resources/olist/ from the full Kaggle dataset.

Usage: python olist-subset.py FULL_DATASET_DIR OUTPUT_DIR

Keeps orders purchased from 2018-02-15 to 2018-04-14 that have a delivery date and a payment
(so canceled, unavailable and never delivered orders are left out), with their customers,
items, payments and reviews. Columns and values are unchanged; only rows are filtered.
"""
import csv
import os
import sys

FROM, TO = "2018-02-15", "2018-04-15"  # purchase date range, end exclusive


def rows(directory, name):
    with open(f"{directory}/olist_{name}_dataset.csv", newline="", encoding="utf-8") as f:
        reader = csv.reader(f)
        header = next(reader)
        return header, list(reader)


def main(source, target):
    _, payments = rows(source, "order_payments")
    paid = {row[0] for row in payments}

    header, orders = rows(source, "orders")
    col = {name: i for i, name in enumerate(header)}
    kept = [o for o in orders
            if FROM <= o[col["order_purchase_timestamp"]] < TO
            and o[col["order_status"]] not in ("canceled", "unavailable")
            and o[col["order_delivered_customer_date"]]
            and o[col["order_id"]] in paid]
    order_ids = {o[col["order_id"]] for o in kept}
    customer_ids = {o[col["customer_id"]] for o in kept}

    os.makedirs(target, exist_ok=True)
    for name, key, ids in [("orders", "order_id", order_ids),
                           ("customers", "customer_id", customer_ids),
                           ("order_items", "order_id", order_ids),
                           ("order_payments", "order_id", order_ids),
                           ("order_reviews", "order_id", order_ids)]:
        header, data = rows(source, name)
        i = header.index(key)
        with open(f"{target}/olist_{name}_dataset.csv", "w", newline="", encoding="utf-8") as f:
            writer = csv.writer(f, lineterminator="\n")
            writer.writerow(header)
            writer.writerows(row for row in data if row[i] in ids)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
