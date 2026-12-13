package de.tommod;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.MutableComponent;

/** Ersetzt "{head:Name}" im Text durch den Kopf des Spielers. */
final class Heads {
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{head:([.*]?[A-Za-z0-9_]{1,16})\\}");
    private static final Map<String, Component> CACHE = new HashMap<>();

    private Heads() {
    }

    static Component text(String text) {
        MutableComponent result = Component.empty();
        Matcher match = PLACEHOLDER.matcher(text);
        int end = 0;
        while (match.find()) {
            result.append(Component.literal(text.substring(end, match.start())));
            result.append(CACHE.computeIfAbsent(match.group(1), Heads::head));
            end = match.end();
        }
        return result.append(Component.literal(text.substring(end)));
    }

    private static Component head(String name) {
        JsonObject player = new JsonObject();
        player.addProperty("name", name);
        JsonObject json = new JsonObject();
        json.addProperty("type", "object");
        json.addProperty("object", "player");
        json.add("player", player);
        json.addProperty("hat", true);
        return ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, json).result().orElseGet(Component::empty);
    }
}
