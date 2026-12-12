package com.owenbard.backcountry_wilds.terrain.detail;

/** A geological purpose, wavelength in blocks, and maximum height contribution in blocks. */
public record DetailBand(Purpose purpose,double wavelength,double amplitude) {
    public enum Purpose { RIDGE, WEATHERING, LEDGE }
    public DetailBand {
        java.util.Objects.requireNonNull(purpose,"purpose");
        if(!Double.isFinite(wavelength)||wavelength<8||wavelength>2048)throw new IllegalArgumentException("Detail wavelength outside 8..2048");
        if(!Double.isFinite(amplitude)||amplitude<0||amplitude>40)throw new IllegalArgumentException("Detail amplitude outside 0..40");
    }
}
