package com.owenbard.backcountry_wilds.terrain.detail;

/** Cycle-free, world-coordinate terrain input. Providers must not query final terrain or water. */
@FunctionalInterface
public interface BaseTopography {
    double heightAt(int x,int z);
}
