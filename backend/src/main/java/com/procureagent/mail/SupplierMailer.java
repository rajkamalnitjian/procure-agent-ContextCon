package com.procureagent.mail;

import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Sends email between the buyer (the agent) and suppliers: RFQs, quotations, negotiation rounds
 * and the purchase order agreement. In the demo the SMTP server is Mailpit, so nothing leaves the machine.
 *
 * Mail is sent after the surrounding transaction commits, on one background thread so the inbox shows
 * messages in the order they happened. A failed send is logged and never breaks the purchase flow.
 */
@Component
public class SupplierMailer {
    private static final Logger log = LoggerFactory.getLogger(SupplierMailer.class);

    private final ObjectProvider<JavaMailSender> sender;
    private final boolean enabled;
    private final String buyerAddress;
    private final String buyerName;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "supplier-mail");
        t.setDaemon(true);
        return t;
    });

    public SupplierMailer(ObjectProvider<JavaMailSender> sender,
                          @Value("${procure.mail.enabled:false}") boolean enabled,
                          @Value("${procure.mail.buyer-address:procurement@acme.test}") String buyerAddress,
                          @Value("${procure.mail.buyer-name:Acme Procurement Agent}") String buyerName) {
        this.sender = sender;
        this.enabled = enabled;
        this.buyerAddress = buyerAddress;
        this.buyerName = buyerName;
    }

    public boolean enabled() {
        return enabled;
    }

    /** Email from the buyer to a supplier. */
    public void toSupplier(String supplierName, String supplierEmail, String subject, String html) {
        send(buyerName, buyerAddress, supplierName, supplierEmail, subject, html);
    }

    /** Email from a supplier back to the buyer. */
    public void fromSupplier(String supplierName, String supplierEmail, String subject, String html) {
        send(supplierName, supplierEmail, buyerName, buyerAddress, subject, html);
    }

    private void send(String fromName, String from, String toName, String to, String subject, String html) {
        if (!enabled || from == null || to == null) return;
        Runnable job = () -> {
            JavaMailSender mail = sender.getIfAvailable();
            if (mail == null) return;
            try {
                MimeMessage m = mail.createMimeMessage();
                MimeMessageHelper h = new MimeMessageHelper(m, false, "UTF-8");
                h.setFrom(from, fromName);
                h.setTo(new jakarta.mail.internet.InternetAddress(to, toName, "UTF-8"));
                h.setSubject(subject);
                h.setText(MailTemplates.wrap(subject, html), true);
                mail.send(m);
            } catch (Exception e) {
                log.warn("Could not send email '{}' to {}: {}", subject, to, e.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    worker.submit(job);
                }
            });
        } else {
            worker.submit(job);
        }
    }
}
