package dating.model;

import java.util.List;
import java.util.Map;

/** Измеренные времена одинакового расчёта на одном снимке данных. */
public final class BenchmarkResult {
    private final long sequentialNanos;
    private final long parallelNanos;
    private final int repetitions;
    private final int threads;
    private final Map<Integer, List<Recommendation>> recommendations;

    BenchmarkResult(long sequentialNanos, long parallelNanos, int repetitions, int threads,
                    Map<Integer, List<Recommendation>> recommendations) {
        this.sequentialNanos = sequentialNanos;
        this.parallelNanos = parallelNanos;
        this.repetitions = repetitions;
        this.threads = threads;
        this.recommendations = recommendations;
    }

    /** Возвращает суммарное время последовательных прогонов.
     * @return наносекунды, без прогрева и проверки равенства */
    public long getSequentialNanos() { return sequentialNanos; }

    /** Возвращает суммарное время параллельных прогонов.
     * @return наносекунды, без прогрева и создания пула */
    public long getParallelNanos() { return parallelNanos; }

    /** Возвращает число измеряемых повторов.
     * @return число прогонов каждого варианта */
    public int getRepetitions() { return repetitions; }

    /** Возвращает фактический размер пула.
     * @return число рабочих потоков */
    public int getThreads() { return threads; }

    /** Возвращает проверенный результат последнего прогона.
     * @return неизменяемая карта ID всех пользователей и списков рекомендаций */
    public Map<Integer, List<Recommendation>> getRecommendations() { return recommendations; }
}
