# Olist data subset

*Brazilian E-Commerce Public Dataset by Olist*, published by Olist on Kaggle
(https://www.kaggle.com/datasets/olistbr/brazilian-ecommerce) under the
[CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/) licence.
This subset is redistributed under the same licence, for non-commercial educational use.

The five files keep the original names, columns and values; only rows were removed:

- orders purchased from 2018-02-15 to 2018-04-14,
- without canceled and unavailable orders, orders that never got a delivery date, and orders without a payment,
- with the customers, items, payments and reviews of the remaining orders.

| File | Rows |
|---|---|
| `olist_orders_dataset.csv` | 13,538 |
| `olist_customers_dataset.csv` | 13,538 |
| `olist_order_items_dataset.csv` | 15,524 |
| `olist_order_payments_dataset.csv` | 14,022 |
| `olist_order_reviews_dataset.csv` | 13,522 |

The subset was built on 2026-12-08 with [`docs/olist-subset.py`](../../../../docs/olist-subset.py)
and is loaded by the Flyway migration `com.complainttriage.order.V2__LoadOlist`.
