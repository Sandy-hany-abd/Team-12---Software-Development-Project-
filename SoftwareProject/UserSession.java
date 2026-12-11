package SoftwareProject;

public class UserSession {
    private String userId;
    private String username;
    private String role;
    private String accessLevel;
    private boolean canRead;
    private boolean canWrite;
    private boolean canDelete;
    private boolean canManageUsers;

    public UserSession(String userId, String username, String role, String accessLevel,
        String read, String write, String delete, String manageUsers) {
        this.userId = userId;
        this.username = username;
        this.role = role;
        this.accessLevel = accessLevel;
        this.canRead = "Yes".equalsIgnoreCase(read != null ? read.trim() : "");
        this.canWrite = "Yes".equalsIgnoreCase(write != null ? write.trim() : "");
        this.canDelete = "Yes".equalsIgnoreCase(delete != null ? delete.trim() : "");
        this.canManageUsers = "Yes".equalsIgnoreCase(manageUsers != null ? manageUsers.trim() : "");
    }

    public boolean isAdmin() {
        return "Admin".equalsIgnoreCase(role);
    }

    public boolean canViewItems() {
        return isAdmin() || canRead;
    }

    public boolean canAddItems() {
        return isAdmin() || canWrite;
    }

    public boolean canDeleteItems() {
        return isAdmin() || canDelete;
    }

    public boolean canManageUsers() {
        return isAdmin() || canManageUsers;
    }
    public boolean canSellItems() {
        return isAdmin()
                || "Employee".equalsIgnoreCase(role)
                || "Store Manager".equalsIgnoreCase(role);
    }
    public boolean canCheckLowStock() {
        return isAdmin()
                || "Stock Manager".equalsIgnoreCase(role)
                || "Store Manager".equalsIgnoreCase(role);
    }
    
    public boolean canViewSalesHistory() {
        return isAdmin() || "Store Manager".equalsIgnoreCase(role);
    }




    public String getUserId() { return userId; }
    public String getUsername() { return username; }
    public String getRole() { return role; }
    public String getAccessLevel() { return accessLevel; }

    public void printPermissionsBanner() {
        System.out.println("\n==========================================");
        System.out.println("Logged in as: " + username + " | Role: " + role + " (" + accessLevel + ")");
        System.out.println("Permissions -> View: " + (canViewItems() ? "YES" : "NO")
                + " | Add: " + (canAddItems() ? "YES" : "NO")
                + " | Delete: " + (canDeleteItems() ? "YES" : "NO")
                + " | Manage Users: " + (canManageUsers() ? "YES" : "NO"));
        System.out.println("==========================================");
    }
}
