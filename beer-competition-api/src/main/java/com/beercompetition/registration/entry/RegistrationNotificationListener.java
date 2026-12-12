package com.beercompetition.registration.entry;

import com.beercompetition.service.EmailNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 报名批次提交事务完成后，生成主办方新报名邮件。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RegistrationNotificationListener {

    private final EmailNotificationService emailNotificationService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRegistrationBatchSubmitted(RegistrationBatchSubmittedEvent event) {
        try {
            int count = emailNotificationService.enqueueRegistrationSubmitted(event.batchId());
            if (count > 0) {
                log.info("Enqueued registration notification emails, batchId={}, count={}", event.batchId(), count);
            }
        } catch (RuntimeException ex) {
            // 邮件通知失败不能影响已经完成的报名
            log.error("Failed to enqueue registration notification, batchId={}", event.batchId(), ex);
        }
    }
}
