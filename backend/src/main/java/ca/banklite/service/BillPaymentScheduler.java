package ca.banklite.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Runs due bill payments shortly after midnight (bank time) and once at startup (catch-up). */
@Component
public class BillPaymentScheduler {

    private static final Logger log = LoggerFactory.getLogger(BillPaymentScheduler.class);
    private final BillPaymentService billPaymentService;

    public BillPaymentScheduler(BillPaymentService billPaymentService) {
        this.billPaymentService = billPaymentService;
    }

    @Scheduled(cron = "0 5 0 * * *", zone = "${banklite.zone}")
    @EventListener(ApplicationReadyEvent.class)
    public void run() {
        int processed = billPaymentService.processDuePayments();
        if (processed > 0) {
            log.info("Processed {} due bill payment(s)", processed);
        }
    }
}
