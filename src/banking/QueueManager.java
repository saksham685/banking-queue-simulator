package banking;

import java.util.*;

public class QueueManager {
    private final VIPQueueManager vipQueueManager;
    private final Queue<Customer> normalQueue;
    private final List<Customer> servedHistory;
    private final List<Teller> tellers;
    private final TokenGenerator tokenGenerator;
    private final CustomerService customerService;

    public QueueManager() {
        this.vipQueueManager = new VIPQueueManager();
        this.normalQueue = new LinkedList<>();
        this.servedHistory = new ArrayList<>();
        this.tellers = new ArrayList<>();
        this.tokenGenerator = new TokenGenerator();
        this.customerService = new CustomerService(tokenGenerator);

        // Initialize 3 banking counters
        tellers.add(new Teller(1, "Counter 1 (Regular)", CustomerType.NORMAL));
        tellers.add(new Teller(2, "Counter 2 (Regular)", CustomerType.NORMAL));
        tellers.add(new Teller(3, "Counter 3 (VIP & Priority)", CustomerType.VIP));
    }

    public synchronized Customer addCustomer(String name, CustomerType type, ServiceType serviceType, int priority) {
        // Delegates creation and validation to CustomerService
        Customer customer = customerService.createCustomer(name, type, serviceType, priority);
        if (type == CustomerType.VIP) {
            vipQueueManager.add(customer);
        } else {
            normalQueue.add(customer);
        }
        return customer;
    }

    public synchronized Customer serveCustomerAtTeller(int tellerId) throws QueueEmptyException {
        Teller teller = null;
        for (Teller t : tellers) {
            if (t.getId() == tellerId) {
                teller = t;
                break;
            }
        }
        if (teller == null) return null;

        // If teller is currently serving someone, move that customer to history first
        if (!teller.isIdle()) {
            Customer prev = teller.getCurrentCustomer();
            if (prev != null) {
                servedHistory.add(0, prev); // Add to the front of history
                if (servedHistory.size() > 30) {
                    servedHistory.remove(servedHistory.size() - 1);
                }
            }
            teller.clear();
        }

        // Check if queues are empty, throw custom Exception
        if (vipQueueManager.isEmpty() && normalQueue.isEmpty()) {
            throw new QueueEmptyException("No customers waiting in both VIP and Regular queues.");
        }

        Customer next = null;
        // Priority Queue (VIPs) gets served first, then Regular FIFO queue
        if (!vipQueueManager.isEmpty()) {
            next = vipQueueManager.poll();
        } else if (!normalQueue.isEmpty()) {
            next = normalQueue.poll();
        }

        if (next != null) {
            teller.serveCustomer(next);
        }
        return next;
    }

    public synchronized boolean completeTellerService(int tellerId) {
        for (Teller t : tellers) {
            if (t.getId() == tellerId) {
                if (!t.isIdle()) {
                    Customer prev = t.getCurrentCustomer();
                    if (prev != null) {
                        servedHistory.add(0, prev);
                        if (servedHistory.size() > 30) {
                            servedHistory.remove(servedHistory.size() - 1);
                        }
                    }
                    t.clear();
                    return true;
                }
            }
        }
        return false;
    }

    public synchronized Customer searchCustomer(String token) throws CustomerNotFoundException {
        token = token.trim().toUpperCase();
        
        // Look in VIP Queue
        for (Customer c : vipQueueManager.getSortedList()) {
            if (c.getToken().equals(token)) {
                return c;
            }
        }
        // Look in Normal Queue
        for (Customer c : normalQueue) {
            if (c.getToken().equals(token)) {
                return c;
            }
        }
        // Look in Tellers
        for (Teller t : tellers) {
            if (!t.isIdle() && t.getCurrentCustomer().getToken().equals(token)) {
                return t.getCurrentCustomer();
            }
        }
        
        throw new CustomerNotFoundException("Customer with token " + token + " was not found in the active directory.");
    }

    public synchronized SearchResult getCustomerStatus(String token) throws CustomerNotFoundException {
        token = token.trim().toUpperCase();
        
        // 1. Check if currently serving at any teller
        for (Teller t : tellers) {
            if (!t.isIdle() && t.getCurrentCustomer().getToken().equals(token)) {
                return new SearchResult(t.getCurrentCustomer(), "Serving at " + t.getName(), 0, 0);
            }
        }

        // 2. Check VIP Queue
        List<Customer> sortedVips = vipQueueManager.getSortedList();
        for (int i = 0; i < sortedVips.size(); i++) {
            Customer c = sortedVips.get(i);
            if (c.getToken().equals(token)) {
                int position = i + 1;
                int estWait = position * 3; // Estimate 3 minutes per VIP
                return new SearchResult(c, "Waiting (VIP Queue)", position, estWait);
            }
        }

        // 3. Check Normal Queue
        List<Customer> normalList = new ArrayList<>(normalQueue);
        for (int i = 0; i < normalList.size(); i++) {
            Customer c = normalList.get(i);
            if (c.getToken().equals(token)) {
                int position = sortedVips.size() + i + 1; // Position is after all VIPs
                int estWait = (sortedVips.size() * 3) + ((i + 1) * 5); // 3 mins per VIP + 5 mins per Normal
                return new SearchResult(c, "Waiting (Regular Queue)", position, estWait);
            }
        }

        // 4. Check history
        for (Customer c : servedHistory) {
            if (c.getToken().equals(token)) {
                return new SearchResult(c, "Completed Service", -1, 0);
            }
        }

        throw new CustomerNotFoundException("Token ID \"" + token + "\" is not registered in the system.");
    }

    public synchronized void removeCustomer(String token) throws CustomerNotFoundException {
        token = token.trim().toUpperCase();
        
        // Try removing from VIP queue
        for (Customer c : vipQueueManager.getSortedList()) {
            if (c.getToken().equals(token)) {
                vipQueueManager.remove(c);
                return;
            }
        }

        // Try removing from Normal queue
        for (Customer c : normalQueue) {
            if (c.getToken().equals(token)) {
                normalQueue.remove(c);
                return;
            }
        }
        
        throw new CustomerNotFoundException("Cannot remove client: Token ID \"" + token + "\" was not found.");
    }

    public synchronized int getWaitingCount() {
        return vipQueueManager.size() + normalQueue.size();
    }

    public synchronized int getVipCount() {
        return vipQueueManager.size();
    }

    public synchronized int getNormalCount() {
        return normalQueue.size();
    }

    public synchronized List<Customer> getSortedVipList() {
        return vipQueueManager.getSortedList();
    }

    public synchronized List<Customer> getNormalList() {
        return new ArrayList<>(normalQueue);
    }

    public synchronized List<Customer> getServedHistory() {
        return new ArrayList<>(servedHistory);
    }

    public synchronized List<Teller> getTellers() {
        return new ArrayList<>(tellers);
    }

    public static class SearchResult {
        public Customer customer;
        public String status;
        public int position;
        public int estimatedWaitTimeMin;

        public SearchResult(Customer customer, String status, int position, int estimatedWaitTimeMin) {
            this.customer = customer;
            this.status = status;
            this.position = position;
            this.estimatedWaitTimeMin = estimatedWaitTimeMin;
        }
    }
}
