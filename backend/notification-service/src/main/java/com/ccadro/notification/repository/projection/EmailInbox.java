package com.ccadro.notification.repository.projection;

public enum EmailInbox {
    CONTRACT("contract_mail_inbox", "id"),
    PAYMENT("payment_email_inbox", "event_id");
    public final String table;
    public final String key;

    EmailInbox(String table, String key) {
        this.table = table;
        this.key = key;
    }
}
