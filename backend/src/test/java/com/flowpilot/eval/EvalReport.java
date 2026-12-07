package com.flowpilot.eval;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * Writes evaluation results as Markdown to backend/target/eval-results/
 * and echoes them to the console, so every CI run leaves a readable report.
 */
final class EvalReport {

    private static final Path DIR = Path.of("target", "eval-results");

    private EvalReport() {
    }

    static synchronized void write(String name, String markdown) {
        try {
            Files.createDirectories(DIR);
            Files.writeString(DIR.resolve(name + ".md"), markdown);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }

        System.out.println();
        System.out.println("==== EVAL: " + name + " ====");
        System.out.println(markdown);
    }

    static double percentile(double[] values, double p) {
        double[] sorted = values.clone();
        Arrays.sort(sorted);
        int index = (int) Math.ceil(p / 100.0 * sorted.length) - 1;
        return sorted[Math.max(0, Math.min(sorted.length - 1, index))];
    }

    static String ms(double value) {
        return value < 10 ? String.format("%.2f ms", value) : String.format("%.0f ms", value);
    }
}
