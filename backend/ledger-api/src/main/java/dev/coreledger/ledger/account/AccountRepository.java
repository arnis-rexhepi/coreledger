package dev.coreledger.ledger.account;

import dev.coreledger.ledger.common.error.ApiException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Database access for accounts. Locking reads live in {@link AccountLocker}. */
public interface AccountRepository extends JpaRepository<Account, UUID> {

    Optional<Account> findByAccountNumber(String accountNumber);

    /**
     * The account if this customer owns it. Anyone else gets the same 404 as for an account that
     * doesn't exist, so nobody can probe for accounts that aren't theirs.
     */
    default Account requireOwned(UUID accountId, UUID ownerId) {
        return findById(accountId)
                .filter(account -> account.isOwnedBy(ownerId))
                .orElseThrow(() -> ApiException.notFound("Account"));
    }

    /** A customer account by its number, typed with or without spaces, or a 404 that names {@code what}. */
    default Account requireCustomerAccount(String accountNumber, String what) {
        return AccountNumbers.normalize(accountNumber)
                .flatMap(this::findByAccountNumber)
                .filter(account -> account.getKind() == AccountKind.CUSTOMER)
                .orElseThrow(() -> ApiException.notFound(what));
    }

    /** A customer's accounts, oldest first. Ids are time-ordered, so they break ties between accounts opened together. */
    List<Account> findByCustomerIdOrderByCreatedAtAscIdAsc(UUID customerId);

    @Query("select a from Account a where a.kind = dev.coreledger.ledger.account.AccountKind.SYSTEM"
            + " and a.systemRole = :role and a.currency = :currency")
    Optional<Account> findSystemAccount(@Param("role") SystemRole role, @Param("currency") String currency);

    long countByKind(AccountKind kind);

    /** Total customer money held per currency, for the staff dashboard. */
    @Query("""
            select a.currency as currency, sum(a.balanceMinor) as totalMinor
            from Account a
            where a.kind = dev.coreledger.ledger.account.AccountKind.CUSTOMER
            group by a.currency order by a.currency
            """)
    List<CurrencyTotal> customerTotalsByCurrency();

    /** Result row of {@link #customerTotalsByCurrency()}. */
    interface CurrencyTotal {
        String getCurrency();

        Long getTotalMinor();
    }
}
