package SoftwareProject;

public class CartItem {
    public String saleItemId;
    public int productId;
    public String batchId;
    public int quantity;

    public CartItem(String saleItemId, int productId, String batchId, int quantity) {
        this.saleItemId = saleItemId.trim().toUpperCase();
        this.productId = productId;
        this.batchId = batchId.trim().toUpperCase();
        this.quantity = quantity;
    }
}
