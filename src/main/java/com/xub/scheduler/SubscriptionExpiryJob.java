package com.xub.scheduler;

import com.xub.model.enums.SubscriptionStatus;
import com.xub.repository.SubscriptionRepository;
import com.xub.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.ZonedDateTime;

@Component
@RequiredArgsConstructor
@Slf4j
public class SubscriptionExpiryJob {

    private final SubscriptionRepository subscriptionRepository;
    private final NotificationService notificationService;

    @Scheduled(cron = "0 0 0 * * *") // Every midnight
    public void checkExpiringSubscriptions() {
        log.info("Running subscription expiry check");
        subscriptionRepository.findAll().stream()
                .filter(s -> s.getStatus() == SubscriptionStatus.ACTIVE)
                .filter(s -> s.getEndDate() != null && s.getEndDate().isBefore(ZonedDateTime.now()))
                .forEach(sub -> {
                    sub.setStatus(SubscriptionStatus.EXPIRED);
                    subscriptionRepository.save(sub);
                    notificationService.sendNotification(
                            sub.getInvestor().getId(),
                            "SUBSCRIPTION_EXPIRED",
                            "Subscription Expired",
                            "Your subscription has expired. Renew to continue accessing premium features.");
                });
    }
}
