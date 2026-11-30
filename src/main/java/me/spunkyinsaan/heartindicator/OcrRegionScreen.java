package me.spunkyinsaan.heartindicator;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * Transparent, non-pausing screen used to select the health-number rectangle.
 * The stored coordinates are relative to the scaled Minecraft window.
 */
public final class OcrRegionScreen extends Screen {
    private double startX;
    private double startY;
    private double currentX;
    private double currentY;
    private boolean dragging;

    public OcrRegionScreen() {
        super(Text.literal("Wybierz obszar odczytu serc"));
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        // Do not dim the game: the user must see the health number underneath.
        context.drawCenteredTextWithShadow(
                textRenderer,
                Text.literal(dragging
                        ? "Przeciągnij i puść, aby zapisać obszar"
                        : "Przytrzymaj lewy przycisk i zaznacz liczbę zdrowia • Esc = powrót"),
                width / 2,
                12,
                0xFFFFFF
        );

        if (dragging) {
            int left = (int) Math.round(Math.min(startX, currentX));
            int top = (int) Math.round(Math.min(startY, currentY));
            int right = (int) Math.round(Math.max(startX, currentX));
            int bottom = (int) Math.round(Math.max(startY, currentY));
            int blue = 0xFF55AAFF;
            int fill = 0x2255AAFF;
            context.fill(left, top, right, bottom, fill);
            context.fill(left, top, right, top + 2, blue);
            context.fill(left, bottom - 2, right, bottom, blue);
            context.fill(left, top, left + 2, bottom, blue);
            context.fill(right - 2, top, right, bottom, blue);
            context.drawText(textRenderer,
                    Text.literal(Math.max(0, right - left) + " × " + Math.max(0, bottom - top)),
                    left + 4, Math.max(18, top - 12), 0xFFFFFFFF, true);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        startX = clamp(mouseX, 0, width);
        startY = clamp(mouseY, 0, height);
        currentX = startX;
        currentY = startY;
        dragging = true;
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (!dragging || button != 0) return false;
        currentX = clamp(mouseX, 0, width);
        currentY = clamp(mouseY, 0, height);
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (!dragging || button != 0) return false;
        currentX = clamp(mouseX, 0, width);
        currentY = clamp(mouseY, 0, height);
        dragging = false;

        double left = Math.min(startX, currentX);
        double top = Math.min(startY, currentY);
        double selectedWidth = Math.abs(currentX - startX);
        double selectedHeight = Math.abs(currentY - startY);

        if (selectedWidth >= 4 && selectedHeight >= 4 && width > 0 && height > 0) {
            Config c = Config.INSTANCE;
            c.ocrRegionX = (float) (left / width);
            c.ocrRegionY = (float) (top / height);
            c.ocrRegionW = (float) (selectedWidth / width);
            c.ocrRegionH = (float) (selectedHeight / height);
            c.ocrRegionSet = true;
            ScreenHealthReader.reset();
            Config.save();
        }

        MinecraftClient.getInstance().setScreen(new HeartScreen());
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            MinecraftClient.getInstance().setScreen(new HeartScreen());
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
