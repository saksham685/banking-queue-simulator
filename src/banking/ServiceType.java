package banking;

public enum ServiceType {
    DEPOSIT("Cash/Cheque Deposit"),
    WITHDRAWAL("Cash Withdrawal"),
    LOAN_INQUIRY("Loan Inquiry"),
    ACCOUNT_OPENING("Account Opening"),
    OTHER("General Enquiry");

    private final String displayName;

    ServiceType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
