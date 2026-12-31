# Benchmarks

These are recorded cross-engine comparisons against DuckDB, not a CI gate.
Wins and losses are both listed. Ratios are Scarlet time divided by DuckDB
time, so lower is better for Scarlet.

## Cluster results {#results}

Measured on the cluster on 2026-12-30, current main `0ae269f47`, cluster run
`a-dec-main`, exit 0, two passes. These are warm results: a fresh process is
much slower than a warm one, so do not read these numbers as cold-start
performance.

| Workload | Scarlet time relative to DuckDB |
| --- | ---: |
| TPC-H SF1 | 1.05–1.06× |
| ClickBench, 1 million rows | 0.94–0.99× |

The averages do not mean every query is under 2×. Where Scarlet is slower
on individual queries, from the same run:

| Query | Ratio, two passes |
| --- | --- |
| ClickBench Q05 | 2.31, 1.85 |
| ClickBench Q21 | 1.84, 1.82 |
| ClickBench Q25 | 1.81, 1.87 |
| ClickBench Q27 | 1.87, 1.63 |
| ClickBench Q17 | 1.62, 1.57 |
| TPC-H Q2, Q1, Q3 | 1.5–1.6 |

## Reading the numbers {#reading}

Each ratio is Scarlet time divided by DuckDB time for the same workload,
so a ratio below 1 means Scarlet was faster and above 1 means DuckDB was
faster. The ClickBench queries above list both passes separately; the
workload rows give the range across the run. No absolute times, hardware
details, or per-query results beyond these ratios are recorded here.

The full benchmark protocol is in `docs/CROSS-ENGINE.md` in the repository.
