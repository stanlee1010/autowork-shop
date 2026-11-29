package com.autoshop;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Money the shop spends on running costs: rent, salaries, electricity and so on.
 * Buying goods to sell is not an expense here: their cost is counted when they
 * are sold, as cost of goods sold. Counting it as an expense too would count it twice.
 *
 * DESIGN:
 * - A record is a short way to write a class that only holds data. Java writes the
 *   constructor, the getters (amount(), date(), ...), equals, hashCode and toString.
 * - Inheritance: every record automatically extends java.lang.Record (which extends
 *   java.lang.Object). A record cannot extend any other class.
 * - Immutability: the fields are final, so an expense cannot be changed after it is made.
 *   To correct one, it is deleted and recorded again.
 */
public record Expense(int id, LocalDate date, String category, String description, double amount,
                      String payment, String recordedBy, LocalDateTime recordedAt) {

    /** The fixed list of categories. Users pick from it and cannot type their own. */
    public static final String[] CATEGORIES = {
        "Rent", "Salaries and wages", "Electricity and water", "Transport and fuel",
        "Repairs and maintenance", "Licences and fees", "Phone and internet", "Other"
    };

    /** Turns this expense into one line of the file: fields separated by tabs. Used when saving. */
    String toTsv() {
        // Sale.clean removes tabs and new lines from text typed by users, so they cannot break the file.
        return String.join("\t", String.valueOf(id), date.toString(), Sale.clean(category), Sale.clean(description),
            String.valueOf(amount), Sale.clean(payment), Sale.clean(recordedBy), recordedAt.toString());
    }

    /** Turns one line of the file back into an Expense. Used when loading. Returns null for a short line. */
    static Expense fromTsv(String line) {
        String[] p = line.split("\t", -1);   // -1 keeps empty fields at the end
        if (p.length < 8) return null;
        return new Expense(Integer.parseInt(p[0]), LocalDate.parse(p[1]), p[2], p[3], Double.parseDouble(p[4]),
            p[5], p[6], LocalDateTime.parse(p[7]));
    }
}
