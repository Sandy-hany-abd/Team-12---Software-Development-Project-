package SoftwareProject;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;


public class StoreService {

// 1. LOGIN WITH 3-ATTEMPT LIMIT & 3-MINUTE LOCKOUT //
    public static UserSession login(String username, String enteredPassword) {
        String selectSql = "SELECT * FROM Users WHERE LOWER(Username) = LOWER(?)";

        try (Connection conn = Database.connect();
        PreparedStatement pstmt = conn.prepareStatement(selectSql)) {

            pstmt.setString(1, username.trim());
            ResultSet rs = pstmt.executeQuery();

            if (!rs.next()) {
                System.out.println("Login failed: User not found.");
                return null;
            }

            String userId = rs.getString("User_ID");
            String activeStatus = rs.getString("Active").trim();
            int failedAttempts = rs.getInt("Failed_Attempts");
            String lockedUntilStr = rs.getString("Locked_Until");

            if (!"Yes".equalsIgnoreCase(activeStatus)) {
                System.out.println("Login failed: Account is deactivated. Contact Admin.");
                return null;
            }

// Check 3-minute temporary lock //
            if (lockedUntilStr != null && !lockedUntilStr.isEmpty()) {
                LocalDateTime lockedUntil = LocalDateTime.parse(lockedUntilStr);
                LocalDateTime now = LocalDateTime.now();

                if (now.isBefore(lockedUntil)) {
                    long secondsLeft = ChronoUnit.SECONDS.between(now, lockedUntil);
                    long mins = secondsLeft / 60;
                    long secs = secondsLeft % 60;
                    System.out.printf("ACCOUNT TEMPORARILY LOCKED: Try again in %d min %d sec.%n", mins, secs);
                    return null;
                } else {
// 3 minutes passed -> auto-unlock
                    failedAttempts = 0;
                    String unlockSql = "UPDATE Users SET Failed_Attempts = 0, Locked_Until = NULL WHERE User_ID = ?";
                    try (PreparedStatement unlockStmt = conn.prepareStatement(unlockSql)) {
                        unlockStmt.setString(1, userId);
                        unlockStmt.executeUpdate();
                    }
                }
            }

            String dbPassword = rs.getString("Password_Hash");

// Compare password //
            if (dbPassword == null || !dbPassword.equals(enteredPassword)) {
                failedAttempts++;

                if (failedAttempts >= 3) {
                    LocalDateTime unlockTime = LocalDateTime.now().plusMinutes(3);
                    String lockSql = "UPDATE Users SET Failed_Attempts = ?, Locked_Until = ? WHERE User_ID = ?";
                    try (PreparedStatement lockStmt = conn.prepareStatement(lockSql)) {
                        lockStmt.setInt(1, failedAttempts);
                        lockStmt.setString(2, unlockTime.toString());
                        lockStmt.setString(3, userId);
                        lockStmt.executeUpdate();
                    }
                    System.out.println("ACCOUNT LOCKED FOR 3 MINUTES: Too many incorrect password attempts.");
                } else {
                    String updateSql = "UPDATE Users SET Failed_Attempts = ? WHERE User_ID = ?";
                    try (PreparedStatement updateStmt = conn.prepareStatement(updateSql)) {
                        updateStmt.setInt(1, failedAttempts);
                        updateStmt.setString(2, userId);
                        updateStmt.executeUpdate();
                    }
                    System.out.println("Incorrect password. Attempts remaining: " + (3 - failedAttempts));
                }
                return null;
            }

// Successful login -> reset attempts
            String resetSql = "UPDATE Users SET Failed_Attempts = 0, Locked_Until = NULL WHERE User_ID = ?";
            try (PreparedStatement resetStmt = conn.prepareStatement(resetSql)) {
                resetStmt.setString(1, userId);
                resetStmt.executeUpdate();
            }

            return new UserSession(
                userId,
                rs.getString("Username"),
                rs.getString("Role"),
                rs.getString("Access_Level"),
                rs.getString("Read"),
                rs.getString("Write"),
                rs.getString("Delete"),
                rs.getString("Manage_Users")
            );

        } catch (SQLException e) {
            System.out.println("Login error: " + e.getMessage());
            return null;
        }
    }

// 2. SEARCH PRODUCTS // 
    public static void searchProducts(UserSession user, String keyword) {
        if (!user.canViewItems()) {
            System.out.println("ACCESS DENIED: You do not have permission to view/search items.");
            return;
        }

        String sql = """
            SELECT Product_ID, Product_Name, Brand, Category, Selling_Price_EGP, Minimum_Stock, Active
            FROM Products
            WHERE CAST(Product_ID AS TEXT) LIKE ?
            OR LOWER(Product_Name) LIKE LOWER(?)
            OR LOWER(Brand) LIKE LOWER(?)
            OR LOWER(Category) LIKE LOWER(?)
            """;

        String pattern = "%" + keyword.trim() + "%";

        try (Connection conn = Database.connect();
        PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, pattern);
            pstmt.setString(2, pattern);
            pstmt.setString(3, pattern);
            pstmt.setString(4, pattern);

            ResultSet rs = pstmt.executeQuery();

            System.out.println("\n--- SEARCH RESULTS FOR: '" + keyword + "' ---");
            boolean found = false;
            while (rs.next()) {
                found = true;
                System.out.printf("ID: %d | %s (%s) | %s | %.2f EGP | Min Stock: %d | Active: %s%n",
                    rs.getInt("Product_ID"),
                    rs.getString("Product_Name"),
                    rs.getString("Brand"),
                    rs.getString("Category"),
                    rs.getDouble("Selling_Price_EGP"),
                    rs.getInt("Minimum_Stock"),
                    rs.getString("Active")
                );
            }

            if (!found) {
                System.out.println("No products matched '" + keyword + "'.");
            }
            System.out.println("------------------------------------------");

        } catch (SQLException e) {
            System.out.println("Error searching products: " + e.getMessage());
        }
    }

