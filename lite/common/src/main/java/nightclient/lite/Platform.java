package nightclient.lite;

/** Alles, was der Kern vom Spiel braucht. Koordinaten sind echte Bildschirmpixel. */
public interface Platform {
    int width();
    int height();
    /** GUI-Größe des Spiels, für den Platz neben der Schnellleiste */
    float gui();
    /** Neue Ebene: 26.x sortiert Flächen sonst um und schneidet kleine, übereinanderliegende an */
    void layer();
    /** Rechteck von (x1, y1) bis ausschließlich (x2, y2) */
    void fill(int x1, int y1, int x2, int y2, int argb);
    /** Text in der Schrift nightclient:&lt;m|b&gt;&lt;size&gt;, Oberkante der 9er-Zeile wie im Spiel; Breite in Pixeln liefert textWidth */
    void text(String text, int x, int y, int argb, boolean bold, int size);
    int textWidth(String text, boolean bold, int size);
    void logo(int x, int y, int size);
    /** Getragene Rüstung und Hand: zeichnet Stück slot (0 Helm … 3 Schuhe, 4 Hand) und liefert seine Haltbarkeit 0…1, -1 = leer */
    float item(int slot, int x, int y, float scale);
    boolean inWorld();
    int fps();
    int ping();
    String name();
    double[] position();
    /** W, A, S, D, Springen, Angriff, Benutzen */
    boolean pressed(int index);
    String keyName(int code);
    boolean keyDown(int code);
    /** Sprachkürzel wie de_de */
    String language();
    java.io.File folder();
    void openMenu();
    /** Codes der Tasten, die der Kern selbst kennt: rechte Umschalttaste, Esc, Rücktaste, C */
    int[] keys();
}
