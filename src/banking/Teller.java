package banking;

public class Teller {
    private final int id;
    private final String name;
    private final CustomerType specialty;
    private Customer currentCustomer;
    private int servedCount;

    public Teller(int id, String name, CustomerType specialty) {
        this.id = id;
        this.name = name;
        this.specialty = specialty;
        this.currentCustomer = null;
        this.servedCount = 0;
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public CustomerType getSpecialty() { return specialty; }
    public Customer getCurrentCustomer() { return currentCustomer; }
    public int getServedCount() { return servedCount; }

    public void serveCustomer(Customer customer) {
        this.currentCustomer = customer;
        if (customer != null) {
            this.servedCount++;
        }
    }

    public void clear() {
        this.currentCustomer = null;
    }

    public boolean isIdle() {
        return this.currentCustomer == null;
    }
}
