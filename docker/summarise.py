"""Writes the Allure report's totals as a Markdown table, for the GitHub job summary."""

import json
import sys

with open(sys.argv[1], encoding="utf-8") as file:
    stats = json.load(file)["stats"]

columns = ["passed", "failed", "broken", "skipped", "total"]
print("| " + " | ".join(name.capitalize() for name in columns) + " |")
print("|" + " --- |" * len(columns))
print("| " + " | ".join(str(stats[name]) for name in columns) + " |")
