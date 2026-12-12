package com.owenbard.backcountry_wilds.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.owenbard.backcountry_wilds.Backcountry;
import com.owenbard.backcountry_wilds.core.WorldgenRevisions;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Persisted only when a new chunk reaches surface generation; loading old chunks does not stamp them. */
public final class WorldgenVersionStamp {
    public record Version(int format,int layout,int environment,int terrain) {
        public static final Codec<Version> CODEC=RecordCodecBuilder.create(i->i.group(
            Codec.intRange(1,1).fieldOf("format").forGetter(Version::format),
            Codec.intRange(0,WorldgenRevisions.LAYOUT).fieldOf("layout").forGetter(Version::layout),
            Codec.intRange(0,WorldgenRevisions.ENVIRONMENT).fieldOf("environment").forGetter(Version::environment),
            Codec.intRange(0,WorldgenRevisions.TERRAIN).fieldOf("terrain").forGetter(Version::terrain)).apply(i,Version::new));
    }
    public static final AttachmentType<Version> TYPE=AttachmentRegistry.createPersistent(Backcountry.id("worldgen_version"),Version.CODEC);
    private WorldgenVersionStamp() {}
    public static void initialize(){ /* Force stable registration before chunks load. */ }
    public static void stamp(ChunkAccess chunk,WorldgenContext world) {
        ((AttachmentTarget)chunk).getAttachedOrSet(TYPE,new Version(1,world.layoutRevision,world.environmentRevision,world.terrainRevision));
    }
    public static Version version(ChunkAccess chunk){return ((AttachmentTarget)chunk).getAttached(TYPE);}
}
