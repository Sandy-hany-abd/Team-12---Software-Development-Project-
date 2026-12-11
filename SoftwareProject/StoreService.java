package SoftwareProject;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Scanner;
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

// 2. VIEW ALL USERS & STATUS //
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

// 3. ADD NEW USER //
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

// 4. SEARCH PRODUCTS //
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

// 5. VIEW ITEMS //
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

// 6. ADD ITEM //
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

// 7. DELETE ITEM //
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

// 9. COMPARE QUANTITY_REMAINING WITH MINIMUM_STOCK //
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

// 10. ADD NEW BATCH // 
    public static void addBatch(UserSession user, String batchId, int productId,
                                String expiryDateStr, int quantityReceived, double purchaseCostEgp) {
        if (!user.canAddItems()) {
            System.out.println("ACCESS DENIED: You do not have permission to add batches.");
            return;
        }

        try (Connection conn = Database.connect()) {
            // 1. Verify the Product_ID exists first
            String checkProductSql = "SELECT Product_Name FROM Products WHERE Product_ID = ?";
            String productName;
            try (PreparedStatement checkStmt = conn.prepareStatement(checkProductSql)) {
                checkStmt.setInt(1, productId);
                ResultSet rs = checkStmt.executeQuery();
                if (!rs.next()) {
                    System.out.println("ERROR: Product ID " + productId + " does not exist. Add the product first.");
                    return;
                }
                productName = rs.getString("Product_Name");
            }

            // 2. Validate expiry date format (YYYY-MM-DD) & automatically set Active vs Expired status
            LocalDate expiryDate = LocalDate.parse(expiryDateStr.trim());
            String status = expiryDate.isAfter(LocalDate.now()) ? "Active" : "Expired";

            // 3. Insert into Batches table
            String insertSql = """
                INSERT INTO Batches (Batch_ID, Product_ID, Date_Received, Expiry_Date, Quantity_Received, Quantity_Remaining, Purchase_Cost_EGP, Batch_Status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
            try (PreparedStatement pstmt = conn.prepareStatement(insertSql)) {
                pstmt.setString(1, batchId.trim().toUpperCase());
                pstmt.setInt(2, productId);
                pstmt.setString(3, LocalDate.now().toString());
                pstmt.setString(4, expiryDate.toString());
                pstmt.setInt(5, quantityReceived);
                pstmt.setInt(6, quantityReceived); // Starts with full quantity remaining
                pstmt.setDouble(7, purchaseCostEgp);
                pstmt.setString(8, status);

                pstmt.executeUpdate();
                System.out.printf("SUCCESS: Added Batch %s for '%s' (+%d units, Expires: %s, Status: %s).%n",
                    batchId.trim().toUpperCase(), productName, quantityReceived, expiryDate, status);
            }

        } catch (java.time.format.DateTimeParseException e) {
            System.out.println("Invalid date format. Please use YYYY-MM-DD (e.g., 2028-06-15).");
        } catch (SQLException e) {
            System.out.println("Error adding batch (Batch ID may already exist): " + e.getMessage());
        }
    }

// 11. FIND CUSTOMER //
    public static String findOrRegisterCustomer(Scanner scanner, String phone) {
        String cleanPhone = phone.trim();
        if (cleanPhone.isEmpty()) {
            return null; // Walk-in customer without account
        }

        String findSql = "SELECT Customer_ID, Customer_Name FROM Customers WHERE Phone_Number = ?";

        try (Connection conn = Database.connect();
        PreparedStatement findStmt = conn.prepareStatement(findSql)) {

            findStmt.setString(1, cleanPhone);
            ResultSet rs = findStmt.executeQuery();

            // 1. Customer already exists -> return their existing Customer_ID
            if (rs.next()) {
                String existingId = rs.getString("Customer_ID");
                String existingName = rs.getString("Customer_Name");
                System.out.println("Returning customer found: " + existingName + " (" + existingId + ")");
                return existingId;
            }

            // 2. Customer not found -> ask for details and register a new account
            System.out.println("Phone number not registered. Creating a new customer account:");
            System.out.print("Enter Customer Name: ");
            String newName = scanner.nextLine().trim();
            System.out.print("Enter Email (optional, press Enter to skip): ");
            String newEmail = scanner.nextLine().trim();

            // Auto-generate next Customer_ID (e.g., C006)
            String nextId = "C001";
            String maxIdSql = "SELECT MAX(CAST(SUBSTR(Customer_ID, 2) AS INTEGER)) AS max_num FROM Customers";
            try (Statement idStmt = conn.createStatement();
            ResultSet idRs = idStmt.executeQuery(maxIdSql)) {
                if (idRs.next()) {
                    int nextNum = idRs.getInt("max_num") + 1;
                    nextId = String.format("C%03d", nextNum);
                }
            }

            String insertSql = """
                INSERT INTO Customers (Customer_ID, Customer_Name, Phone_Number, Email, Date_Registered)
                VALUES (?, ?, ?, ?, ?)
                """;
            try (PreparedStatement insertStmt = conn.prepareStatement(insertSql)) {
                insertStmt.setString(1, nextId);
                insertStmt.setString(2, newName);
                insertStmt.setString(3, cleanPhone);
                insertStmt.setString(4, newEmail.isEmpty() ? null : newEmail);
                insertStmt.setString(5, LocalDate.now().toString());
                insertStmt.executeUpdate();
            }

            System.out.println("NEW CUSTOMER REGISTERED: " + newName + " | ID: " + nextId + " | Phone: " + cleanPhone);
            return nextId;

        } catch (SQLException e) {
            System.out.println("Error checking/registering customer: " + e.getMessage());
            return null;
        }
    }

// 12. CASHIER //
    public static void processSale(UserSession user, String saleId, String customerId,
        List<CartItem> cart, String paymentMethod) {
        if (!user.canSellItems()) {
            System.out.println("ACCESS DENIED: Only Employee or Store Manager can process sales.");
            return;
        }
        if (cart == null || cart.isEmpty()) {
            System.out.println("SALE BLOCKED: Cart is empty.");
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

            try {
                double grandTotal = 0.0;
                String nowStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
                String cleanSaleId = saleId.trim().toUpperCase();

                // 1. Insert the main Sale receipt header first (total updated after checking all items)
                String insertSaleSql = """
                    INSERT INTO Sales (Sale_ID, Sale_DateTime, Customer_ID, User_ID, Sale_Total_EGP, Payment_Method)
                    VALUES (?, ?, ?, ?, 0, ?)
                    """;
                try (PreparedStatement saleStmt = conn.prepareStatement(insertSaleSql)) {
                    saleStmt.setString(1, cleanSaleId);
                    saleStmt.setString(2, nowStr);
                    saleStmt.setString(3, customerId.isEmpty() ? null : customerId.trim().toUpperCase());
                    saleStmt.setString(4, user.getUserId());
                    saleStmt.setString(5, paymentMethod.trim());
                    saleStmt.executeUpdate();
                }

                // 2. Validate & process every item in the cart
                for (CartItem item : cart) {
                    try (PreparedStatement checkStmt = conn.prepareStatement(checkSql)) {
                        checkStmt.setString(1, item.batchId);
                        checkStmt.setInt(2, item.productId);
                        ResultSet rs = checkStmt.executeQuery();

                        if (!rs.next()) {
                            throw new SQLException("Invalid Product ID (" + item.productId + ") or Batch ID (" + item.batchId + ").");
                        }
                        if (rs.getInt("Batch_Product_ID") != item.productId) {
                            throw new SQLException("Batch " + item.batchId + " does NOT belong to Product " + item.productId + "!");
                        }
                        if (!"Yes".equalsIgnoreCase(rs.getString("Product_Active").trim())) {
                            throw new SQLException("Product '" + rs.getString("Product_Name") + "' is inactive.");
                        }

                        String batchStatus = rs.getString("Batch_Status").trim();
                        LocalDate expiryDate = LocalDate.parse(rs.getString("Expiry_Date").trim());
                        if ("Expired".equalsIgnoreCase(batchStatus) || !expiryDate.isAfter(LocalDate.now())) {
                            throw new SQLException("Batch " + item.batchId + " is EXPIRED (Expiry: " + expiryDate + ")!");
                        }

                        int qtyRemaining = rs.getInt("Quantity_Remaining");
                        if (item.quantity <= 0 || item.quantity > qtyRemaining) {
                            throw new SQLException("Insufficient stock in Batch " + item.batchId + ". Available: " + qtyRemaining);
                        }

                        double unitPrice = rs.getDouble("Selling_Price_EGP");
                        double lineTotal = unitPrice * item.quantity;
                        grandTotal += lineTotal;

                        // Insert line item into Sale_Items
                        String insertItemSql = """
                            INSERT INTO Sale_Items (Sale_Item_ID, Sale_ID, Product_ID, Batch_ID, Quantity_Sold, Unit_Price_EGP, Line_Total_EGP)
                            VALUES (?, ?, ?, ?, ?, ?, ?)
                            """;
                        try (PreparedStatement itemStmt = conn.prepareStatement(insertItemSql)) {
                            itemStmt.setString(1, item.saleItemId);
                            itemStmt.setString(2, cleanSaleId);
                            itemStmt.setInt(3, item.productId);
                            itemStmt.setString(4, item.batchId);
                            itemStmt.setInt(5, item.quantity);
                            itemStmt.setDouble(6, unitPrice);
                            itemStmt.setDouble(7, lineTotal);
                            itemStmt.executeUpdate();
                        }

                        // Deduct stock from Batches
                        String updateBatchSql = "UPDATE Batches SET Quantity_Remaining = Quantity_Remaining - ? WHERE Batch_ID = ?";
                        try (PreparedStatement batchStmt = conn.prepareStatement(updateBatchSql)) {
                            batchStmt.setInt(1, item.quantity);
                            batchStmt.setString(2, item.batchId);
                            batchStmt.executeUpdate();
                        }

                        System.out.printf("  + Added: %d x %s (Batch %s) = %.2f EGP%n",
                            item.quantity, rs.getString("Product_Name"), item.batchId, lineTotal);
                    }
                }

                // 3. Update final Sale_Total_EGP on the Sales receipt
                String updateTotalSql = "UPDATE Sales SET Sale_Total_EGP = ? WHERE Sale_ID = ?";
                try (PreparedStatement totalStmt = conn.prepareStatement(updateTotalSql)) {
                    totalStmt.setDouble(1, grandTotal);
                    totalStmt.setString(2, cleanSaleId);
                    totalStmt.executeUpdate();
                }

                conn.commit();
                System.out.printf("SALE %s COMPLETED! Items: %d | Grand Total: %.2f EGP (%s)%n",
                    cleanSaleId, cart.size(), grandTotal, paymentMethod.trim());

            } catch (SQLException e) {
                conn.rollback(); // Cancels the entire receipt if ANY item fails validation
                System.out.println("SALE CANCELLED (rolled back): " + e.getMessage());
            }
        } catch (SQLException e) {
            System.out.println("Database error: " + e.getMessage());
        }
    }

// 13. VIEW REGISTERED CUSTOMERS //
    public static void viewCustomers(UserSession user) {
        if (!user.canViewItems()) {
            System.out.println("ACCESS DENIED.");
            return;
        }

        String sql = "SELECT Customer_ID, Customer_Name, Phone_Number, Email, Date_Registered FROM Customers";

        try (Connection conn = Database.connect();
        Statement stmt = conn.createStatement();
        ResultSet rs = stmt.executeQuery(sql)) {

            System.out.println("\n--- REGISTERED CUSTOMERS ---");
            while (rs.next()) {
                System.out.printf("%s | %s | Phone: %s | Email: %s | Joined: %s%n",
                    rs.getString("Customer_ID"),
                    rs.getString("Customer_Name"),
                    rs.getString("Phone_Number"),
                    rs.getString("Email"),
                    rs.getString("Date_Registered")
                );
            }
            System.out.println("----------------------------");

        } catch (SQLException e) {
            System.out.println("Error viewing customers: " + e.getMessage());
        }
    }

// 14. SALES & CUSTOMER HISTORY //
    public static void viewSalesHistory(UserSession user, String phoneFilter) {
        if (!user.canViewSalesHistory()) {
            System.out.println("ACCESS DENIED: Only Admin and Store Manager can view sales history.");
            return;
        }

        boolean hasFilter = phoneFilter != null && !phoneFilter.trim().isEmpty();
        String sql = """
            SELECT s.Sale_ID, s.Sale_DateTime, COALESCE(c.Customer_Name, 'Walk-in') AS Customer_Name,
            COALESCE(c.Phone_Number, '-') AS Phone, u.Username AS Cashier,
            p.Product_Name, si.Batch_ID, si.Quantity_Sold, si.Line_Total_EGP, s.Payment_Method
            FROM Sales s
            LEFT JOIN Customers c ON s.Customer_ID = c.Customer_ID
            JOIN Users u ON s.User_ID = u.User_ID
            JOIN Sale_Items si ON s.Sale_ID = si.Sale_ID
            JOIN Products p ON si.Product_ID = p.Product_ID
            """ + (hasFilter ? " WHERE c.Phone_Number = ? " : "") + """
            ORDER BY s.Sale_DateTime DESC, s.Sale_ID
            """;

        try (Connection conn = Database.connect();
        PreparedStatement pstmt = conn.prepareStatement(sql)) {

            if (hasFilter) {
                pstmt.setString(1, phoneFilter.trim());
            }

            ResultSet rs = pstmt.executeQuery();
            System.out.println("\n=== SALES & CUSTOMER ORDER HISTORY ===");
            boolean found = false;

            while (rs.next()) {
                found = true;
                System.out.printf("[%s] %s | Customer: %s (%s) | Item: %d x %s (Batch %s) = %.2f EGP | %s | Cashier: %s%n",
                    rs.getString("Sale_ID"),
                    rs.getString("Sale_DateTime"),
                    rs.getString("Customer_Name"),
                    rs.getString("Phone"),
                    rs.getInt("Quantity_Sold"),
                    rs.getString("Product_Name"),
                    rs.getString("Batch_ID"),
                    rs.getDouble("Line_Total_EGP"),
                    rs.getString("Payment_Method"),
                    rs.getString("Cashier")
                );
            }

            if (!found) {
                System.out.println("No sales records found.");
            }
            System.out.println("======================================");

        } catch (SQLException e) {
            System.out.println("Error loading sales history: " + e.getMessage());
        }
    }

// 15. REGISTER A NEW CUSTOMER IN DATABASE//
    public static void addCustomer(UserSession user, String customerId, String name, String phone, String email) {
        if (!user.canSellItems() && !user.isAdmin()) {
            System.out.println("ACCESS DENIED: You do not have permission to register customers.");
            return;
        }

        String sql = """
            INSERT INTO Customers (Customer_ID, Customer_Name, Phone_Number, Email, Date_Registered)
            VALUES (?, ?, ?, ?, ?)
            """;

        try (Connection conn = Database.connect();
        PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, customerId.trim().toUpperCase());
            pstmt.setString(2, name.trim());
            pstmt.setString(3, phone.trim());
            pstmt.setString(4, email.isEmpty() ? null : email.trim());
            pstmt.setString(5, LocalDate.now().toString());

            pstmt.executeUpdate();
            System.out.println("SUCCESS: Customer '" + name.trim() + "' registered with ID: " + customerId.trim().toUpperCase());

        } catch (SQLException e) {
            System.out.println("Error adding customer (ID or Phone may already exist): " + e.getMessage());
        }
    }

// 16. SALES & INVENTORY REPORT //
    public static void generateReports(UserSession user) {
        if (!user.canViewSalesHistory()) {
            System.out.println("ACCESS DENIED: Only Admin and Store Manager can generate reports.");
            return;
        }

        try (Connection conn = Database.connect();
        Statement stmt = conn.createStatement()) {

            System.out.println("\n==============================================");
            System.out.println("       STORE SALES & INVENTORY REPORT         ");
            System.out.println("==============================================");

            // 1. Sales Summary (Total Orders, Total Revenue, Cash vs Card)
            String salesSummarySql = """
                SELECT COUNT(Sale_ID) AS Total_Orders,
                COALESCE(SUM(Sale_Total_EGP), 0) AS Total_Revenue
                FROM Sales
                """;
            try (ResultSet rs = stmt.executeQuery(salesSummarySql)) {
                if (rs.next()) {
                    System.out.println("\n[1] SALES PERFORMANCE:");
                    System.out.println("  - Total Completed Orders : " + rs.getInt("Total_Orders"));
                    System.out.printf("  - Total Revenue          : %.2f EGP%n", rs.getDouble("Total_Revenue"));
                }
            }

            // 2. Top-Selling Product
            String topProductSql = """
                SELECT p.Product_Name, SUM(si.Quantity_Sold) AS Units_Sold, SUM(si.Line_Total_EGP) AS Revenue
                FROM Sale_Items si
                JOIN Products p ON si.Product_ID = p.Product_ID
                GROUP BY p.Product_ID, p.Product_Name
                ORDER BY Units_Sold DESC
                LIMIT 1
                """;
            try (ResultSet rs = stmt.executeQuery(topProductSql)) {
                if (rs.next()) {
                    System.out.printf("  - Best-Selling Product   : %s (%d units | %.2f EGP)%n",
                        rs.getString("Product_Name"),
                        rs.getInt("Units_Sold"),
                        rs.getDouble("Revenue"));
                }
            }

            // 3. Inventory Summary (Total Stock Units, Retail Value, Expired Units)
            String invSummarySql = """
                SELECT COALESCE(SUM(CASE WHEN b.Batch_Status = 'Active' THEN b.Quantity_Remaining ELSE 0 END), 0) AS Active_Units,
                COALESCE(SUM(CASE WHEN b.Batch_Status = 'Active' THEN b.Quantity_Remaining * p.Selling_Price_EGP ELSE 0 END), 0) AS Retail_Value,
                COALESCE(SUM(CASE WHEN b.Batch_Status = 'Expired' THEN b.Quantity_Remaining ELSE 0 END), 0) AS Expired_Units
                FROM Batches b
                JOIN Products p ON b.Product_ID = p.Product_ID
                """;
            try (ResultSet rs = stmt.executeQuery(invSummarySql)) {
                if (rs.next()) {
                    System.out.println("\n[2] INVENTORY SUMMARY:");
                    System.out.println("  - Active Sellable Units  : " + rs.getInt("Active_Units") + " units");
                    System.out.printf("  - Total Retail Value     : %.2f EGP%n", rs.getDouble("Retail_Value"));
                    System.out.println("  - Expired Stock on Hand  : " + rs.getInt("Expired_Units") + " units");
                }
            }

            System.out.println("==============================================\n");

        } catch (SQLException e) {
            System.out.println("Error generating report: " + e.getMessage());
        }
    }

}