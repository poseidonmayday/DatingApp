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

/** Считает «Вы можете знать» для всех людей на собственном неизменяемом снимке. */
public final class RecommendationCalculator {
    private final DatingService snapshot;

    /**
     * Копирует профили, интересы и граф под блокировкой сервиса.
     * @param source сервис; последующие изменения не затрагивают расчёт
     * @throws IllegalArgumentException если сервис отсутствует
     */
    public RecommendationCalculator(DatingService source) {
        if (source == null) { throw new IllegalArgumentException("Нужен сервис рекомендаций."); }
        snapshot = source.snapshotForAnalysis();
    }

    /**
     * Считает рекомендации последовательно для всех ID, включая пустые результаты.
     * @param filter ограничения кандидатов
     * @return неизменяемая карта в порядке исходных ID
     * @throws IllegalArgumentException если фильтр отсутствует
     */
    public Map<Integer, List<Recommendation>> calculateSequential(ProfileFilter filter) {
        validateFilter(filter);
        Map<Integer, List<Recommendation>> results = new LinkedHashMap<>();
        for (UserProfile user : snapshot.getUsers()) {
            results.put(user.getId(), snapshot.recommendPeople(user.getId(), filter));
        }
        return Collections.unmodifiableMap(results);
    }

    /**
     * Выполняет по одной задаче на пользователя в ограниченном пуле.
     * @param filter ограничения кандидатов
     * @param threads желаемое число потоков 1–64; не больше числа пользователей
     * @return неизменяемые результаты в том же порядке, что последовательные
     * @throws IllegalArgumentException если фильтр или число потоков некорректны
     * @throws IllegalStateException если расчёт прерван или задача завершилась ошибкой
     */
    public Map<Integer, List<Recommendation>> calculateParallel(ProfileFilter filter, int threads) {
        validateFilter(filter);
        int actualThreads = threadCount(threads);
        try (ExecutorService executor = Executors.newFixedThreadPool(actualThreads)) {
            return parallel(filter, executor);
        }
    }

    /**
     * Прогревает оба варианта, затем измеряет их на одном снимке и сравнивает каждый результат.
     * Порядок запуска чередуется. Создание снимка, пула, прогрев и сравнения не входят во время.
     * @param filter ограничения кандидатов
     * @param threads число потоков 1–64
     * @param repetitions число измеряемых повторов 1–20
     * @return суммарные времена и одинаковые результаты
     * @throws IllegalArgumentException если параметры некорректны
     * @throws IllegalStateException если результаты различаются или расчёт прерван
     */
    public BenchmarkResult benchmark(ProfileFilter filter, int threads, int repetitions) {
        validateFilter(filter);
        int actualThreads = threadCount(threads);
        if (repetitions < 1 || repetitions > 20) { throw new IllegalArgumentException("Повторов должно быть от 1 до 20."); }
        long sequentialTime = 0;
        long parallelTime = 0;
        Map<Integer, List<Recommendation>> sequential = Map.of();
        try (ExecutorService executor = Executors.newFixedThreadPool(actualThreads)) {
            ensureEqual(calculateSequential(filter), parallel(filter, executor));
            for (int i = 0; i < repetitions; i++) {
                Map<Integer, List<Recommendation>> concurrent;
                long start;
                if (i % 2 == 0) {
                    start = System.nanoTime();
                    sequential = calculateSequential(filter);
                    sequentialTime += System.nanoTime() - start;
                    start = System.nanoTime();
                    concurrent = parallel(filter, executor);
                    parallelTime += System.nanoTime() - start;
                } else {
                    start = System.nanoTime();
                    concurrent = parallel(filter, executor);
                    parallelTime += System.nanoTime() - start;
                    start = System.nanoTime();
                    sequential = calculateSequential(filter);
                    sequentialTime += System.nanoTime() - start;
                }
                ensureEqual(sequential, concurrent);
            }
        }
        return new BenchmarkResult(sequentialTime, parallelTime, repetitions, actualThreads, sequential);
    }

    private Map<Integer, List<Recommendation>> parallel(ProfileFilter filter, ExecutorService executor) {
        List<UserProfile> users = snapshot.getUsers();
        List<Callable<List<Recommendation>>> tasks = new ArrayList<>();
        for (UserProfile user : users) { tasks.add(() -> snapshot.recommendPeople(user.getId(), filter)); }
        try {
            List<Future<List<Recommendation>>> futures = executor.invokeAll(tasks);
            Map<Integer, List<Recommendation>> result = new LinkedHashMap<>();
            for (int i = 0; i < users.size(); i++) { result.put(users.get(i).getId(), futures.get(i).get()); }
            return Collections.unmodifiableMap(result);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Расчёт рекомендаций прерван.", exception);
        } catch (ExecutionException exception) {
            throw new IllegalStateException("Не удалось рассчитать рекомендации.", exception.getCause());
        }
    }

    private void ensureEqual(Map<Integer, List<Recommendation>> first, Map<Integer, List<Recommendation>> second) {
        if (!first.keySet().equals(second.keySet())) { throw new IllegalStateException("Различаются ID результатов."); }
        for (int id : first.keySet()) {
            List<Recommendation> left = first.get(id);
            List<Recommendation> right = second.get(id);
            if (left.size() != right.size()) { throw new IllegalStateException("Различаются размеры результатов."); }
            for (int i = 0; i < left.size(); i++) {
                if (left.get(i).getUser().getId() != right.get(i).getUser().getId()
                        || left.get(i).getScore() != right.get(i).getScore()
                        || !left.get(i).getReasons().equals(right.get(i).getReasons())) {
                    throw new IllegalStateException("Результаты расчётов не совпали.");
                }
            }
        }
    }

    private int threadCount(int threads) {
        if (threads < 1 || threads > 64) { throw new IllegalArgumentException("Потоков должно быть от 1 до 64."); }
        return Math.min(threads, Math.max(1, snapshot.getUsers().size()));
    }

    private void validateFilter(ProfileFilter filter) {
        if (filter == null) { throw new IllegalArgumentException("Нужен фильтр."); }
    }
}
