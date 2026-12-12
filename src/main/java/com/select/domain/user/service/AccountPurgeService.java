package com.select.domain.user.service;

import com.select.domain.baby.repository.BabyRepository;
import com.select.domain.user.repository.AccountPurgeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.LongConsumer;
import java.util.function.LongFunction;

@Service
public class AccountPurgeService {

    private static final Logger log = LoggerFactory.getLogger(AccountPurgeService.class);
    private static final int RETENTION_DAYS = 7;
    private static final int BATCH_SIZE = 100;

    private final AccountPurgeRepository purge;
    private final BabyRepository babies;
    private final TransactionTemplate transactions;

    public AccountPurgeService(AccountPurgeRepository purge, BabyRepository babies,
                               PlatformTransactionManager transactionManager) {
        this.purge = purge;
        this.babies = babies;
        this.transactions = new TransactionTemplate(transactionManager);
        this.transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.transactions.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public void purgeExpired(LocalDateTime now) {
        // Bind the cutoff as a JDBC timestamp, like the existing JPA lifecycle writes.
        Timestamp cutoff = Timestamp.valueOf(now.minusDays(RETENTION_DAYS));
        purgeBatches("baby", id -> purge.findDueBabyIds(id, cutoff, BATCH_SIZE), id -> purgeBaby(id, cutoff));
        purgeBatches("user", id -> purge.findDueUserIds(id, cutoff, BATCH_SIZE), id -> purgeUser(id, cutoff));
    }

    private void purgeBaby(long babyId, Timestamp cutoff) {
        transactions.executeWithoutResult(status -> {
            if (babies.findByIdForUpdate(babyId).isPresent() && purge.isBabyDue(babyId, cutoff)) {
                purge.deleteAbandonedBaby(babyId);
            }
        });
    }

    private void purgeUser(long userId, Timestamp cutoff) {
        transactions.executeWithoutResult(status -> {
            String email = purge.findDueUserEmailForUpdate(userId, cutoff).orElse(null);
            if (email == null) {
                return;
            }
            // Account withdrawal takes the same locks in this order.
            purge.findLinkedBabyIds(userId).forEach(babies::findByIdForUpdate);
            purge.deleteWithdrawnUser(userId, email);
        });
    }

    private void purgeBatches(String type, LongFunction<List<Long>> findBatch, LongConsumer delete) {
        long afterId = 0;
        while (true) {
            List<Long> ids = findBatch.apply(afterId);
            for (long id : ids) {
                try {
                    delete.accept(id);
                } catch (RuntimeException e) {
                    log.error("Scheduled {} purge failed for id={}. Will retry on the next run.", type, id, e);
                }
            }
            if (ids.size() < BATCH_SIZE) {
                return;
            }
            afterId = ids.getLast();
        }
    }
}
