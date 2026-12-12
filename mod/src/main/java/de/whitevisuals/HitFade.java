package de.whitevisuals;

/** Treffer-Farbe: Stärke 0..1 der Tönung, je Wesen im Render-Zustand abgelegt (HitColorMixin) */
public interface HitFade {
    float whitevisuals$hitFade();

    void whitevisuals$setHitFade(float value);
}
