package banking;

public class CustomerService {
    private final TokenGenerator tokenGenerator;

    public CustomerService(TokenGenerator tokenGenerator) {
        this.tokenGenerator = tokenGenerator;
    }

    public Customer createCustomer(String name, CustomerType type, ServiceType serviceType, int priority) throws IllegalArgumentException {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Customer name cannot be empty");
        }
        if (type == null || serviceType == null) {
            throw new IllegalArgumentException("Customer type and service type are required");
        }
        
        // Priority validations
        int validatedPriority = priority;
        if (type == CustomerType.VIP) {
            if (validatedPriority < 1 || validatedPriority > 3) {
                validatedPriority = 1; // Default to lowest VIP priority if invalid
            }
        } else {
            validatedPriority = 0; // Normal customers don't have priority weights
        }

        String token = tokenGenerator.generateToken(type);
        return new Customer(token, name, type, serviceType, validatedPriority);
    }
}
