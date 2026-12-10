package dating.io;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class SimpleJsonTest {
    @Test void parsesEveryJsonTypeAndEscapes() {
        Map<?, ?> data = (Map<?, ?>) SimpleJson.parse("{\"a\":[true,false,null,-1.25e2],\"s\":\"A\\n\\t\\\\\\\"\\u0410\"}");
        List<?> array = (List<?>) data.get("a");
        assertEquals(Boolean.TRUE, array.get(0));
        assertEquals(Boolean.FALSE, array.get(1));
        assertNull(array.get(2));
        assertEquals(0, new BigDecimal("-125").compareTo((BigDecimal) array.get(3)));
        assertEquals("A\n\t\\\"А", data.get("s"));
    }

    @Test void acceptsBomAndValidSurrogatePair() {
        assertEquals(List.of(), SimpleJson.parse("\uFEFF [ ] \n"));
        assertEquals("😀", SimpleJson.parse("\"\\uD83D\\uDE00\""));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{", "[1,]", "{\"a\":1,}", "{\"a\":null,\"a\":2}",
            "01", "-", "1.", "1e", "true false", "\"\\x\"", "\"\\uZZZZ\"", "\"\\uD800\"", "\"\\uDC00\""})
    void rejectsMalformedDocuments(String json) {
        assertThrows(IllegalArgumentException.class, () -> SimpleJson.parse(json));
    }

    @Test void rejectsUnescapedControlAndExcessiveDepth() {
        assertThrows(IllegalArgumentException.class, () -> SimpleJson.parse("\"a\nb\""));
        assertThrows(IllegalArgumentException.class, () -> SimpleJson.parse("[".repeat(70) + "0" + "]".repeat(70)));
    }
}
