package dating.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

@Timeout(15)
class RecommendationCalculatorTest {
    private String signature(Map<Integer, List<Recommendation>> results) {
        StringBuilder text = new StringBuilder();
        results.forEach((id, list) -> {
            text.append(id).append(':');
            for (Recommendation result : list) {
                text.append(result.getUser().getId()).append('/').append(result.getScore()).append(result.getReasons());
            }
        });
        return text.toString();
    }

    @Test void sequentialMatchesExistingAlgorithmForEveryUser() {
        DatingService service = new DemoSimulator(25).run();
        var results = new RecommendationCalculator(service).calculateSequential(ProfileFilter.all());
        assertEquals(service.getUsers().stream().map(UserProfile::getId).toList(), List.copyOf(results.keySet()));
        for (UserProfile user : service.getUsers()) {
            assertEquals(signature(Map.of(user.getId(), service.recommendPeople(user.getId(), ProfileFilter.all()))),
                    signature(Map.of(user.getId(), results.get(user.getId()))));
        }
    }

    @Test void parallelMatchesSequentialAcrossSeedsThreadCountsAndFilters() {
        for (int seed = 0; seed < 10; seed++) {
            RecommendationCalculator calculator = new RecommendationCalculator(new DemoSimulator(seed).runLarge(40));
            ProfileFilter filter = new ProfileFilter(20, 45, "Москва");
            String expected = signature(calculator.calculateSequential(filter));
            for (int threads : new int[]{1, 2, 4, 64}) {
                assertEquals(expected, signature(calculator.calculateParallel(filter, threads)));
            }
        }
    }

    @Test void snapshotIsIndependentOfLaterChangesAndSourceJournal() {
        DatingService service = new DemoSimulator(25).run();
        int events = service.getEventLog().size();
        RecommendationCalculator calculator = new RecommendationCalculator(service);
        assertEquals(events, service.getEventLog().size());
        String before = signature(calculator.calculateSequential(ProfileFilter.all()));
        service.registerUser(99, "Новый", 25, "Москва");
        service.addAcquaintance(1, 4);
        assertEquals(before, signature(calculator.calculateParallel(ProfileFilter.all(), 3)));
        assertFalse(calculator.calculateSequential(ProfileFilter.all()).containsKey(99));
    }

    @Test void handlesEmptyAndSingleUserAndProtectsResults() {
        var empty = new RecommendationCalculator(new DatingService());
        assertTrue(empty.calculateParallel(ProfileFilter.all(), 4).isEmpty());
        DatingService service = new DatingService();
        service.registerUser(1, "А", 20, "Москва");
        var result = new RecommendationCalculator(service).calculateParallel(ProfileFilter.all(), 4);
        assertEquals(List.of(), result.get(1));
        assertThrows(UnsupportedOperationException.class, result::clear);
        assertThrows(UnsupportedOperationException.class, () -> result.get(1).clear());
    }

    @Test void rejectsInvalidArgumentsEvenWithEmptyInput() {
        var calculator = new RecommendationCalculator(new DatingService());
        assertThrows(IllegalArgumentException.class, () -> new RecommendationCalculator(null));
        assertThrows(IllegalArgumentException.class, () -> calculator.calculateSequential(null));
        assertThrows(IllegalArgumentException.class, () -> calculator.calculateParallel(null, 2));
        assertThrows(IllegalArgumentException.class, () -> calculator.calculateParallel(ProfileFilter.all(), 0));
        assertThrows(IllegalArgumentException.class, () -> calculator.calculateParallel(ProfileFilter.all(), 65));
        assertThrows(IllegalArgumentException.class, () -> calculator.benchmark(ProfileFilter.all(), 2, 0));
        assertThrows(IllegalArgumentException.class, () -> calculator.benchmark(ProfileFilter.all(), 2, 21));
    }

    @Test void interruptionIsReportedAndFlagPreserved() {
        var calculator = new RecommendationCalculator(new DemoSimulator(25).run());
        try {
            Thread.currentThread().interrupt();
            assertThrows(IllegalStateException.class, () -> calculator.calculateParallel(ProfileFilter.all(), 2));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally { Thread.interrupted(); }
    }

    @Test void benchmarkReturnsMeasuredTimesAndVerifiedResults() {
        var calculator = new RecommendationCalculator(new DemoSimulator(25).runLarge(50));
        BenchmarkResult result = calculator.benchmark(ProfileFilter.all(), 4, 3);
        assertEquals(3, result.getRepetitions());
        assertEquals(4, result.getThreads());
        assertTrue(result.getSequentialNanos() >= 0);
        assertTrue(result.getParallelNanos() >= 0);
        assertEquals(signature(calculator.calculateSequential(ProfileFilter.all())), signature(result.getRecommendations()));
    }

    @Test void largeDemoIsReproducibleAndHasValidatedBounds() {
        var first = new DemoSimulator(25).runLarge(100);
        var second = new DemoSimulator(25).runLarge(100);
        assertEquals(first.getEventLog().stream().map(AppEvent::toString).toList(), second.getEventLog().stream().map(AppEvent::toString).toList());
        assertEquals(1, new DemoSimulator(25).runLarge(1).getUsers().size());
        assertThrows(IllegalArgumentException.class, () -> new DemoSimulator(25).runLarge(0));
        assertThrows(IllegalArgumentException.class, () -> new DemoSimulator(25).runLarge(2001));
    }
}
