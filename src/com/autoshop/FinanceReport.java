package com.autoshop;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.IntFunction;

/**
 * THE FINANCE ENGINE. Works out the money figures for a period, from the sales,
 * the expenses and the cost price of the goods.
 *
 *   Sales at normal prices
 *   - discounts given                 = net sales (the shop's income, without tax)
 *   - cost of the goods that were sold = gross profit
 *   - expenses                         = net profit
 *
 * Tax is kept apart: it is collected for the government, so it is not income.
 *
 * A sale counts on the day it was recorded. Cancelled and returned sales do not count;
 * returned sales are listed separately as refunds.
 *
 * DESIGN (object-oriented ideas used here):
 * - Separation of concerns: this class only reads data and does arithmetic. It does
 *   not read files, does not build web pages and does not change anything, so it
 *   can be tested on its own.
 * - Composition ("has-a"): a FinanceReport HAS many Buckets and many ProductLines.
 *   No class here uses "extends". Like every Java class, FinanceReport inherits
 *   automatically from java.lang.Object (toString, equals, hashCode).
 * - Abstraction: the web page simply calls netProfit() and does not need to know
 *   how it is worked out.
 * - Polymorphism through an interface: the constructor takes an IntFunction, an
 *   interface that means "give me a product id and I return its cost". The server
 *   passes InventoryStore's method (store::costOf); a test can pass any other
 *   function with made-up costs, and this class works the same way.
 *
 * HOW IT IS USED (in AutoShopServer.handleFinance):
 *   FinanceReport r = new FinanceReport(from, to, sales.all(), expenses.all(), store::costOf);
 *   r.netProfit();   r.grossMargin();   r.topProducts(10);  ...
 */
public class FinanceReport {

    /**
     * Figures for one day or one month, for the "Day by day" / "Month by month"
     * table on the Finance page.
     *
     * A static nested class: it is written inside FinanceReport because it only
     * makes sense as part of a report. "static" means it does not need a
     * FinanceReport object to exist.
     */
    public static final class Bucket {
        public final LocalDate start;               // the day, or the 1st of the month
        public int salesCount;
        public double netSales, cost, expenses;
        Bucket(LocalDate start) { this.start = start; }
        public double grossProfit() { return round(netSales - cost); }
        public double netProfit() { return round(netSales - cost - expenses); }
    }

    /** Figures for one product, used for the "Best-selling goods" table. Also a static nested class. */
    public static final class ProductLine {
        public final int productId;
        public final String name;
        public int quantity;
        public double netSales, cost;
        ProductLine(int productId, String name) { this.productId = productId; this.name = name; }
        public double profit() { return round(netSales - cost); }
    }

    // ---- The period of the report ----
    public final LocalDate from, to;
    /** True when the table is by month (periods longer than about two months), false when by day. */
    public final boolean monthly;

    // ---- The results. They are filled in by the constructor and read by the Finance page. ----
    public int salesCount;
    public double grossSales;        // goods at their normal prices
    public double discounts;
    public double netSales;          // grossSales - discounts
    public double taxCollected;      // kept apart: owed to the tax authority, not income
    public double moneyTaken;        // what customers paid: netSales + tax
    public double costOfGoodsSold;   // what the shop paid for the goods it sold
    public double expenses;          // running costs: rent, salaries, ...
    public int refundCount;
    public double refunds;           // returned sales: not income, listed separately
    /** Products sold in this period that have no cost price, so their profit is overstated. */
    public final List<String> missingCost = new ArrayList<>();

    public final Map<String, Double> byPayment = new LinkedHashMap<>();          // "Cash" -> money taken
    public final Map<String, Double> expensesByCategory = new LinkedHashMap<>(); // "Rent" -> amount
    // TreeMap keeps the days (or months) sorted by date for the table.
    public final Map<LocalDate, Bucket> buckets = new TreeMap<>();
    // private: the page reads products only through topProducts() (encapsulation).
    private final Map<Integer, ProductLine> products = new LinkedHashMap<>();

