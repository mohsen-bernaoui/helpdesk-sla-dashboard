package io.github.mohsenbernaoui.helpdesk.suggest;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Multinomial naive Bayes over the words of a text, with add-one smoothing. Small enough to train from a few
 * thousand tickets in milliseconds, so it needs no model file and learns from what agents actually chose.
 */
final class TextClassifier {

    record Example(String text, String label) {
    }

    record Guess(String label, double probability) {
    }

    /** English function words, and the two words help desk boilerplate repeats. Words under three letters go too. */
    private static final Set<String> IGNORED = Set.of(("about after again all also and any are because been before "
            + "being both but can could did does doing down during each few for from further get give got had has have "
            + "having her here hers him his how into its itself just more most nor not now off once one only other our "
            + "ours out over own same she should some such than that the their theirs them then there these they this "
            + "those through too two under until very was were what when where which while who whom why will with "
            + "would you your yours back please hello thanks reported customer").split(" "));

    private final Map<String, Map<String, Integer>> wordCounts = new HashMap<>();
    private final Map<String, Integer> wordTotals = new HashMap<>();
    private final Map<String, Integer> documents = new HashMap<>();
    private final Set<String> vocabulary = new HashSet<>();
    private final int size;

    TextClassifier(List<Example> training) {
        for (Example example : training) {
            var counts = wordCounts.computeIfAbsent(example.label(), label -> new HashMap<>());
            words(example.text()).forEach(word -> {
                counts.merge(word, 1, Integer::sum);
                wordTotals.merge(example.label(), 1, Integer::sum);
                vocabulary.add(word);
            });
            documents.merge(example.label(), 1, Integer::sum);
        }
        size = training.size();
    }

    /** The most likely label, or empty when the text holds no word seen in training. */
    Optional<Guess> classify(String text) {
        var known = words(text).filter(vocabulary::contains).toList();
        if (known.isEmpty()) {
            return Optional.empty();
        }
        var scores = new HashMap<String, Double>();
        documents.forEach((label, count) -> {
            double score = Math.log((double) count / size);
            var counts = wordCounts.get(label);
            double total = wordTotals.getOrDefault(label, 0) + vocabulary.size();
            for (String word : known) {
                score += Math.log((counts.getOrDefault(word, 0) + 1) / total);
            }
            scores.put(label, score);
        });
        var best = scores.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow();
        // Scores are logarithms; dividing by the best one first keeps the exponentials from vanishing.
        double sum = scores.values().stream().mapToDouble(s -> Math.exp(s - best.getValue())).sum();
        return Optional.of(new Guess(best.getKey(), 1 / sum));
    }

    private static Stream<String> words(String text) {
        return Stream.of(text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+"))
                .filter(word -> word.length() > 2 && !IGNORED.contains(word));
    }
}
