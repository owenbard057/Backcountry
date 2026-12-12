package com.owenbard.backcountry_wilds.core;

import com.owenbard.backcountry_wilds.core.noise.Hash64;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.IntBinaryOperator;

/**
 * World-wide memo of one int per column (terrain heights), shared by every worker. Columns are
 * kept in 32x32 tiles of shorts, filled lazily one column at a time, in a direct-mapped table of
 * tiles. Lake floods read hundreds of thousands of columns around each sink, and neighbouring
 * sinks and chunk workers read the same ones; per-worker caches of a few thousand columns could
 * not hold them, so every flood recomputed the full terrain pipeline for each column.
 *
 * <p>Only for pure functions. Values must fit in a short (heights are -64..2047). Workers may race
 * to fill the same column; they write the same value, and a short is never torn.
 */
public final class ColumnHeights {
    private static final int TILE_BITS=5,TILE=1<<TILE_BITS,MASK=TILE-1;
    private static final short EMPTY=Short.MIN_VALUE;
    private static final class Tile {
        final int tx,tz;
        final short[] values=new short[TILE*TILE];
        Tile(int tx,int tz){this.tx=tx;this.tz=tz;java.util.Arrays.fill(values,EMPTY);}
    }
    private final AtomicReferenceArray<Tile> tiles;
    private final int slotMask;
    private final IntBinaryOperator compute;

    /** @param slots tiles kept, a power of two (each 2 KB) */
    public ColumnHeights(int slots,IntBinaryOperator compute) {
        if(Integer.bitCount(slots)!=1)throw new IllegalArgumentException("slots must be a power of two");
        tiles=new AtomicReferenceArray<>(slots);slotMask=slots-1;this.compute=compute;
    }

    public int get(int x,int z) {
        int tx=x>>TILE_BITS,tz=z>>TILE_BITS;
        int slot=(int)Hash64.mix(((long)tx<<32)^(tz&0xffffffffL))&slotMask;
        Tile tile=tiles.get(slot);
        if(tile==null||tile.tx!=tx||tile.tz!=tz) {
            tile=new Tile(tx,tz);
            tiles.set(slot,tile);
        }
        int index=((z&MASK)<<TILE_BITS)|(x&MASK);
        short value=tile.values[index];
        if(value!=EMPTY)return value;
        int computed=compute.applyAsInt(x,z);
        tile.values[index]=(short)computed;
        return computed;
    }
}