// 3. VIEW ITEMS //
    public static void viewItems(UserSession user) {
        if (!user.canViewItems()) {
            System.out.println("ACCESS DENIED: You do not have permission to view items.");
            return;
        }

        String sql = "SELECT Product_ID, Product_Name, Brand, Category, Selling_Price_EGP, Minimum_Stock, Active FROM Products";

        try (Connection conn = Database.connect();
        Statement stmt = conn.createStatement();
        ResultSet rs = stmt.executeQuery(sql)) {

            System.out.println("\n--- STORE PRODUCTS ---");
            while (rs.next()) {
                System.out.printf("ID: %d | %s (%s) | %s | %.2f EGP | Min Stock: %d | Active: %s%n",
                    rs.getInt("Product_ID"),
                    rs.getString("Product_Name"),
                    rs.getString("Brand"),
                    rs.getString("Category"),
                    rs.getDouble("Selling_Price_EGP"),
                    rs.getInt("Minimum_Stock"),
                    rs.getString("Active")
                );
            }
            System.out.println("----------------------");

        } catch (SQLException e) {
            System.out.println("Error viewing items: " + e.getMessage());
        }
    }

// 4. ADD ITEM //
    public static void addItem(UserSession user, int productId, String name, String brand,
        String category, double price, int minStock) {
        if (!user.canAddItems()) {
            System.out.println("ACCESS DENIED: " + user.getRole() + " cannot add items.");
            return;
        }

        String sql = """
            INSERT INTO Products (Product_ID, Product_Name, Brand, Category, Selling_Price_EGP, Minimum_Stock, Active)
            VALUES (?, ?, ?, ?, ?, ?, 'Yes')
            """;

        try (Connection conn = Database.connect();
        PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setInt(1, productId);
            pstmt.setString(2, name);
            pstmt.setString(3, brand);
            pstmt.setString(4, category);
            pstmt.setDouble(5, price);
            pstmt.setInt(6, minStock);

            pstmt.executeUpdate();
            System.out.println("SUCCESS: Added '" + name + "' (ID: " + productId + ").");

        } catch (SQLException e) {
            System.out.println("Error adding item: " + e.getMessage());
        }
    }

