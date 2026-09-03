package me.w1ndy.api.modules;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import me.w1ndy.api.modules.impl.Visuals.ViewModel;

public final class ModuleManager {
    private static final ModuleManager INSTANCE = new ModuleManager();
    private final List<Module> modules = new ArrayList<Module>();

    private ModuleManager() {
    }

    public static ModuleManager get() {
        return INSTANCE;
    }

    public <T extends Module> T get(Class<T> clazz) {
        for (Module module : this.modules) {
            if (!clazz.isInstance(module)) continue;
            return (T)module;
        }
        return null;
    }

    private void register(Module ... moduleArray) {
        for (Module module : moduleArray) {
            this.modules.add(module);
        }
    }

    public void init() {
        this.register(new ViewModel());
        for (Module module : this.modules) {
            if (!module.defaultEnabled()) continue;
            module.enable();
        }
    }

    public List<Module> getAll() {
        return Collections.unmodifiableList(this.modules);
    }

    public List<Module> getEnabled() {
        return this.modules.stream().filter(Module::isEnabled).toList();
    }

    public List<Module> getByCategory(Category category) {
        return this.modules.stream().filter(module -> module.getCategory() == category).toList();
    }

    public Module findByName(String string) {
        for (Module module : this.modules) {
            if (!module.getName().equalsIgnoreCase(string)) continue;
            return module;
        }
        return null;
    }
}
