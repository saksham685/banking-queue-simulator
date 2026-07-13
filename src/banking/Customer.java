package banking;

public class Customer implements Comparable<Customer> {
    private final String token;
    private final String name;
    private final CustomerType type;
    private final ServiceType serviceType;
    private final long arrivalTime;
    private final int priority; // 1 = Low, 2 = Medium, 3 = High

    public Customer(String token, String name, CustomerType type, ServiceType serviceType, int priority) {
        this.token = token;
        this.name = name;
        this.type = type;
        this.serviceType = serviceType;
        this.arrivalTime = System.currentTimeMillis();
        this.priority = priority;
    }

    public String getToken() { return token; }
    public String getName() { return name; }
    public CustomerType getType() { return type; }
    public ServiceType getServiceType() { return serviceType; }
    public long getArrivalTime() { return arrivalTime; }
    public int getPriority() { return priority; }

    @Override
    public int compareTo(Customer other) {
        // Higher priority value comes first
        if (this.priority != other.priority) {
            return Integer.compare(other.priority, this.priority);
        }
        // If priorities are equal, follow FIFO (earlier arrival time comes first)
        return Long.compare(this.arrivalTime, other.arrivalTime);
    }
}