    /**
     * Builds the report. The constructor does all the calculations, in four steps:
     *   1. go through every sale in the period (returned = refund, cancelled = skipped,
     *      others are added by addSale);
     *   2. for each product on a sale, work out its cost and its income;
     *   3. go through every expense in the period;
     *   4. round everything to 2 decimal places.
     *
     * costOf gives a product's current cost price, used for sales recorded before
     * cost prices were kept on each sale. It may return empty for deleted products.
     */
    public FinanceReport(LocalDate from, LocalDate to, List<Sale> sales, List<Expense> expenseList,
                         IntFunction<Optional<Double>> costOf) {
        if (to.isBefore(from)) throw new IllegalArgumentException("The end date is before the start date");
        this.from = from;
        this.to = to;
        // A year has too many days for one table, so long periods are grouped by month.
        this.monthly = ChronoUnit.DAYS.between(from, to) > 62;

        // Step 1: the sales.
        for (Sale s : sales) {
            LocalDate day = s.getSoldAt().toLocalDate();
            if (day.isBefore(from) || day.isAfter(to)) continue;   // outside the period
            if (s.getStatus() == Sale.Status.RETURNED) {           // goods came back: a refund, not income
                refundCount++;
                refunds += s.total();
                continue;
            }
            if (!s.getStatus().countsAsSale()) continue;           // cancelled: never happened
            addSale(s, day, costOf);                               // step 2 happens inside addSale
        }
        // Step 3: the expenses.
        for (Expense e : expenseList) {
            if (e.date().isBefore(from) || e.date().isAfter(to)) continue;
            expenses += e.amount();
            expensesByCategory.merge(e.category(), e.amount(), Double::sum);  // add to its category's total
            bucket(e.date()).expenses += e.amount();                          // and to its day's total
        }
        // Step 4: round to 2 decimal places, so small errors in double arithmetic do not show.
        grossSales = round(grossSales);
        discounts = round(discounts);
        netSales = round(grossSales - discounts);
        taxCollected = round(taxCollected);
        moneyTaken = round(moneyTaken);
        costOfGoodsSold = round(costOfGoodsSold);
        expenses = round(expenses);
        refunds = round(refunds);
    }

    /** Adds one sale to the totals, to its day's Bucket and to each product's ProductLine. */
    private void addSale(Sale s, LocalDate day, IntFunction<Optional<Double>> costOf) {
        salesCount++;
        grossSales += s.subtotal();
        discounts += s.discount();
        taxCollected += s.tax();
        moneyTaken += s.total();
        byPayment.merge(s.getPayment(), s.total(), Double::sum);

        // Old sales may have a discount on the whole sale; share it out by line value.
        // Example: a 10,000 discount on a sale of a 300,000 tyre and a 100,000 battery
        // gives 7,500 to the tyre line and 2,500 to the battery line.
        double perItem = s.getLines().stream().mapToDouble(Sale.Line::discountTotal).sum();
        double wholeSale = Math.max(0, s.discount() - perItem);
        double subtotal = s.subtotal();

        Bucket b = bucket(day);
        b.salesCount++;
        // Step 2: each product line on the sale.
        for (Sale.Line l : s.getLines()) {
            // Use the cost saved on the sale, so changing a cost price later does not
            // change old profit. Old sales without a saved cost use the current cost.
            double unitCost = l.unitCost() > 0 ? l.unitCost() : costOf.apply(l.productId()).orElse(0.0);
            if (unitCost <= 0 && !missingCost.contains(l.name())) missingCost.add(l.name());  // warn on the page
            double cost = unitCost * l.quantity();
            double share = subtotal > 0 ? wholeSale * l.total() / subtotal : 0;
            double lineNet = l.total() - l.discountTotal() - share;   // income from this line

            costOfGoodsSold += cost;
            b.cost += cost;
            b.netSales += lineNet;
            // computeIfAbsent: get this product's ProductLine, or create it the first time.
            ProductLine p = products.computeIfAbsent(l.productId(), id -> new ProductLine(id, l.name()));
            p.quantity += l.quantity();
            p.netSales += lineNet;
            p.cost += cost;
        }
    }

    /** The Bucket for a day: the day itself, or the 1st of its month when the table is monthly. */
    private Bucket bucket(LocalDate day) {
        LocalDate key = monthly ? day.withDayOfMonth(1) : day;
        return buckets.computeIfAbsent(key, Bucket::new);   // Bucket::new is a constructor reference
    }

    // ---- Results worked out from the totals ----

    /** Net sales - cost of goods sold. */
    public double grossProfit() { return round(netSales - costOfGoodsSold); }

    /** Net sales - cost of goods sold - expenses: what the shop really made. */
    public double netProfit() { return round(netSales - costOfGoodsSold - expenses); }

    /** Gross profit as a percentage of net sales (one decimal place), or 0 when nothing was sold. */
    public double grossMargin() {
        return netSales == 0 ? 0 : Math.round(grossProfit() * 1000.0 / netSales) / 10.0;
    }

    /** Best-selling products by net sales, most first. */
    public List<ProductLine> topProducts(int limit) {
        return products.values().stream()
            .sorted(Comparator.comparingDouble((ProductLine p) -> p.netSales).reversed())
            .limit(limit).toList();
    }

    /** Rounds money to 2 decimal places. static: it belongs to the class, not to one report. */
    static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
