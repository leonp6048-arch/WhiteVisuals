package nightclient.lite;

/** Ein Modul: Kennung, Spalte, Texte (de, en, uk, ru) und Zustand */
public final class Module {
    public final String id, column;
    final String[] names, texts;
    public boolean on;
    public int key;
    float shown;

    Module(String id, String column, boolean on, String[] names, String[] texts) {
        this.id = id;
        this.column = column;
        this.on = on;
        this.names = names;
        this.texts = texts;
    }
}
