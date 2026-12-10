package dating.io;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Небольшой строгий JSON-парсер без сторонних библиотек. */
final class SimpleJson {
    private final String text;
    private int position;

    private SimpleJson(String text) { this.text = text; }

    static Object parse(String text) {
        SimpleJson parser = new SimpleJson(text);
        if (parser.text.startsWith("\uFEFF")) { parser.position++; }
        Object value = parser.value(0);
        parser.space();
        if (parser.position != text.length()) { throw parser.error("Лишний текст после JSON."); }
        return value;
    }

    private Object value(int depth) {
        if (depth > 64) { throw error("Слишком глубокая вложенность JSON."); }
        space();
        if (position == text.length()) { throw error("Ожидалось значение."); }
        char ch = text.charAt(position);
        if (ch == '{') { return object(depth + 1); }
        if (ch == '[') { return array(depth + 1); }
        if (ch == '"') { return string(); }
        if (ch == 't') { return literal("true", Boolean.TRUE); }
        if (ch == 'f') { return literal("false", Boolean.FALSE); }
        if (ch == 'n') { return literal("null", null); }
        if (ch == '-' || digit(ch)) { return number(); }
        throw error("Неизвестное значение JSON.");
    }

    private Map<String, Object> object(int depth) {
        position++;
        Map<String, Object> result = new LinkedHashMap<>();
        space();
        if (take('}')) { return result; }
        do {
            space();
            if (position == text.length() || text.charAt(position) != '"') {
                throw error("Ключ объекта должен быть строкой.");
            }
            String key = string();
            if (result.containsKey(key)) { throw error("Повтор ключа: " + key); }
            expect(':');
            result.put(key, value(depth));
            space();
            if (take('}')) { return result; }
            expect(',');
        } while (true);
    }

    private List<Object> array(int depth) {
        position++;
        List<Object> result = new ArrayList<>();
        space();
        if (take(']')) { return result; }
        do {
            result.add(value(depth));
            space();
            if (take(']')) { return result; }
            expect(',');
        } while (true);
    }

    private String string() {
        position++;
        StringBuilder result = new StringBuilder();
        while (position < text.length()) {
            char ch = text.charAt(position++);
            if (ch == '"') {
                String value = result.toString();
                validateSurrogates(value);
                return value;
            }
            if (ch < 32) { throw error("Управляющий символ внутри строки."); }
            if (ch != '\\') { result.append(ch); continue; }
            if (position == text.length()) { throw error("Незавершённое экранирование."); }
            char escape = text.charAt(position++);
            switch (escape) {
                case '"', '\\', '/' -> result.append(escape);
                case 'b' -> result.append('\b');
                case 'f' -> result.append('\f');
                case 'n' -> result.append('\n');
                case 'r' -> result.append('\r');
                case 't' -> result.append('\t');
                case 'u' -> {
                    int code = 0;
                    for (int i = 0; i < 4; i++) {
                        if (position == text.length()) { throw error("Незавершённый Unicode-код."); }
                        char hex = text.charAt(position++);
                        int number = "0123456789abcdef".indexOf(Character.toLowerCase(hex));
                        if (number < 0) { throw error("Неверный Unicode-код."); }
                        code = code * 16 + number;
                    }
                    result.append((char) code);
                }
                default -> throw error("Неизвестное экранирование.");
            }
        }
        throw error("Незавершённая строка.");
    }

    private void validateSurrogates(String value) {
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (Character.isHighSurrogate(ch)) {
                if (++i == value.length() || !Character.isLowSurrogate(value.charAt(i))) {
                    throw error("Непарный Unicode-суррогат.");
                }
            } else if (Character.isLowSurrogate(ch)) { throw error("Непарный Unicode-суррогат."); }
        }
    }

    private BigDecimal number() {
        int start = position;
        take('-');
        if (take('0')) {
            if (position < text.length() && digit(text.charAt(position))) { throw error("Ведущий ноль в числе."); }
        } else { digits(); }
        if (take('.')) { digits(); }
        if (take('e') || take('E')) {
            if (!take('+')) { take('-'); }
            digits();
        }
        try { return new BigDecimal(text.substring(start, position)); }
        catch (NumberFormatException exception) { throw error("Неверное число."); }
    }

    private void digits() {
        int start = position;
        while (position < text.length() && digit(text.charAt(position))) { position++; }
        if (position == start) { throw error("Ожидалась цифра."); }
    }

    private boolean digit(char ch) { return ch >= '0' && ch <= '9'; }

    private Object literal(String literal, Object value) {
        if (!text.startsWith(literal, position)) { throw error("Неверное значение."); }
        position += literal.length();
        return value;
    }

    private void expect(char ch) {
        space();
        if (!take(ch)) { throw error("Ожидался символ '" + ch + "'."); }
    }

    private boolean take(char ch) {
        if (position < text.length() && text.charAt(position) == ch) { position++; return true; }
        return false;
    }

    private void space() {
        while (position < text.length() && " \t\r\n".indexOf(text.charAt(position)) >= 0) { position++; }
    }

    private IllegalArgumentException error(String message) {
        return new IllegalArgumentException("JSON, позиция " + (position + 1) + ": " + message);
    }
}
