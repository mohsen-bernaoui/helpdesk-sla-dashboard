package io.github.mohsenbernaoui.helpdesk.suggest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import org.springframework.core.io.ClassPathResource;

/** The category and priority a ticket's text points to, learnt from labelled tickets. */
final class Suggester {

    record Labelled(String category, String priority, String text) {
    }

    private final TextClassifier categories;
    private final TextClassifier priorities;

    private Suggester(TextClassifier categories, TextClassifier priorities) {
        this.categories = categories;
        this.priorities = priorities;
    }

    static Suggester from(List<Labelled> tickets) {
        return new Suggester(
                new TextClassifier(tickets.stream().map(t -> new TextClassifier.Example(t.text(), t.category())).toList()),
                new TextClassifier(tickets.stream().map(t -> new TextClassifier.Example(t.text(), t.priority())).toList()));
    }

    /** One ticket per line: category, priority and text, separated by tabs. */
    static List<Labelled> read(String resource) {
        try {
            return new ClassPathResource(resource).getContentAsString(StandardCharsets.UTF_8).lines()
                    .map(line -> line.split("\t", 3))
                    .map(part -> new Labelled(part[0], part[1], part[2]))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    Optional<TextClassifier.Guess> category(String text) {
        return categories.classify(text);
    }

    Optional<TextClassifier.Guess> priority(String text) {
        return priorities.classify(text);
    }
}
