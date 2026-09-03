package me.w1ndy.utils.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileAttribute;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class RepositoryStorage {
    private static final Logger LOGGER = LoggerFactory.getLogger("w1ndy");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_ROOT = FabricLoader.getInstance().getGameDir().resolve("w1ndy").resolve("configs");
    private static final Path ROOT = CONFIG_ROOT.resolve("system");

    private RepositoryStorage() {
    }

    private static Path file(String string) {
        return ROOT.resolve(string + ".json");
    }

    public static JsonObject readObject(String string) {
        Path path = RepositoryStorage.file(string);
        if (!Files.exists(path, new LinkOption[0])) {
            return new JsonObject();
        }
        try (BufferedReader reader = Files.newBufferedReader(path)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (Exception exception) {
            LOGGER.error("[RepositoryStorage] Failed to read {}", string, exception);
            return new JsonObject();
        }
    }

    public static void write(String string, JsonObject jsonObject) {
        try {
            Files.createDirectories(ROOT, new FileAttribute[0]);
            Path path = RepositoryStorage.file(string);
            try (BufferedWriter bufferedWriter = Files.newBufferedWriter(path, new OpenOption[0]);){
                GSON.toJson((JsonElement)jsonObject, (Appendable)bufferedWriter);
            }
        }
        catch (Exception exception) {
            LOGGER.error("[RepositoryStorage] Failed to write {}", (Object)string, (Object)exception);
        }
    }

    public static Path root() {
        return ROOT;
    }

    public static Path configRoot() {
        return CONFIG_ROOT;
    }
}
