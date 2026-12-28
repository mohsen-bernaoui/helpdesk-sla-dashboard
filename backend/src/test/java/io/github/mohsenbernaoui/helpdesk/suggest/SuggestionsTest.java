package io.github.mohsenbernaoui.helpdesk.suggest;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/** Scores the suggestions on sentences that are not in the training file. */
class SuggestionsTest {

    private final List<Suggester.Labelled> heldOut = Suggester.read("training/tickets-held-out.tsv");
    private final Suggester suggester = Suggester.from(Suggester.read("training/tickets.tsv"));

    @Test
    void suggestsTheCategoryFarMoreOftenThanAlwaysAnsweringTheCommonestOne() {
        long right = heldOut.stream()
                .filter(t -> suggester.category(t.text()).map(TextClassifier.Guess::label).orElse("").equals(t.category()))
                .count();
        System.out.printf("category: %d of %d, always the same answer: %d%n", right, heldOut.size(),
                commonest(heldOut.stream().map(Suggester.Labelled::category).toList()));

        assertThat(right).isGreaterThanOrEqualTo(heldOut.size() * 7 / 10);
    }

    @Test
    void suggestsThePriorityMoreOftenThanAlwaysAnsweringTheCommonestOne() {
        long right = heldOut.stream()
                .filter(t -> suggester.priority(t.text()).map(TextClassifier.Guess::label).orElse("").equals(t.priority()))
                .count();
        long baseline = commonest(heldOut.stream().map(Suggester.Labelled::priority).toList());
        System.out.printf("priority: %d of %d, always the same answer: %d%n", right, heldOut.size(), baseline);

        assertThat(right).isGreaterThan(baseline);
    }

    @Test
    void saysNothingAboutTextWithNoKnownWord() {
        assertThat(suggester.category("zzzz qqqq")).isEmpty();
        assertThat(suggester.category("")).isEmpty();
    }

    private static long commonest(List<String> labels) {
        return labels.stream().mapToLong(label -> labels.stream().filter(label::equals).count()).max().orElse(0);
    }
}
