package me.w1ndy.api.events.impl.render;

import me.w1ndy.api.events.Event;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;

public final class HudRenderEvent
extends Event {
    private final DrawContext graphics;
    private final RenderTickCounter delta;

    public HudRenderEvent(DrawContext drawContext, RenderTickCounter renderTickCounter) {
        this.graphics = drawContext;
        this.delta = renderTickCounter;
    }

    public RenderTickCounter getDelta() {
        return this.delta;
    }

    public DrawContext getGraphics() {
        return this.graphics;
    }

    public float getPartialTick() {
        return this.delta.getTickProgress(true);
    }
}
