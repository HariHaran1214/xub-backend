package com.xub.scheduler;

import com.xub.model.Milestone;
import com.xub.model.enums.MilestoneStatus;
import com.xub.repository.MilestoneRepository;
import com.xub.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.ZonedDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class MilestoneReminderJob {

    private final MilestoneRepository milestoneRepository;
    private final NotificationService notificationService;

    @Scheduled(cron = "0 0 9 * * *") // Every day at 9 AM
    public void sendMilestoneReminders() {
        log.info("Running milestone reminder job");
        // Find milestones due in the next 3 days
        List<Milestone> milestones = milestoneRepository.findAll().stream()
                .filter(m -> m.getStatus() == MilestoneStatus.IN_PROGRESS)
                .filter(m -> m.getDueDate() != null &&
                        m.getDueDate().isBefore(ZonedDateTime.now().plusDays(3)))
                .toList();

        for (Milestone milestone : milestones) {
            notificationService.sendNotification(
                    milestone.getProject().getIdeator().getId(),
                    "MILESTONE_REMINDER",
                    "Milestone Due Soon",
                    String.format("Milestone '%s' for project '%s' is due soon!",
                            milestone.getTitle(), milestone.getProject().getTitle()));
        }
    }
}
