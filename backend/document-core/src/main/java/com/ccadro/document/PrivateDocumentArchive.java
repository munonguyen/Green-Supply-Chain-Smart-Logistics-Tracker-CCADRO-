package com.ccadro.document;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;

/** Upload after commit, with a recoverable lease. Never publish a public Cloudinary upload URL. */
public class PrivateDocumentArchive {
  private static final Logger log = LoggerFactory.getLogger(PrivateDocumentArchive.class);
  private final JdbcTemplate jdbc;
  private final TransactionTemplate transactions;
  private final Cloudinary cloud;

  public PrivateDocumentArchive(
      JdbcTemplate jdbc, TransactionTemplate transactions, Cloudinary cloud) {
    this.jdbc = jdbc;
    this.transactions = transactions;
    this.cloud = cloud;
  }

  public void enqueue(byte[] bytes) {
    if (cloud == null)
      return; // Explicit database storage mode; existing private BLOB is authoritative.
    if (!org.springframework.transaction.support.TransactionSynchronizationManager
        .isActualTransactionActive())
      throw new IllegalStateException("Document archive must join the document transaction");
    jdbc.update(
        "INSERT INTO private_document_archive(sha256,document_bytes) VALUES(?,?) ON DUPLICATE KEY"
            + " UPDATE sha256=private_document_archive.sha256",
        DocumentTickets.sha256(bytes),
        bytes);
  }

  @Scheduled(fixedDelayString = "${ccadro.documents.archive-delay-ms:5000}")
  public void relay() {
    if (cloud == null) return;
    String lease = UUID.randomUUID().toString();
    var work =
        transactions.execute(
            status -> {
              jdbc.update(
                  "UPDATE private_document_archive SET"
                      + " status='PENDING',lease_token=NULL,lease_until=NULL WHERE"
                      + " status='PROCESSING' AND lease_until < UTC_TIMESTAMP(6)");
              var rows =
                  jdbc.queryForList(
                      "SELECT sha256,document_bytes FROM private_document_archive WHERE"
                          + " status='PENDING' AND available_at<=UTC_TIMESTAMP(6) ORDER BY"
                          + " available_at LIMIT 1 FOR UPDATE SKIP LOCKED");
              if (rows.isEmpty()) return null;
              var row = rows.get(0);
              jdbc.update(
                  "UPDATE private_document_archive SET"
                      + " status='PROCESSING',lease_token=?,lease_until=UTC_TIMESTAMP(6)+INTERVAL"
                      + " 60 SECOND,attempts=attempts+1 WHERE sha256=?",
                  lease,
                  row.get("sha256"));
              return row;
            });
    if (work == null) return;
    String hash = work.get("sha256").toString(), publicId = "verdant/private/" + hash;
    try {
      var result =
          cloud
              .uploader()
              .upload(
                  work.get("document_bytes"),
                  ObjectUtils.asMap(
                      "resource_type",
                      "raw",
                      "type",
                      "authenticated",
                      "public_id",
                      publicId,
                      "overwrite",
                      false,
                      "unique_filename",
                      false,
                      "timeout",
                      20000));
      if (!publicId.equals(result.get("public_id")) || !"authenticated".equals(result.get("type")))
        throw new IllegalStateException("Provider did not confirm authenticated storage");
      jdbc.update(
          "UPDATE private_document_archive SET"
              + " status='ARCHIVED',public_id=?,archived_at=UTC_TIMESTAMP(6),lease_token=NULL,lease_until=NULL"
              + " WHERE sha256=? AND lease_token=?",
          publicId,
          hash,
          lease);
    } catch (Exception failure) {
      // Never log provider exception bodies: they may contain signed URLs or account details.
      log.warn(
          "document.archive.failed document={} error_type={}",
          hash,
          failure.getClass().getSimpleName());
      jdbc.update(
          "UPDATE private_document_archive SET"
              + " status=IF(attempts>=10,'FAILED','PENDING'),available_at=UTC_TIMESTAMP(6)+INTERVAL"
              + " 60 SECOND,lease_token=NULL,lease_until=NULL WHERE sha256=? AND lease_token=?",
          hash,
          lease);
    }
  }
}
