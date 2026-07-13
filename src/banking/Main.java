package banking;

import java.io.IOException;

public class Main {
    public static void main(String[] args) {
        System.out.println("=============================================");
        System.out.println("  APEX TRUST BANKING QUEUE SIMULATOR         ");
        System.out.println("=============================================");
        System.out.println("Initializing system state...");
        
        QueueManager queueManager = new QueueManager();
        
        // Add some realistic mock customers so the simulator starts alive
        queueManager.addCustomer("Elena Rostova", CustomerType.VIP, ServiceType.LOAN_INQUIRY, 3); // High Priority VIP (V001)
        queueManager.addCustomer("Marcus Sterling", CustomerType.VIP, ServiceType.ACCOUNT_OPENING, 2); // Medium Priority VIP (V002)
        queueManager.addCustomer("Amit Patel", CustomerType.NORMAL, ServiceType.DEPOSIT, 0); // Regular Customer (N101)
        queueManager.addCustomer("Sarah Jenkins", CustomerType.NORMAL, ServiceType.WITHDRAWAL, 0); // Regular Customer (N102)
        queueManager.addCustomer("Kenji Tanaka", CustomerType.NORMAL, ServiceType.OTHER, 0); // Regular Customer (N103)
        queueManager.addCustomer("Sophia Al-Jamil", CustomerType.VIP, ServiceType.DEPOSIT, 1); // Low Priority VIP (V003)
        queueManager.addCustomer("David Kim", CustomerType.NORMAL, ServiceType.LOAN_INQUIRY, 0); // Regular Customer (N104)
        
        // Populate active teller counters immediately
        // Note: VIPs are served first. V001 (Elena) and V002 (Marcus) will be served.
        try {
            queueManager.serveCustomerAtTeller(1); // Serves V001 (Elena)
            queueManager.serveCustomerAtTeller(3); // Serves V002 (Marcus)
        } catch (banking.QueueEmptyException ex) {
            System.out.println("Queue was empty during initial counter setup: " + ex.getMessage());
        }
        
        int port = 8080;
        String envPort = System.getenv("PORT");
        if (envPort != null && !envPort.isEmpty()) {
            try {
                port = Integer.parseInt(envPort);
            } catch (NumberFormatException e) {
                System.out.println("Invalid PORT env variable, defaulting to 8080");
            }
        }
        try {
            BankingHttpServer server = new BankingHttpServer(port, queueManager);
            server.start();
            
            // Add JVM shutdown hook to close server sockets cleanly
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                System.out.println("Shutting down simulator server...");
                server.stop();
                System.out.println("Server stopped cleanly.");
            }));
            
        } catch (IOException e) {
            System.err.println("Fatal: Failed to start HTTP server on port " + port + ": " + e.getMessage());
            e.printStackTrace();
        }
    }
}
