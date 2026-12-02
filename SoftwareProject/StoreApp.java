package SoftwareProject;
import java.util.Scanner;

public class StoreApp {
    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);

        while (true) {
            System.out.println("\n=== MAKEUP STORE SYSTEM ===");
            System.out.println("1. Login");
            System.out.println("2. Exit Application");
            System.out.print("Choose an option: ");
            String startChoice = scanner.nextLine().trim();

            if ("2".equals(startChoice)) {
                System.out.println("Closing system. Goodbye!");
                break;
            } else if (!"1".equals(startChoice)) {
                System.out.println("Invalid option. Please enter 1 or 2.");
                continue;
            }

            UserSession currentUser = null;
            int sessionTries = 0;

            while (sessionTries < 3 && currentUser == null) {
                System.out.print("\nEnter username: ");
                String username = scanner.nextLine();

                System.out.print("Enter password: ");
                String password = scanner.nextLine();

                currentUser = StoreService.login(username, password);
                sessionTries++;

                if (currentUser == null && sessionTries < 3) {
                    System.out.println("Session tries left: " + (3 - sessionTries));
                }
            }

            if (currentUser == null) {
                System.out.println("Returning to main menu...");
                continue;
            }

            currentUser.printPermissionsBanner();

            while (true) {
                System.out.println("\n--- MENU (" + currentUser.getUsername() + " - " + currentUser.getRole() + ") ---");
                if (currentUser.canViewItems()) {System.out.println("1. Search Product (Name / Brand / Category / ID)");}
                if (currentUser.canViewItems())    { System.out.println("2. View Items");}
                if (currentUser.canViewItems())    { System.out.println("3. View Batches (Stock & Expiry)");}
                if (currentUser.canSellItems())    { System.out.println("4. [Cashier] Sell Item (POS Checkout)");}
                if (currentUser.canAddItems())      {System.out.println("5. Add Item");}
                if (currentUser.canDeleteItems())   {System.out.println("6. Delete Item");}
                if (currentUser.canManageUsers()) { 
                    System.out.println("7. [Admin] View All Users"); 
                    System.out.println("8. [Admin] Add New User");
                }
                
                
                if (currentUser.canCheckLowStock()) {System.out.println("9. [Stock] Check Low Stock Alerts");}
                System.out.println("10. Logout (Exit Account)");
                System.out.println("11. Close Entire Program");
                System.out.print("Choose an option: ");

                String choice = scanner.nextLine().trim();

                if ("1".equals(choice)) {
                    StoreService.viewItems(currentUser);

                } else if ("2".equals(choice)) {
                    StoreService.viewBatches(currentUser);

                } else if ("3".equals(choice)) {
                    if (!currentUser.canSellItems()) {
                        System.out.println("ACCESS DENIED: Only Employee or Store Manager can sell items.");
                        continue;
                    } 
                    System.out.print("New Sale ID (e.g. S003): ");
                    String saleId = scanner.nextLine();
                    System.out.print("New Sale Item ID (e.g. SI005): ");
                    String saleItemId = scanner.nextLine();
                    System.out.print("Customer ID (e.g. C001, or press Enter for walk-in): ");
                    String custId = scanner.nextLine();
                    System.out.print("Enter Product Code (Product_ID): ");
                    int prodId = Integer.parseInt(scanner.nextLine().trim());
                    System.out.print("Enter Batch Code (Batch_ID, e.g. B001): ");
                    String batchId = scanner.nextLine();
                    System.out.print("Quantity to Sell: ");
                    int qty = Integer.parseInt(scanner.nextLine().trim());
                    System.out.print("Payment Method (Cash / Card): ");
                    String payMethod = scanner.nextLine();

                    StoreService.processSale(currentUser, saleId, saleItemId, custId, prodId, batchId, qty, payMethod);

                } else if ("4".equals(choice)) {
                    if (!currentUser.canAddItems()) {
                        System.out.println("ACCESS DENIED: You do not have Add permission.");
                        continue;
                    }
                    System.out.print("Product ID: ");
                    int id = Integer.parseInt(scanner.nextLine().trim());
                    System.out.print("Product Name: ");
                    String name = scanner.nextLine();
                    System.out.print("Brand: ");
                    String brand = scanner.nextLine();
                    System.out.print("Category: ");
                    String category = scanner.nextLine();
                    System.out.print("Selling Price (EGP): ");
                    double price = Double.parseDouble(scanner.nextLine().trim());
                    System.out.print("Minimum Stock: ");
                    int minStock = Integer.parseInt(scanner.nextLine().trim());

                    StoreService.addItem(currentUser, id, name, brand, category, price, minStock);

                } else if ("5".equals(choice)) {
                    if (!currentUser.canDeleteItems()) {
                        System.out.println("ACCESS DENIED: You do not have Delete permission.");
                        continue;
                    }
                    System.out.print("Enter Product ID to delete: ");
                    int id = Integer.parseInt(scanner.nextLine().trim());
                    StoreService.deleteItem(currentUser, id);

                } else if ("6".equals(choice)) {
                    StoreService.viewUsers(currentUser);

                } else if ("7".equals(choice)) {
                    if (!currentUser.canManageUsers()) {
                        System.out.println("ACCESS DENIED: Only Admin can add users.");
                        continue;
                    }
                    System.out.print("New User ID (e.g. U006): ");
                    String uId = scanner.nextLine().trim();
                    System.out.print("Username: ");
                    String uName = scanner.nextLine().trim();
                    System.out.print("Password: ");
                    String uPass = scanner.nextLine();
                    System.out.print("Role (Admin / Store Manager / Stock Manager / Employee): ");
                    String uRole = scanner.nextLine().trim();
                    System.out.print("Access Level (Full Access / Read & Write / Read): ");
                    String uAccess = scanner.nextLine().trim();
                    System.out.print("Read permission (Yes/No): ");
                    String r = scanner.nextLine().trim();
                    System.out.print("Write permission (Yes/No): ");
                    String w = scanner.nextLine().trim();
                    System.out.print("Delete permission (Yes/No): ");
                    String d = scanner.nextLine().trim();
                    System.out.print("Manage Users permission (Yes/No): ");
                    String m = scanner.nextLine().trim();

                    StoreService.addUser(currentUser, uId, uName, uPass, uRole, uAccess, r, w, d, m);

                } else if ("8".equals(choice)) {
                    StoreService.viewLowStock(currentUser);

                } else if ("9".equals(choice)) {
                    System.out.println("Logged out of " + currentUser.getUsername() + "'s account.");
                    currentUser = null;
                    break;

                } else if ("10".equals(choice)) {
                    System.out.println("Closing system. Goodbye!");
                    scanner.close();
                    return;

                } else {
                    System.out.println("Invalid option.");
                }
            }
        }
        scanner.close();
    }
}
