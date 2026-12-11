package dating.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Считает рекомендации всем пользователям на отдельной копии данных. */
public final class RecommendationCalculator {
    private final DatingService snapshot;

    /**
     * Создаёт согласованный снимок, независимый от последующих изменений сервиса.
     * @param source исходный сервис
     */
    public RecommendationCalculator(DatingService source) {
        if (source == null) { throw new IllegalArgumentException("Нужен сервис рекомендаций."); }
        snapshot = source.snapshotForAnalysis();
    }

    /**
     * Считает рекомендации обычным циклом.
     * @param filter ограничения кандидатов
     * @return неизменяемая карта всех ID и списков рекомендаций
     */
    public Map<Integer, List<Recommendation>> calculateSequential(ProfileFilter filter) {
        if (filter == null) { throw new IllegalArgumentException("Нужен фильтр."); }
        Map<Integer, List<Recommendation>> results = new LinkedHashMap<>();
        for (UserProfile user : snapshot.getUsers()) {
            results.put(user.getId(), snapshot.recommendPeople(user.getId(), filter));
        }
        return Collections.unmodifiableMap(results);
    }

    /**
     * Считает рекомендации несколькими потоками, по задаче на человека.
     * @param filter ограничения кандидатов
     * @param threads число потоков 1–64
     * @return неизменяемая карта в том же порядке ID
     */
    public Map<Integer, List<Recommendation>> calculateParallel(ProfileFilter filter, int threads) {
        int actualThreads = threadCount(threads);
        if (filter == null) { throw new IllegalArgumentException("Нужен фильтр."); }
        List<UserProfile> users = snapshot.getUsers();
        List<Callable<List<Recommendation>>> tasks = new ArrayList<>();
        for (UserProfile user : users) {
            tasks.add(() -> snapshot.recommendPeople(user.getId(), filter));
        }
        try (ExecutorService pool = Executors.newFixedThreadPool(actualThreads)) {
            List<Future<List<Recommendation>>> futures = pool.invokeAll(tasks);
            Map<Integer, List<Recommendation>> results = new LinkedHashMap<>();
            for (int i = 0; i < users.size(); i++) {
                results.put(users.get(i).getId(), futures.get(i).get());
            }
            return Collections.unmodifiableMap(results);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Расчёт прерван.", exception);
        } catch (ExecutionException exception) {
            throw new IllegalStateException("Ошибка задачи рекомендаций.", exception.getCause());
        }
    }

    /**
     * Прогревает оба способа, затем измеряет полный расчёт на одном снимке.
     * @param filter ограничения кандидатов
     * @param threads число потоков 1–64
     * @param repetitions число измеряемых повторов 1–20
     * @return времена и результаты; параллельное время включает создание и закрытие пула
     */
    public BenchmarkResult benchmark(ProfileFilter filter, int threads, int repetitions) {
        int actualThreads = threadCount(threads);
        if (repetitions < 1 || repetitions > 20) { throw new IllegalArgumentException("Повторов должно быть от 1 до 20."); }
        long sequentialTime = 0;
        long parallelTime = 0;
        Map<Integer, List<Recommendation>> sequential = Map.of();
        calculateSequential(filter);
        calculateParallel(filter, threads);
        for (int i = 0; i < repetitions; i++) {
            long start = System.nanoTime();
            sequential = calculateSequential(filter);
            sequentialTime += System.nanoTime() - start;

            start = System.nanoTime();
            Map<Integer, List<Recommendation>> parallel = calculateParallel(filter, threads);
            parallelTime += System.nanoTime() - start;
            checkEqual(sequential, parallel);
        }
        return new BenchmarkResult(sequentialTime, parallelTime, repetitions, actualThreads, sequential);
    }

    private void checkEqual(Map<Integer, List<Recommendation>> first, Map<Integer, List<Recommendation>> second) {
        if (!first.keySet().equals(second.keySet())) { throw new IllegalStateException("Различаются ID результатов."); }
        for (int id : first.keySet()) {
            List<Recommendation> left = first.get(id);
            List<Recommendation> right = second.get(id);
            if (left.size() != right.size()) { throw new IllegalStateException("Различается число рекомендаций."); }
            for (int i = 0; i < left.size(); i++) {
                Recommendation a = left.get(i);
                Recommendation b = right.get(i);
                if (a.getUser().getId() != b.getUser().getId() || !a.getReasons().equals(b.getReasons())) {
                    throw new IllegalStateException("Рекомендации не совпали.");
                }
            }
        }
    }

    private int threadCount(int threads) {
        if (threads < 1 || threads > 64) { throw new IllegalArgumentException("Потоков должно быть от 1 до 64."); }
        return Math.min(threads, Math.max(1, snapshot.getUsers().size()));
    }
}
