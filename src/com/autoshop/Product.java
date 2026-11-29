package com.autoshop;

/**
 * A single stock item in the workshop inventory (e.g. a tyre, a bottle of oil, a battery).
 */
public class Product {
    private final int id;
    private String name;
    private String category;
    private int quantity;
    private double unitPrice;
    private int lowStockLevel;
    private double costPrice;   // what the shop paid for one; 0 when not known

    public Product(int id, String name, String category, int quantity, double unitPrice, int lowStockLevel, double costPrice) {
        this.id = id;
        this.name = name;
        this.category = category;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.lowStockLevel = lowStockLevel;
        this.costPrice = costPrice;
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public String getCategory() { return category; }
    public int getQuantity() { return quantity; }
    public double getUnitPrice() { return unitPrice; }
    public int getLowStockLevel() { return lowStockLevel; }
    public double getCostPrice() { return costPrice; }

    public void setName(String name) { this.name = name; }
    public void setCategory(String category) { this.category = category; }
    public void setQuantity(int quantity) { this.quantity = Math.max(0, quantity); }
    public void setUnitPrice(double unitPrice) { this.unitPrice = unitPrice; }
    public void setLowStockLevel(int lowStockLevel) { this.lowStockLevel = lowStockLevel; }
    public void setCostPrice(double costPrice) { this.costPrice = Math.max(0, costPrice); }

    public boolean isLowStock() { return quantity <= lowStockLevel; }
    public double getStockValue() { return quantity * unitPrice; }
    public double getStockCost() { return quantity * costPrice; }

    /** Serialise to one CSV line: id,name,category,quantity,unitPrice,lowStockLevel,costPrice */
    public String toCsv() {
        return id + "," + esc(name) + "," + esc(category) + "," + quantity + "," + unitPrice + "," + lowStockLevel + "," + costPrice;
    }

    public static Product fromCsv(String line) {
        String[] p = line.split(",", -1);
        if (p.length < 6) return null;
        return new Product(
            Integer.parseInt(p[0]),
            unesc(p[1]),
            unesc(p[2]),
            Integer.parseInt(p[3]),
            Double.parseDouble(p[4]),
            Integer.parseInt(p[5]),
            p.length > 6 && !p[6].isEmpty() ? Double.parseDouble(p[6]) : 0   // files saved before cost prices existed
        );
    }

    private static String esc(String s) { return s.replace(",", "&#44;"); }
    private static String unesc(String s) { return s.replace("&#44;", ","); }
}
