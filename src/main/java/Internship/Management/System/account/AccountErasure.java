package Internship.Management.System.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Committed work to finish after the account and its documents have lost access. */
@Entity
@Table(name = "account_erasures")
class AccountErasure {
    @Id
    @Column(name = "account_id")
    private UUID accountId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "storage_keys", nullable = false)
    private List<String> storageKeys;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "recipient_ids", nullable = false)
    private List<UUID> recipientIds;

    protected AccountErasure() { }

    AccountErasure(UUID accountId, List<String> storageKeys, List<UUID> recipientIds) {
        this.accountId = accountId;
        this.storageKeys = List.copyOf(storageKeys);
        this.recipientIds = List.copyOf(recipientIds);
    }

    List<String> storageKeys() {
        return storageKeys;
    }

    List<UUID> recipientIds() { return recipientIds; }
}
