package dating.model;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class CommunityTest {
    @Test void emptyGraphHasNoCommunities() { assertTrue(new SocialGraph().findCommunities().isEmpty()); }

    @Test void findsDisconnectedGroupsAndIsolatedUsersInOrder() {
        SocialGraph graph = new SocialGraph();
        for (int id = 6; id >= 1; id--) { graph.addUser(id); }
        graph.connect(5, 1);
        graph.connect(3, 2);
        assertEquals(List.of(Set.of(1, 5), Set.of(2, 3), Set.of(4), Set.of(6)), graph.findCommunities());
        graph.connect(5, 3);
        assertEquals(List.of(Set.of(1, 2, 3, 5), Set.of(4), Set.of(6)), graph.findCommunities());
    }

    @Test void handlesCyclesAndLongChainsWithoutRecursion() {
        SocialGraph graph = new SocialGraph();
        for (int id = 1; id <= 3000; id++) {
            graph.addUser(id);
            if (id > 1) { graph.connect(id - 1, id); }
        }
        graph.connect(3000, 1);
        assertEquals(1, graph.findCommunities().size());
        assertEquals(3000, graph.findCommunities().getFirst().size());
    }

    @Test void returnsImmutableSnapshotsAndDoesNotLogQueries() {
        DatingService service = new DatingService();
        service.registerUser(1, "А", 20, "Москва");
        service.registerUser(2, "Б", 20, "Москва");
        var old = service.findCommunities();
        int events = service.getEventLog().size();
        assertThrows(UnsupportedOperationException.class, old::clear);
        assertThrows(UnsupportedOperationException.class, () -> old.getFirst().clear());
        assertEquals(events, service.getEventLog().size());
        service.addAcquaintance(1, 2);
        assertEquals(2, old.size());
        assertEquals(List.of(1, 2), service.findCommunities().getFirst().stream().map(UserProfile::getId).toList());
    }
}
