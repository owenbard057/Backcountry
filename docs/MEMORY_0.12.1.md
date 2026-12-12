# 0.12.1: memory and GC stutter fix

Owen saw about 20 GB of RAM in use and whole-PC freezes of up to 20 seconds with Distant Horizons on 0.12.0.
Terrain output is unchanged (`chunkbench-contig` signature `99426ff3aea220a1`).

## Cause
- Every `BoundedCache` (about a hundred per world) keeps one table per generating thread. Chunk workers,
  Distant Horizons' LOD workers and the regional helpers all have their own, and tables grew to twice the
  nominal size.
- Distant Horizons' LOD workers stream through columns they rarely revisit, so their tables filled and churned.
  The entries lived just long enough to be promoted to the old generation and then died there, which makes G1's
  young pauses long and forces old-generation collections.
- `RegionalCache`'s per-thread layer was as large as the shared one and kept its own copies of values the shared
  layer had dropped, once per thread.
- The 64 thread slots in front of each cache held dead threads' full tables strongly (pooled threads time out
  and are replaced).
- Owen's launcher memory was set to about 28 GB on a 32 GB PC. G1 lets the heap grow to the limit before it
  collects old data, and a full collection of a 17 GB heap took 8 s in the benchmark, using every core.

## Fix
- Tables stop at the nominal capacity and only grow while at least one lookup in 16 finds its entry.
- Slots hold tables weakly, so exited threads release them.
- `RegionalCache`'s per-thread front holds at most 256 entries; the shared layer holds the values.

## Measurements (`chunkbench-memdh`: 8 chunk workers + 12 DH-like LOD workers, 8 GB heap)
| | 0.12.0 | 0.12.1 |
| --- | --- | --- |
| Retained heap | 2,608 MB | 257 MB |
| Longest pause | 448 ms | 42 ms |
| Longest young pause | 350 ms | 40 ms |
| Total GC time | 15.3 s | 8.6 s |
| `contig` chunks/s | 36.9-37.7 | 37.1-37.8 |

Bench modes: `chunkbench-mem`, `chunkbench-memdh`, `chunkbench-memchurn`, with `-PengineHeap=8G` and
`-PengineJvm="-Dbackcountry.cacheScale=..."` (also `backcountry.cacheGrowRatio`, `backcountry.regionalLocal`).

## Recommended launcher setting
Set the instance's maximum memory to about 8 GB (Modrinth: instance settings, Java and memory). The mod needs well
under 1 GB of its own; a smaller heap is collected sooner and in much shorter pauses.
