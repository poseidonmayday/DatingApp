package dating.io;

import dating.model.DatingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class ProfileJsonLoaderTest {
    @TempDir Path temp;
    private final ProfileJsonLoader loader = new ProfileJsonLoader();
    private static final String USER = "{\"id\":1,\"name\":\"Анна\",\"age\":23,\"city\":\"Москва\"}";
    private static final String SECOND = "{\"id\":2,\"name\":\"Борис\",\"age\":25,\"city\":\"Казань\"}";

    private String document(String tail) { return "{\"users\":[" + USER + "," + SECOND + "]" + tail + "}"; }
    private void invalid(String json) { assertThrows(IllegalArgumentException.class, () -> loader.loadFromString(json)); }

    @Test void loadsCompleteExampleAndReferences() throws IOException {
        DatingService service = loader.load(Path.of("data/profiles.json"));
        assertEquals(7, service.getUsers().size());
        assertEquals("anna", service.getUser(1).getSocialContacts().get("vk"));
        assertTrue(service.getUser(1).getInterests().contains("кино"));
        assertTrue(service.areAcquainted(2, 1));
        assertEquals(1, service.getPhoto(10).getOwnerId());
        assertTrue(service.hasLiked(2, 10));
        assertEquals(3, service.findCommunities().size());
    }

    @Test void supportsEmptyAndMinimalDataAndForwardRootOrder() {
        assertTrue(loader.loadFromString("{\"users\":[]}").getUsers().isEmpty());
        String text = "{\"connections\":[{\"firstId\":1,\"secondId\":2}],\"users\":[" + SECOND + "," + USER + "]}";
        assertTrue(loader.loadFromString(text).areAcquainted(1, 2));
    }

    @Test void rejectsWrongSchemaAndMissingFields() {
        for (String json : new String[]{"[]", "{}", "null", "{\"users\":null}",
                "{\"users\":[{}]}", document(",\"typo\":[]"), document(",\"photos\":{}}"),
                "{\"users\":[" + USER.replace("23", "\"23\"") + "]}",
                "{\"users\":[" + USER.replace("23", "23.5") + "]}",
                "{\"users\":[" + USER.replace("23", "2147483648") + "]}"}) { invalid(json); }
    }

    @Test void rejectsDuplicateUsersAndInvalidProfileValues() {
        invalid("{\"users\":[" + USER + "," + USER + "]}");
        invalid("{\"users\":[" + USER.replace("23", "17") + "]}");
        invalid("{\"users\":[" + USER.replace("Анна", " ") + "]}");
    }

    @Test void rejectsDuplicateNormalizedInterestsAndNetworks() {
        invalid("{\"users\":[" + USER.replace("}", ",\"interests\":[\"КИНО\",\"кино\"]}") + "]}");
        invalid("{\"users\":[" + USER.replace("}", ",\"contacts\":{\"VK\":\"a\",\"vk\":\"b\"}}") + "]}");
    }

    @Test void rejectsPhotoDuplicatesAndUnknownOwner() {
        invalid(document(",\"photos\":[{\"id\":10,\"ownerId\":99,\"path\":\"a.jpg\"}]"));
        String photo = "{\"id\":10,\"ownerId\":1,\"path\":\"a.jpg\"}";
        invalid(document(",\"photos\":[" + photo + "," + photo + "]"));
    }

    @Test void rejectsUnknownSelfAndRepeatedConnections() {
        invalid(document(",\"connections\":[{\"firstId\":1,\"secondId\":99}]"));
        invalid(document(",\"connections\":[{\"firstId\":1,\"secondId\":1}]"));
        invalid(document(",\"connections\":[{\"firstId\":1,\"secondId\":2},{\"firstId\":2,\"secondId\":1}]"));
    }

    @Test void rejectsUnknownLikeReferencesSelfAndRepeatedLikes() {
        String photo = ",\"photos\":[{\"id\":10,\"ownerId\":1,\"path\":\"a.jpg\"}]";
        invalid(document(photo + ",\"likes\":[{\"userId\":99,\"photoId\":10}]"));
        invalid(document(photo + ",\"likes\":[{\"userId\":2,\"photoId\":99}]"));
        invalid(document(photo + ",\"likes\":[{\"userId\":1,\"photoId\":10}]"));
        invalid(document(photo + ",\"likes\":[{\"userId\":2,\"photoId\":10},{\"userId\":2,\"photoId\":10}]"));
    }

    @Test void failedLoadDoesNotTouchPreviousServiceAndLoaderCanBeReused() {
        DatingService previous = loader.loadFromString(document(""));
        invalid(document(",\"connections\":[{\"firstId\":1,\"secondId\":99}]"));
        assertEquals(2, previous.getUsers().size());
        assertEquals(2, previous.getEventLog().size());
        assertTrue(loader.loadFromString("{\"users\":[]}").getUsers().isEmpty());
    }

    @Test void readsUtf8AndReportsMissingAndOversizedFile() throws IOException {
        Path file = temp.resolve("профили.json");
        Files.writeString(file, "\uFEFF" + document(""));
        assertEquals("Анна", loader.load(file).getUser(1).getName());
        assertThrows(IOException.class, () -> loader.load(temp.resolve("missing.json")));
        Files.writeString(file, " ".repeat(5 * 1024 * 1024 + 1));
        assertThrows(IllegalArgumentException.class, () -> loader.load(file));
        assertThrows(IllegalArgumentException.class, () -> loader.loadFromString(null));
        assertThrows(IllegalArgumentException.class, () -> loader.load(null));
    }
}
