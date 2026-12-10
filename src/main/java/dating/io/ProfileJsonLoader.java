package dating.io;

import dating.model.DatingService;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Загружает новый сервис целиком; при ошибке ранее открытый сервис не меняется. */
public final class ProfileJsonLoader {
    /** Создаёт загрузчик UTF-8 JSON. */
    public ProfileJsonLoader() { }

    /**
     * Загружает профили, фото, знакомства и лайки с проверкой всех ссылок.
     * @param path путь к JSON размером не более 5 МиБ
     * @return новый заполненный сервис
     * @throws IOException если файл нельзя прочитать
     * @throws IllegalArgumentException если формат, поля или ссылки некорректны
     */
    public DatingService load(Path path) throws IOException {
        if (path == null) { throw new IllegalArgumentException("Нужен путь к JSON."); }
        if (Files.size(path) > 5 * 1024 * 1024) { throw new IllegalArgumentException("JSON превышает 5 МиБ."); } //мебибайт
        return loadFromString(Files.readString(path, StandardCharsets.UTF_8));
    }

    /**
     * Загружает независимый сервис из строки JSON.
     * @param json текст документа
     * @return сервис только после проверки всего документа
     * @throws IllegalArgumentException если текст, данные или ссылки некорректны
     */
    public DatingService loadFromString(String json) {
        if (json == null || json.length() > 5 * 1024 * 1024) {
            throw new IllegalArgumentException("Нужен JSON не длиннее 5 МиБ символов.");
        }
        Map<String, Object> root = object(SimpleJson.parse(json), "корень");
        fields(root, Set.of("users", "photos", "connections", "likes"), "корень");
        if (!root.containsKey("users")) { throw new IllegalArgumentException("Нет обязательного массива users."); }
        DatingService service = new DatingService();
        loadUsers(service, array(root.get("users"), "users"));
        for (Object value : optionalArray(root, "photos")) {
            Map<String, Object> photo = object(value, "photos");
            fields(photo, Set.of("id", "ownerId", "path"), "photos");
            service.addPhoto(integer(photo, "id"), integer(photo, "ownerId"), string(photo.get("path"), "path"));
        }
        for (Object value : optionalArray(root, "connections")) {
            Map<String, Object> link = object(value, "connections");
            fields(link, Set.of("firstId", "secondId"), "connections");
            if (!service.addAcquaintance(integer(link, "firstId"), integer(link, "secondId"))) {
                throw new IllegalArgumentException("Повтор знакомства, включая обратное направление.");
            }
        }
        for (Object value : optionalArray(root, "likes")) {
            Map<String, Object> like = object(value, "likes");
            fields(like, Set.of("userId", "photoId"), "likes");
            try { service.likePhoto(integer(like, "userId"), integer(like, "photoId")); }
            catch (IllegalStateException exception) { throw new IllegalArgumentException(exception.getMessage(), exception); }
        }
        return service;
    }

    private void loadUsers(DatingService service, List<?> users) {
        for (Object value : users) {
            Map<String, Object> user = object(value, "users");
            fields(user, Set.of("id", "name", "age", "city", "interests", "contacts"), "users");
            int id = integer(user, "id");
            service.registerUser(id, string(user.get("name"), "name"), integer(user, "age"), string(user.get("city"), "city"));
            for (Object interest : optionalArray(user, "interests")) {
                if (!service.addInterest(id, string(interest, "interests"))) {
                    throw new IllegalArgumentException("Повтор интереса у пользователя #" + id + ".");
                }
            }
            if (user.containsKey("contacts")) {
                for (Map.Entry<String, Object> entry : object(user.get("contacts"), "contacts").entrySet()) {
                    String network = entry.getKey().strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
                    if (service.getUser(id).getSocialContacts().containsKey(network)) {
                        throw new IllegalArgumentException("Повтор названия социальной сети: " + network);
                    }
                    service.setSocialContact(id, entry.getKey(), string(entry.getValue(), "contacts"));
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> object(Object value, String field) {
        if (!(value instanceof Map<?, ?>)) { throw new IllegalArgumentException(field + ": ожидался объект."); }
        return (Map<String, Object>) value;
    }

    private List<?> array(Object value, String field) {
        if (!(value instanceof List<?> list)) { throw new IllegalArgumentException(field + ": ожидался массив."); }
        return list;
    }

    private List<?> optionalArray(Map<String, Object> object, String field) {
        return object.containsKey(field) ? array(object.get(field), field) : List.of();
    }

    private String string(Object value, String field) {
        if (!(value instanceof String text)) { throw new IllegalArgumentException(field + ": ожидалась строка."); }
        return text;
    }

    private int integer(Map<String, Object> object, String field) {
        if (!(object.get(field) instanceof BigDecimal number)) { throw new IllegalArgumentException(field + ": ожидалось целое число."); }
        try { return number.intValueExact(); }
        catch (ArithmeticException exception) { throw new IllegalArgumentException(field + ": число должно помещаться в int и быть целым."); }
    }

    private void fields(Map<String, Object> object, Set<String> allowed, String context) {
        for (String key : object.keySet()) {
            if (!allowed.contains(key)) { throw new IllegalArgumentException(context + ": неизвестное поле " + key + "."); }
        }
    }
}
