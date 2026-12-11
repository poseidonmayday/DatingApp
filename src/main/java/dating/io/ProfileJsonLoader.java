package dating.io;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;
import dating.model.DatingService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

/** Читает JSON через Gson и создаёт новый сервис только из корректных данных. */
public final class ProfileJsonLoader {
    private static final Gson GSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    private static final int MAX_SIZE = 5 * 1024 * 1024;

    /** Создаёт загрузчик. */
    public ProfileJsonLoader() { }

    /**
     * Загружает UTF-8 файл размером до 5 МиБ.
     * @param path путь к документу
     * @return новый сервис, не изменяющий ранее загруженные данные
     * @throws IOException если файл нельзя прочитать
     * @throws IllegalArgumentException если данные некорректны
     */
    public DatingService load(Path path) throws IOException {
        if (path == null) { throw new IllegalArgumentException("Нужен путь к JSON."); }
        if (Files.size(path) > MAX_SIZE) { throw new IllegalArgumentException("JSON превышает 5 МиБ."); }
        return loadFromString(Files.readString(path, StandardCharsets.UTF_8));
    }

    /**
     * Загружает профили, фотографии, связи и лайки в таком порядке.
     * @param json текст документа
     * @return сервис после проверки всех записей и ссылок
     * @throws IllegalArgumentException если JSON, значения или ссылки некорректны
     */
    public DatingService loadFromString(String json) {
        if (json == null || json.length() > MAX_SIZE) {
            throw new IllegalArgumentException("Нужен JSON не длиннее 5 242 880 символов.");
        }
        try {
            JsonObject root = object(GSON.fromJson(json, JsonObject.class));
            checkFields(root, "users", "photos", "connections", "likes");
            if (!root.has("users")) { throw new IllegalArgumentException("Нет массива users."); }
            DatingService service = new DatingService();
            loadUsers(service, array(root, "users"));
            for (JsonElement item : array(root, "photos")) {
                JsonObject photo = object(item);
                checkFields(photo, "id", "ownerId", "path");
                service.addPhoto(integer(photo, "id"), integer(photo, "ownerId"), string(photo.get("path")));
            }
            for (JsonElement item : array(root, "connections")) {
                JsonObject link = object(item);
                checkFields(link, "firstId", "secondId");
                if (!service.addAcquaintance(integer(link, "firstId"), integer(link, "secondId"))) {
                    throw new IllegalArgumentException("Повтор знакомства.");
                }
            }
            for (JsonElement item : array(root, "likes")) {
                JsonObject like = object(item);
                checkFields(like, "userId", "photoId");
                service.likePhoto(integer(like, "userId"), integer(like, "photoId"));
            }
            return service;
        } catch (JsonParseException | IllegalStateException exception) {
            throw new IllegalArgumentException("Ошибка загрузки JSON: " + exception.getMessage(), exception);
        }
    }

    private void loadUsers(DatingService service, JsonArray users) {
        for (JsonElement item : users) {
            JsonObject user = object(item);
            checkFields(user, "id", "name", "age", "city", "interests", "contacts");
            int id = integer(user, "id");
            service.registerUser(id, string(user.get("name")), integer(user, "age"), string(user.get("city")));
            for (JsonElement interest : array(user, "interests")) {
                if (!service.addInterest(id, string(interest))) {
                    throw new IllegalArgumentException("Повтор интереса у пользователя #" + id);
                }
            }
            if (user.has("contacts")) {
                for (var entry : object(user.get("contacts")).entrySet()) {
                    String network = entry.getKey().strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
                    if (service.getUser(id).getSocialContacts().containsKey(network)) {
                        throw new IllegalArgumentException("Повтор социальной сети: " + network);
                    }
                    service.setSocialContact(id, entry.getKey(), string(entry.getValue()));
                }
            }
        }
    }

    private JsonObject object(JsonElement value) {
        if (value == null || !value.isJsonObject()) { throw new IllegalArgumentException("Ожидался JSON-объект."); }
        return value.getAsJsonObject();
    }

    private JsonArray array(JsonObject object, String field) {
        if (!object.has(field)) { return new JsonArray(); }
        JsonElement value = object.get(field);
        if (!value.isJsonArray()) { throw new IllegalArgumentException(field + ": ожидался массив."); }
        return value.getAsJsonArray();
    }

    private String string(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Ожидалась строка.");
        }
        return value.getAsString();
    }

    private int integer(JsonObject object, String field) {
        JsonElement value = object.get(field);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(field + ": ожидалось целое число.");
        }
        try { return value.getAsBigDecimal().intValueExact(); }
        catch (ArithmeticException | NumberFormatException exception) {
            throw new IllegalArgumentException(field + ": ожидалось целое число в диапазоне int.");
        }
    }

    private void checkFields(JsonObject object, String... names) {
        Set<String> allowed = Set.of(names);
        for (String name : object.keySet()) {
            if (!allowed.contains(name)) { throw new IllegalArgumentException("Неизвестное поле: " + name); }
        }
    }
}
