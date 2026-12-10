"""Selects the Olist reviews for the classification evaluation.

Usage: python select-reviews.py REVIEWS_CSV OUTPUT_CSV

Draws 40 reviews with score 1-2 and a comment from the subset, with a fixed seed, stratified by
keyword hints so that every category and a few legal threats appear. The hints only choose the
sample; the labels in the output are written by hand afterwards.
"""
import csv
import random
import re
import sys

SEED = 2026
QUOTA = {"legal": 6, "DELIVERY": 8, "DAMAGED": 8, "WRONG_ITEM": 8, "REFUND": 6, "unclear": 4}

# "processo" alone also means order processing ("processo de entrega"), so only legal phrasings count
LEGAL = (r"procon|advogad|justi[cç]a|processar\b|com (um )?processo|juizado|a[cç][aã]o judicial"
         r"|pequenas causas|c[oó]digo de defesa")
HINTS = {
    "DELIVERY": r"n[aã]o (recebi|chegou|foi entregue)|atras|prazo|entreg",
    "DAMAGED": r"quebrad|danificad|defeito|n[aã]o funciona|avariad|amassad|rachad",
    "WRONG_ITEM": r"errad|diferente|faltou|faltando|incomplet|veio outro",
    "REFUND": r"reembols|devolu|estorn|cancel|dinheiro de volta",
}


def hint(message):
    if re.search(LEGAL, message, re.I):
        return "legal"
    hits = [name for name, pattern in HINTS.items() if re.search(pattern, message, re.I)]
    if len(hits) == 1:
        return hits[0]
    return "unclear" if not hits else None  # reviews matching several hints are left out of the draw


def main(source, target):
    with open(source, newline="", encoding="utf-8") as f:
        reviews = [r for r in csv.DictReader(f)
                   if r["review_score"] in ("1", "2") and r["review_comment_message"].strip()]
    groups = {}
    for review in sorted(reviews, key=lambda r: r["review_id"]):
        group = hint(review["review_comment_message"])
        if group:
            groups.setdefault(group, []).append(review)

    rng = random.Random(SEED)
    with open(target, "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f, lineterminator="\n")
        writer.writerow(["review_id", "category", "legal_threat", "also_ok", "comment_en"])
        for group, size in QUOTA.items():
            for review in rng.sample(groups[group], size):
                writer.writerow([review["review_id"], "", "", "", ""])


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
