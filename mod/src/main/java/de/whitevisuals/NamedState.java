package de.whitevisuals;

/** Am Render-Zustand eines Wesens: hat es einen eigenen Namen (Namensschild)? Gesetzt in mixin/NamedStateMixin */
public interface NamedState {
    boolean whitevisuals$named();

    void whitevisuals$setNamed(boolean named);
}
