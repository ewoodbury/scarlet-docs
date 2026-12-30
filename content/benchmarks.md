# Benchmarks

These are recorded cross-engine comparisons against DuckDB 2.0.0, not a CI gate. Wins and losses are both listed.

## Cross-engine results {#results}

| Query | Rows | DuckDB 2.0.0 | Scarlet | Ratio |
| --- | ---: | ---: | ---: | ---: |
| filter + count | 1e6 | 0.935 ms | 0.730 ms | 1.28× faster |
| filter + sort | 1e6 | 70.981 ms | 7.122 ms | 9.97× faster |
| filter + distinct | 1e6 | 1.293 ms | 5.396 ms | 4.17× slower |
| filter + count | 1e7 | 7.007 ms | 6.219 ms | 1.13× faster |
| filter + join | 1e7 | 35.801 ms | 6.101 ms | 5.87× faster |
| filter + sort | 1e7 | 687.435 ms | 70.678 ms | 9.73× faster |
| filter + distinct | 1e7 | 9.731 ms | 62.245 ms | 6.40× slower |
| filter + topn | 1e7 | 9.599 ms | 48.938 ms | 5.10× slower |

Recorded 2026-11-17 on `sjc-gpu-01`, commit `22e90dc`, OpenJDK 21.0.13, 4 threads, spill on at a 64 MiB budget. DuckDB 2.0.0 in memory, five processes per size; Scarlet one query per JVM. Full protocol: [docs/CROSS-ENGINE.md](https://github.com/ewoodbury/scarlet/blob/main/docs/CROSS-ENGINE.md).

## Reading the numbers {#reading}

Times are milliseconds; lower is better. The ratio compares the two medians from one pinned run, and nothing is averaged across runs. Each row is one query on one input size.

The full twelve-query board, checksums, allocation columns, and protocol are in `docs/CROSS-ENGINE.md` in the repository.
