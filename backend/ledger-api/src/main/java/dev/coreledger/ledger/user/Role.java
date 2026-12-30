package dev.coreledger.ledger.user;

/** What a signed-in user may do. */
public enum Role {
    /** A bank customer: sees and moves only their own money. */
    CUSTOMER,
    /** Bank staff who review held payments and look up customers, but can't change accounts. */
    OPERATOR,
    /** Bank staff who can also freeze, close and change limits on accounts. */
    ADMIN;

    /** True for every kind of bank staff. */
    public boolean isStaff() {
        return this != CUSTOMER;
    }
}
