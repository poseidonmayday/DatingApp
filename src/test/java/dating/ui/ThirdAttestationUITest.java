package dating.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Scanner;
import static org.junit.jupiter.api.Assertions.*;

class ThirdAttestationUITest {
    @TempDir Path temp;
    private String run(String commands, String... args) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        new ConsoleUI(new Scanner(commands), new PrintStream(bytes, true, StandardCharsets.UTF_8)).run(args);
        return bytes.toString(StandardCharsets.UTF_8);
    }

    @Test void loadsJsonAndShowsCommunitiesAndComparison() {
        String output = run("", "--load", "data/profiles.json", "3", "2");
        assertTrue(output.contains("JSON загружен. Профилей: 7"));
        assertTrue(output.contains("компоненты связности): 3"));
        assertTrue(output.contains("расчёта совпадают"));
        assertTrue(output.contains("Всего рекомендаций: 4"));
    }

    @Test void failedMenuImportPreservesOldDataAndSuccessfulImportReplacesIt() throws IOException {
        Path invalid = temp.resolve("invalid.json");
        Files.writeString(invalid, "{\"users\":[{}]}");
        String output = run("15\n" + invalid + "\n1\n15\ndata/profiles.json\n16\n17\n2\n1\n0\n");
        assertTrue(output.contains("Ошибка:"));
        assertTrue(output.contains("#8 | Илья"));
        assertTrue(output.contains("JSON загружен. Профилей: 7"));
        assertTrue(output.contains("компоненты связности): 3"));
        assertTrue(output.contains("расчёта совпадают"));
    }

    @Test void handlesMissingFilesBadNumbersAndEof() {
        assertTrue(run("15\nmissing-file.json\n0\n").contains("Не удалось прочитать JSON"));
        assertDoesNotThrow(() -> run("15\n"));
        assertTrue(run("", "--benchmark", "oops").contains("Ошибка:"));
        assertTrue(run("", "--benchmark", "0").contains("Ошибка:"));
        assertTrue(run("", "--load", "missing-file.json").contains("Ошибка:"));
    }

    @Test void benchmarkModeCompletesWithRealTimesAndEqualResults() {
        String output = run("", "--benchmark", "60", "2", "2", "25");
        assertTrue(output.contains("пользователей 60"));
        assertTrue(output.contains("расчёта совпадают"));
        assertTrue(output.contains("Последовательно, среднее:"));
        assertTrue(output.contains("Параллельно, среднее:"));
    }
}
