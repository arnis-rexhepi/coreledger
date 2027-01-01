package dev.coreledger.ledger.admin;

import dev.coreledger.ledger.account.AccountDto;
import dev.coreledger.ledger.account.AccountService;
import dev.coreledger.ledger.audit.AuditEntryDto;
import dev.coreledger.ledger.reconciliation.ReconciliationReport;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.security.CurrentUser;
import dev.coreledger.ledger.user.User;
import dev.coreledger.ledger.user.UserDto;
import dev.coreledger.ledger.user.UserRepository;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Anyone can enter the public demo as the shared demo staff member, so that account must not see
 * the private details of people who signed up for real. It still sees the demo customers in full,
 * so the staff tools can be shown off. Real staff always see everything.
 */
@Component
public class StaffPrivacy {

    static final String HIDDEN = "•••";

    // Free text that people type and that can end up inside event payloads.
    private static final Set<String> FREE_TEXT_FIELDS = Set.of("description", "accountName", "note", "reason");

    private final CurrentUser currentUser;
    private final UserRepository users;
    /** How a reconciliation run started by a staff member records who started it: this, then their email. */
    static final String STAFF_TRIGGER = "staff: ";

    private final JsonMapper jsonMapper;

    public StaffPrivacy(CurrentUser currentUser, UserRepository users, JsonMapper jsonMapper) {
        this.currentUser = currentUser;
        this.users = users;
        this.jsonMapper = jsonMapper;
    }

    /** What the signed-in staff member may see. Only the demo staff account gets a masked view. */
    public View view() {
        AuthenticatedUser me = currentUser.require();
        if (!me.isStaff() || !users.isDemo(me.id())) {
            return View.EVERYTHING;
        }
        Map<UUID, String> demoUsers = users.findByDemoTrue().stream()
                .collect(Collectors.toMap(User::getId, user -> user.getEmail().toLowerCase(Locale.ROOT)));
        return new View(true, Set.copyOf(demoUsers.keySet()), Set.copyOf(demoUsers.values()));
    }

    /** An event payload, with typed-in text hidden unless the event only concerns demo customers. */
    public String eventPayload(View view, String payload) {
        if (!view.masked()) {
            return payload;
        }
        try {
            JsonNode tree = jsonMapper.readTree(payload);
            List<JsonNode> owners = tree.findValues("customerId");
            boolean onlyDemo =
                    !owners.isEmpty() && owners.stream().allMatch(owner -> view.showsInFull(parseId(owner.asString())));
            if (onlyDemo) {
                return payload;
            }
            hideFreeText(tree);
            return jsonMapper.writeValueAsString(tree);
        } catch (JacksonException e) {
            return "{}";
        }
    }

    /** "maria.k@gmail.com" becomes "m•••@g•••.com", which can't be read back or searched for. */
    static @Nullable String maskEmail(@Nullable String email) {
        if (email == null || email.isBlank()) {
            return email;
        }
        int at = email.indexOf('@');
        if (at < 1) {
            return HIDDEN;
        }
        String domain = email.substring(at + 1);
        int dot = domain.lastIndexOf('.');
        String maskedDomain = dot > 0 ? domain.charAt(0) + HIDDEN + domain.substring(dot) : HIDDEN;
        return email.charAt(0) + HIDDEN + "@" + maskedDomain;
    }

    private static void hideFreeText(JsonNode node) {
        if (node instanceof ObjectNode object) {
            for (String field : FREE_TEXT_FIELDS) {
                JsonNode value = object.get(field);
                if (value != null && value.isString() && !value.asString().isEmpty()) {
                    object.put(field, HIDDEN);
                }
            }
        }
        node.forEach(StaffPrivacy::hideFreeText);
    }

    private static @Nullable UUID parseId(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * One staff member's view of the bank. When {@code masked} is set, only the listed demo users are
     * shown in full; everyone else is reduced to a first name and initial and a masked email.
     */
    public record View(boolean masked, Set<UUID> demoUserIds, Set<String> demoEmails) {

        static final View EVERYTHING = new View(false, Set.of(), Set.of());

        /** Whether this viewer may see a user's own details. Unknown users count as private. */
        public boolean showsInFull(@Nullable UUID userId) {
            return !masked || (userId != null && demoUserIds.contains(userId));
        }

        public UserDto user(UserDto user) {
            if (showsInFull(user.id())) {
                return user;
            }
            return new UserDto(
                    user.id(),
                    maskEmail(user.email()),
                    AccountService.shortenName(user.fullName()),
                    user.role(),
                    user.twoFactorEnabled(),
                    user.demo(),
                    user.createdAt());
        }

        /** An account's own name ("Savings for Lisbon") is typed by its owner, so it is replaced. */
        public AccountDto account(AccountDto account) {
            if (showsInFull(account.customerId())) {
                return account;
            }
            return new AccountDto(
                    account.id(),
                    account.accountNumber(),
                    account.currency() + " account",
                    account.currency(),
                    account.status(),
                    account.statusReason(),
                    account.balance(),
                    account.dailyLimit(),
                    account.availableToday(),
                    account.customerId(),
                    account.createdAt());
        }

        /**
         * IP addresses are never shown to the demo staff account, because every visitor of the demo
         * leaves theirs in the log. Real users also lose their email and the entry's details.
         */
        public AuditEntryDto auditEntry(AuditEntryDto entry) {
            if (!masked) {
                return entry;
            }
            boolean actorVisible = showsInFull(entry.actorId());
            return new AuditEntryDto(
                    entry.id(),
                    entry.occurredAt(),
                    entry.actorId(),
                    actorVisible ? entry.actorEmail() : maskEmail(entry.actorEmail()),
                    entry.actorRole(),
                    entry.action(),
                    entry.targetType(),
                    entry.targetId(),
                    actorVisible ? entry.details() : null,
                    null);
        }

        /** A reconciliation run started by real staff names them by email, which is masked here. */
        public @Nullable ReconciliationReport reconciliation(@Nullable ReconciliationReport report) {
            if (!masked
                    || report == null
                    || report.triggeredBy() == null
                    || !report.triggeredBy().startsWith(STAFF_TRIGGER)) {
                return report;
            }
            String email = report.triggeredBy().substring(STAFF_TRIGGER.length());
            if (demoEmails.contains(email.toLowerCase(Locale.ROOT))) {
                return report;
            }
            return new ReconciliationReport(
                    report.id(),
                    report.startedAt(),
                    report.finishedAt(),
                    report.status(),
                    report.entriesChecked(),
                    report.accountsChecked(),
                    report.currencyTotals(),
                    report.mismatches(),
                    STAFF_TRIGGER + maskEmail(email));
        }
    }
}
