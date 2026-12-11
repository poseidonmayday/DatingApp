package dating.model;

import java.util.List;
import java.util.Map;

/**
 * Результат сравнения двух способов расчёта. Времена суммарные, в наносекундах.
 * @param sequentialNanos время последовательных прогонов
 * @param parallelNanos время параллельных прогонов
 * @param repetitions число измеряемых повторов
 * @param threads размер пула
 * @param recommendations проверенные неизменяемые результаты
 */
public record BenchmarkResult(long sequentialNanos, long parallelNanos, int repetitions,
                              int threads, Map<Integer, List<Recommendation>> recommendations) { }
