package me.spunkyinsaan.heartindicator;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static Config INSTANCE = new Config();

    /** włącz/wyłącz wskaźnik na ekranie */
    public boolean renderingEnabled = true;
    /** pozycja lewego górnego rogu jako ułamek ekranu (0..1) */
    public float posX = 0.5f;
    public float posY = 0.62f;
    /** rozmiar (mnożnik) */
    public float scale = 1.5f;
    public boolean showName = true;
    public boolean showSelf = false;
    public boolean showAbsorption = true;
    /** napis (np. 2/10) widoczny / ukryty */
    public boolean showText = true;
    /** boss bar widoczny / ukryty */
    public boolean showBar = true;
    public float barX = 0.5f;
    public float barY = 0.08f;
    public float barScale = 1.5f;
    /** true = punkty zdrowia (1 serce = 2 pkt), false = serca */
    public boolean usePoints = false;
    /** zasięg wykrywania gracza pod celownikiem (bloki) */
    public double range = 32.0;

    /** Odczyt liczby zdrowia z zaznaczonego fragmentu ekranu. */
    public boolean ocrEnabled = false;
    /** Jednostka liczby odczytywanej z ekranu: true = punkty, false = serca. */
    public boolean ocrInputPoints = true;
    public boolean ocrRegionSet = false;
    /** Obszar zaznaczany względem rozmiaru GUI (0..1). */
    public float ocrRegionX = 0.42f;
    public float ocrRegionY = 0.42f;
    public float ocrRegionW = 0.16f;
    public float ocrRegionH = 0.10f;

    public boolean getRenderingEnabled() { return renderingEnabled; }

    public void setRenderingEnabled(boolean v) { renderingEnabled = v; }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("heartindicator.json");
    }

    public static void load() {
        try {
            Path p = path();
            if (Files.exists(p)) {
                Config c = GSON.fromJson(Files.readString(p), Config.class);
                if (c != null) INSTANCE = c;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        INSTANCE.scale = clamp(INSTANCE.scale, 0.5f, 6f);
        INSTANCE.barScale = clamp(INSTANCE.barScale, 0.5f, 6f);
        INSTANCE.barX = clamp(INSTANCE.barX, 0f, 1f);
        INSTANCE.barY = clamp(INSTANCE.barY, 0f, 1f);
        INSTANCE.posX = clamp(INSTANCE.posX, 0f, 1f);
        INSTANCE.posY = clamp(INSTANCE.posY, 0f, 1f);
        INSTANCE.ocrRegionX = clamp(INSTANCE.ocrRegionX, 0f, 1f);
        INSTANCE.ocrRegionY = clamp(INSTANCE.ocrRegionY, 0f, 1f);
        INSTANCE.ocrRegionW = clamp(INSTANCE.ocrRegionW, 0.005f, 1f);
        INSTANCE.ocrRegionH = clamp(INSTANCE.ocrRegionH, 0.005f, 1f);
        INSTANCE.ocrRegionW = Math.min(INSTANCE.ocrRegionW, 1f - INSTANCE.ocrRegionX);
        INSTANCE.ocrRegionH = Math.min(INSTANCE.ocrRegionH, 1f - INSTANCE.ocrRegionY);
        save();
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    public static void save() {
        try {
            Files.writeString(path(), GSON.toJson(INSTANCE));
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
