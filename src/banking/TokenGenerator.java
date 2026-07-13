package banking;

public class TokenGenerator {
    private int vipCounter = 1;
    private int normalCounter = 101;

    public synchronized String generateToken(CustomerType type) {
        if (type == CustomerType.VIP) {
            return String.format("V%03d", vipCounter++);
        } else {
            return String.format("N%03d", normalCounter++);
        }
    }

    public synchronized void reset() {
        vipCounter = 1;
        normalCounter = 101;
    }
}
