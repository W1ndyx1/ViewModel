package me.w1ndy.api.modules;

import me.w1ndy.api.events.EventBus;
import net.minecraft.client.MinecraftClient;

public abstract class Module {
    protected final MinecraftClient mc = MinecraftClient.getInstance();
    private final String name;
    private final String description;
    private final Category category;
    private boolean enabled = false;

    protected Module(String string, String string2, Category category) {
        this.name = string;
        this.description = string2;
        this.category = category;
    }

    public String toString() {
        return this.name + " [" + String.valueOf((Object)this.category) + "] " + (this.enabled ? "ON" : "OFF");
    }

    public String getName() {
        return this.name;
    }

    public String getDescription() {
        return this.description;
    }

    public Category getCategory() {
        return this.category;
    }

    public boolean isEnabled() {
        return this.enabled;
    }

    public boolean defaultEnabled() {
        return false;
    }

    public final void enable() {
        if (this.enabled) {
            return;
        }
        this.enabled = true;
        EventBus.get().subscribe(this);
        this.onEnable();
    }

    public final void disable() {
        if (!this.enabled) {
            return;
        }
        this.enabled = false;
        this.onDisable();
        EventBus.get().unsubscribe(this);
    }

    public final void toggle() {
        if (this.enabled) {
            this.disable();
        } else {
            this.enable();
        }
    }

    public final void setEnabled(boolean bl) {
        if (bl) {
            this.enable();
        } else {
            this.disable();
        }
    }

    protected void onEnable() {
    }

    protected void onDisable() {
    }
}