// 5. DELETE ITEM //
    public static void deleteItem(UserSession user, int productId) {
        if (!user.canDeleteItems()) {
            System.out.println("ACCESS DENIED: " + user.getRole() + " cannot delete items.");
            return;
        }

        String sql = "DELETE FROM Products WHERE Product_ID = ?";

        try (Connection conn = Database.connect();
        PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setInt(1, productId);
            int rowsAffected = pstmt.executeUpdate();

            if (rowsAffected > 0) {
                System.out.println("SUCCESS: Product ID " + productId + " deleted.");
            } else {
                System.out.println("No product found with ID " + productId + ".");
            }

        } catch (SQLException e) {
            System.out.println("Cannot delete item (it may be linked to existing batches/sales): " + e.getMessage());
        }
    }

// 6. VIEW ALL USERS & STATUS //
    public static void viewUsers(UserSession user) {
        if (!user.canManageUsers()) {
            System.out.println("ACCESS DENIED: Only Admin can view/manage users.");
            return;
        }

        String sql = "SELECT User_ID, Username, Role, Access_Level, Read, Write, \"Delete\", Manage_Users, Active FROM Users";

        try (Connection conn = Database.connect();
        Statement stmt = conn.createStatement();
        ResultSet rs = stmt.executeQuery(sql)) {

            System.out.println("\n--- SYSTEM USERS ---");
            while (rs.next()) {
                System.out.printf("%s | %s (%s) | Access: %s | R:%s W:%s D:%s Admin:%s | Active: %s%n",
                    rs.getString("User_ID"),
                    rs.getString("Username"),
                    rs.getString("Role"),
                    rs.getString("Access_Level"),
                    rs.getString("Read"),
                    rs.getString("Write"),
                    rs.getString("Delete"),
                    rs.getString("Manage_Users"),
                    rs.getString("Active")
                );
            }
            System.out.println("--------------------");

        } catch (SQLException e) {
            System.out.println("Error viewing users: " + e.getMessage());
        }
    }

// 7. ADD NEW USER //
    public static void addUser(UserSession user, String userId, String username, String password,
        String role, String accessLevel, String read, String write,
        String delete, String manageUsers) {
        if (!user.canManageUsers()) {
            System.out.println("ACCESS DENIED: Only Admin can add users.");
            return;
        }

        String sql = """
            INSERT INTO Users (User_ID, Username, Role, Password_Hash, Access_Level, Read, Write, "Delete", Manage_Users, Failed_Attempts, Active)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 'Yes')
            """;

        try (Connection conn = Database.connect();
        PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, userId);
            pstmt.setString(2, username);
            pstmt.setString(3, role);
            pstmt.setString(4, password);
            pstmt.setString(5, accessLevel);
            pstmt.setString(6, read);
            pstmt.setString(7, write);
            pstmt.setString(8, delete);
            pstmt.setString(9, manageUsers);

            pstmt.executeUpdate();
            System.out.println("SUCCESS: Created user '" + username + "' with role '" + role + "'.");

        } catch (SQLException e) {
            System.out.println("Error adding user: " + e.getMessage());
        }
    }

