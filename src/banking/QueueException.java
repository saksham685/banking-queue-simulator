package banking;

public class QueueException extends Exception {
    public QueueException(String message) {
        super(message);
    }
}

class QueueEmptyException extends QueueException {
    public QueueEmptyException(String message) {
        super(message);
    }
}

class CustomerNotFoundException extends QueueException {
    public CustomerNotFoundException(String message) {
        super(message);
    }
}
