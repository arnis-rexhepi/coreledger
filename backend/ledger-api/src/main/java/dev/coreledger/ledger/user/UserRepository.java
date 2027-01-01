package dev.coreledger.ledger.user;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Database access for users. */
public interface UserRepository extends JpaRepository<User, UUID> {

    /** Whether this user is one of the shared demo people, which anyone on the internet can sign in as. */
    default boolean isDemo(UUID userId) {
        return findById(userId).map(User::isDemo).orElse(false);
    }

    @Query("select u from User u where lower(u.email) = lower(:email)")
    Optional<User> findByEmail(@Param("email") String email);

    @Query("select count(u) > 0 from User u where lower(u.email) = lower(:email)")
    boolean existsByEmail(@Param("email") String email);

    /**
     * Customers whose name or email contains {@code search}. With {@code demoOnly}, a search only
     * matches demo users, so nobody can test whether a real person's email or surname is a customer.
     */
    @Query("""
            select u from User u
            where u.role = dev.coreledger.ledger.user.Role.CUSTOMER
              and (:search = ''
                   or ((:demoOnly = false or u.demo = true)
                       and (lower(u.email) like lower(concat('%', :search, '%'))
                            or lower(u.fullName) like lower(concat('%', :search, '%')))))
            """)
    Page<User> searchCustomers(@Param("search") String search, @Param("demoOnly") boolean demoOnly, Pageable pageable);

    /** The shared demo users. */
    List<User> findByDemoTrue();

    long countByRole(Role role);

    /** Flags the given users as shared demo users. Returns how many were changed. */
    @Modifying
    @Query("update User u set u.demo = true where lower(u.email) in :emails and u.demo = false")
    int markDemo(@Param("emails") Collection<String> emails);
}