// 8. VIEW BATCHES WITH AVAILABILITY & EXPIRY STATUS //
    public static void viewBatches(UserSession user) {
        if (!user.canViewItems()) {
            System.out.println("ACCESS DENIED.");
            return;
        }

        String sql = """
            SELECT b.Batch_ID, b.Product_ID, p.Product_Name, b.Expiry_Date, b.Quantity_Remaining, b.Batch_Status
            FROM Batches b
            JOIN Products p ON b.Product_ID = p.Product_ID
            ORDER BY b.Product_ID, b.Expiry_Date
            """;

        try (Connection conn = Database.connect();
        Statement stmt = conn.createStatement();
        ResultSet rs = stmt.executeQuery(sql)) {

            System.out.println("\n--- PRODUCT BATCHES ---");
            while (rs.next()) {
                System.out.printf("Batch: %s | Product: %d (%s) | Exp: %s | Qty Left: %d | Status: %s%n",
                    rs.getString("Batch_ID"),
                    rs.getInt("Product_ID"),
                    rs.getString("Product_Name"),
                    rs.getString("Expiry_Date"),
                    rs.getInt("Quantity_Remaining"),
                    rs.getString("Batch_Status")
                );
            }
            System.out.println("-----------------------");

        } catch (SQLException e) {
            System.out.println("Error viewing batches: " + e.getMessage());
        }
    }

// 9. CHECK AVAILABILITY & EXPIRY & THEN RECORD SALE //
    public static void processSale(UserSession user, String saleId, String saleItemId,
        String customerId, int productId, String batchId,
        int qtyToSell, String paymentMethod) {
        if (!user.canSellItems()) {
            System.out.println("ACCESS DENIED: Only Employee or Store Manager can process sales.");
            return;
        }

        String checkSql = """
            SELECT p.Product_Name, p.Selling_Price_EGP, p.Active AS Product_Active,
            b.Product_ID AS Batch_Product_ID, b.Expiry_Date, b.Quantity_Remaining, b.Batch_Status
            FROM Products p
            JOIN Batches b ON b.Batch_ID = ?
            WHERE p.Product_ID = ?
            """;

        try (Connection conn = Database.connect()) {
            conn.setAutoCommit(false);

            try (PreparedStatement checkStmt = conn.prepareStatement(checkSql)) {
                checkStmt.setString(1, batchId.trim().toUpperCase());
                checkStmt.setInt(2, productId);
                ResultSet rs = checkStmt.executeQuery();

                if (!rs.next()) {
                    System.out.println("SALE BLOCKED: Invalid Product ID (" + productId + ") or Batch ID (" + batchId + ").");
                    return;
                }

                if (rs.getInt("Batch_Product_ID") != productId) {
                    System.out.println("SALE BLOCKED: Batch " + batchId + " does NOT belong to Product " + productId + "!");
                    return;
                }

                if (!"Yes".equalsIgnoreCase(rs.getString("Product_Active").trim())) {
                    System.out.println("SALE BLOCKED: Product '" + rs.getString("Product_Name") + "' is inactive/discontinued.");
                    return;
                }

                String batchStatus = rs.getString("Batch_Status").trim();
                LocalDate expiryDate = LocalDate.parse(rs.getString("Expiry_Date").trim());
                LocalDate today = LocalDate.now();

                if ("Expired".equalsIgnoreCase(batchStatus) || !expiryDate.isAfter(today)) {
                    System.out.println("SALE BLOCKED: Batch " + batchId + " is EXPIRED (Expiry Date: " + expiryDate + ")!");
                    return;
                }

                int qtyRemaining = rs.getInt("Quantity_Remaining");
                if (qtyToSell <= 0 || qtyToSell > qtyRemaining) {
                    System.out.println("SALE BLOCKED: Insufficient stock in Batch " + batchId + ". Available: " + qtyRemaining);
                    return;
                }

                String productName = rs.getString("Product_Name");
                double unitPrice = rs.getDouble("Selling_Price_EGP");
                double lineTotal = unitPrice * qtyToSell;
                String nowStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

                String insertSaleSql = """
                    INSERT INTO Sales (Sale_ID, Sale_DateTime, Customer_ID, User_ID, Sale_Total_EGP, Payment_Method)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """;
                try (PreparedStatement saleStmt = conn.prepareStatement(insertSaleSql)) {
                    saleStmt.setString(1, saleId.trim().toUpperCase());
                    saleStmt.setString(2, nowStr);
                    saleStmt.setString(3, customerId.isEmpty() ? null : customerId.trim().toUpperCase());
                    saleStmt.setString(4, user.getUserId());
                    saleStmt.setDouble(5, lineTotal);
                    saleStmt.setString(6, paymentMethod.trim());
                    saleStmt.executeUpdate();
                }

                String insertItemSql = """
                    INSERT INTO Sale_Items (Sale_Item_ID, Sale_ID, Product_ID, Batch_ID, Quantity_Sold, Unit_Price_EGP, Line_Total_EGP)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """;
                try (PreparedStatement itemStmt = conn.prepareStatement(insertItemSql)) {
                    itemStmt.setString(1, saleItemId.trim().toUpperCase());
                    itemStmt.setString(2, saleId.trim().toUpperCase());
                    itemStmt.setInt(3, productId);
                    itemStmt.setString(4, batchId.trim().toUpperCase());
                    itemStmt.setInt(5, qtyToSell);
                    itemStmt.setDouble(6, unitPrice);
                    itemStmt.setDouble(7, lineTotal);
                    itemStmt.executeUpdate();
                }

                String updateBatchSql = "UPDATE Batches SET Quantity_Remaining = Quantity_Remaining - ? WHERE Batch_ID = ?";
                try (PreparedStatement batchStmt = conn.prepareStatement(updateBatchSql)) {
                    batchStmt.setInt(1, qtyToSell);
                    batchStmt.setString(2, batchId.trim().toUpperCase());
                    batchStmt.executeUpdate();
                }

                conn.commit();
                System.out.printf("SALE COMPLETED! Sold %d x %s (Batch %s) | Total: %.2f EGP | Remaining in batch: %d%n",
                    qtyToSell, productName, batchId.toUpperCase(), lineTotal, (qtyRemaining - qtyToSell));

            } catch (SQLException e) {
                conn.rollback();
                System.out.println("Sale failed (rolled back): " + e.getMessage());
            }
        } catch (SQLException e) {
            System.out.println("Database error: " + e.getMessage());
        }
    }

