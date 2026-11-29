package com.autoshop;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Keeps all shop expenses, checks new ones and saves them to data/expenses.tsv.
 *
 * DESIGN:
 * - Encapsulation: the list and the file are private. Other classes cannot change
 *   the list directly; they must call add() or delete(), so the checks always run.
 * - Persistence: the expenses are kept in memory while the program runs, and the
 *   whole file is rewritten after every change, so nothing is lost on restart.
 * - synchronized: two staff members could save at the same moment. Only one
 *   synchronized method can run at a time, so the list and the file never get mixed up.
 * - Inheritance: this class does not use "extends"; it inherits only from java.lang.Object.
 */
public class ExpenseStore {
    private final Path file;
    private final List<Expense> expenses = new ArrayList<>();
    private int nextId = 1;   // the ID the next new expense will get

    /** Opens the store and loads any expenses already saved in the file. */
    public ExpenseStore(Path file) {
        this.file = file;
        load();
    }

    /** Newest date first. Returns a copy, so the caller cannot change the store's own list. */
    public synchronized List<Expense> all() {
        List<Expense> copy = new ArrayList<>(expenses);
        copy.sort(Comparator.comparing(Expense::date).thenComparing(Expense::id).reversed());
        return copy;
    }

    /** Expenses dated from 'from' to 'to', both days included. Newest first. */
    public synchronized List<Expense> between(LocalDate from, LocalDate to) {
        return all().stream().filter(e -> !e.date().isBefore(from) && !e.date().isAfter(to)).toList();
    }

    /**
     * Checks and records a new expense, then saves the file.
     * Throws IllegalArgumentException with a message for the user when the expense is not valid;
     * the web page shows that message in red.
     */
    public synchronized Expense add(LocalDate date, String category, String description, double amount,
                                    String payment, String recordedBy) {
        // Validation: refuse bad data before it is stored.
        if (date == null) throw new IllegalArgumentException("Choose the date of the expense");
        if (date.isAfter(LocalDate.now())) throw new IllegalArgumentException("The date of the expense cannot be in the future");
        if (!List.of(Expense.CATEGORIES).contains(category)) throw new IllegalArgumentException("Choose a category");
        if (Double.isNaN(amount) || amount <= 0) throw new IllegalArgumentException("The amount must be more than 0");
        String what = Sale.clean(description);
        if (what.isEmpty()) throw new IllegalArgumentException("Say what the expense was for");
        if (what.length() > 100) what = what.substring(0, 100);
        // Create the record (rounded to 2 decimals), add it to the list and save.
        Expense e = new Expense(nextId++, date, category, what, Math.round(amount * 100.0) / 100.0,
            Sale.clean(payment), recordedBy, LocalDateTime.now().withNano(0));
        expenses.add(e);
        save();
        return e;
    }

    /** Removes one expense. Returns false when no expense has that ID. */
    public synchronized boolean delete(int id) {
        boolean removed = expenses.removeIf(e -> e.id() == id);
        if (removed) save();
        return removed;
    }

    /** Reads the file into the list. A broken line is skipped so the rest still loads. */
    private void load() {
        if (!Files.exists(file)) return;   // first run: no file yet
        try {
            for (String line : Files.readAllLines(file)) {
                if (line.isBlank() || line.startsWith("#")) continue;   // "#" is the header line
                try {
                    Expense e = Expense.fromTsv(line);
                    if (e != null) {
                        expenses.add(e);
                        nextId = Math.max(nextId, e.id() + 1);   // new IDs continue after the highest one
                    }
                } catch (RuntimeException ex) {
                    System.err.println("Skipping unreadable expense line: " + ex.getMessage());
                }
            }
        } catch (IOException ex) {
            System.err.println("Could not read " + file + ": " + ex.getMessage());
        }
    }

    /** Writes the whole list to the file: a header line, then one line per expense. */
    private void save() {
        try {
            Files.createDirectories(file.getParent());
            List<String> lines = new ArrayList<>();
            lines.add("# id\tdate\tcategory\tdescription\tamount\tpayment\trecordedBy\trecordedAt");
            for (Expense e : expenses) lines.add(e.toTsv());
            Files.write(file, lines);
        } catch (IOException ex) {
            System.err.println("Could not save " + file + ": " + ex.getMessage());
        }
    }
}