// 10. COMPARE QUANTITY_REMAINING WITH MINIMUM_STOCK //
    public static void viewLowStock(UserSession user) {
        if (!user.canCheckLowStock()) {
            System.out.println("ACCESS DENIED: You do not have permission to view stock alerts.");
            return;
        }

        String sql = """
            SELECT p.Product_ID,
            p.Product_Name,
            p.Brand,
            p.Minimum_Stock,
            COALESCE(SUM(b.Quantity_Remaining), 0) AS Total_Remaining
            FROM Products p
            LEFT JOIN Batches b ON p.Product_ID = b.Product_ID
            WHERE p.Active = 'Yes'
            GROUP BY p.Product_ID, p.Product_Name, p.Brand, p.Minimum_Stock
            HAVING Total_Remaining <= p.Minimum_Stock
            ORDER BY Total_Remaining ASC
            """;

        try (Connection conn = Database.connect();
        Statement stmt = conn.createStatement();
        ResultSet rs = stmt.executeQuery(sql)) {

            System.out.println("\n=== LOW STOCK ALERTS (NEED TO BUY MORE) ===");
            boolean anyLow = false;

            while (rs.next()) {
                anyLow = true;
                int id = rs.getInt("Product_ID");
                String name = rs.getString("Product_Name");
                String brand = rs.getString("Brand");
                int remaining = rs.getInt("Total_Remaining");
                int minStock = rs.getInt("Minimum_Stock");

                System.out.printf("NEED TO RESTOCK -> ID: %d | %s (%s) | Remaining: %d | Minimum: %d%n",
                    id, name, brand, remaining, minStock);
            }

            if (!anyLow) {
                System.out.println("All products are above their minimum stock level.");
            }
            System.out.println("===========================================");

        } catch (SQLException e) {
            System.out.println("Error checking low stock: " + e.getMessage());
        }
    }

}