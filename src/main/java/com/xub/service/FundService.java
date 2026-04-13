package com.xub.service;

import com.xub.dto.FundRequestDto;
import com.xub.dto.InvestRequest;
import com.xub.exception.BadRequestException;
import com.xub.exception.ResourceNotFoundException;
import com.xub.model.*;
import com.xub.model.enums.*;
import com.xub.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class FundService {

        private final InvestmentRepository investmentRepository;
        private final ProjectRepository projectRepository;
        private final UserRepository userRepository;
        private final FundRequestRepository fundRequestRepository;
        private final MilestoneRepository milestoneRepository;
        private final InvestorProfileRepository investorProfileRepository;
        private final NotificationService notificationService;

        /**
         * Process investment: 70% held in escrow, 30% released to ideator immediately.
         */
        @Transactional
        public Investment invest(Long investorId, InvestRequest request) {
                User investor = userRepository.findById(investorId)
                                .orElseThrow(() -> new ResourceNotFoundException("Investor not found"));
                Project project = projectRepository.findById(request.getProjectId())
                                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));

                if (project.getStatus() != ProjectStatus.APPROVED) {
                        throw new BadRequestException("Project is not in APPROVED status for funding");
                }

                long amount = request.getAmount();
                long escrowHeld = (long) (amount * 0.70);
                long escrowReleased = amount - escrowHeld;

                Investment investment = Investment.builder()
                                .investor(investor)
                                .project(project)
                                .amountInvested(amount)
                                .escrowHeld(escrowHeld)
                                .escrowReleased(escrowReleased)
                                .status(InvestmentStatus.ACTIVE)
                                .build();
                investment = investmentRepository.save(investment);

                // Update project status to FUNDED
                project.setStatus(ProjectStatus.FUNDED);
                projectRepository.save(project);

                // Update investor portfolio
                InvestorProfile profile = investorProfileRepository.findByUser_Id(investorId)
                                .orElseThrow(() -> new ResourceNotFoundException("Investor profile not found"));
                profile.setTotalInvested(profile.getTotalInvested() + amount);
                profile.setPortfolioValue(profile.getPortfolioValue() + amount);
                investorProfileRepository.save(profile);

                // Notify ideator
                notificationService.sendNotification(
                                project.getIdeator().getId(),
                                "FUNDING_RECEIVED",
                                "Project Funded!",
                                String.format("Your project '%s' has been funded with ₹%,d. ₹%,d released immediately.",
                                                project.getTitle(), amount / 100, escrowReleased / 100));

                log.info("Investment created: {} invested {} in project {}", investorId, amount, project.getId());
                return investment;
        }

        /**
         * Ideator creates a fund release request tied to a milestone.
         */
        @Transactional
        public FundRequestDto createFundRequest(Long ideatorId, Long projectId, Long milestoneId, Long amount) {
                Project project = projectRepository.findById(projectId)
                                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));

                if (!project.getIdeator().getId().equals(ideatorId)) {
                        throw new BadRequestException("Only the project ideator can request funds");
                }

                Milestone milestone = null;
                if (milestoneId != null) {
                        milestone = milestoneRepository.findById(milestoneId)
                                        .orElseThrow(() -> new ResourceNotFoundException("Milestone not found"));
                }

                FundRequest fundRequest = FundRequest.builder()
                                .project(project)
                                .ideator(project.getIdeator())
                                .milestone(milestone)
                                .amountRequested(amount)
                                .status(FundRequestStatus.PENDING)
                                .build();
                fundRequest = fundRequestRepository.save(fundRequest);

                // Notify investors
                List<Investment> investments = investmentRepository.findByProject_Id(projectId);
                for (Investment inv : investments) {
                        notificationService.sendNotification(
                                        inv.getInvestor().getId(),
                                        "FUND_REQUEST",
                                        "Fund Release Request",
                                        String.format("Fund release request of ₹%,d for milestone '%s' in project '%s'",
                                                        amount / 100,
                                                        milestone != null ? milestone.getTitle() : "General",
                                                        project.getTitle()));
                }

                return toDto(fundRequest);
        }

        /**
         * Investor approves a fund release — releases from escrow.
         */
        @Transactional
        public void approveFundRequest(Long investorId, Long fundRequestId) {
                FundRequest fundRequest = fundRequestRepository.findById(fundRequestId)
                                .orElseThrow(() -> new ResourceNotFoundException("Fund request not found"));

                if (fundRequest.getStatus() != FundRequestStatus.PENDING) {
                        throw new BadRequestException("Fund request is not pending");
                }

                // Find investor's investment in this project
                List<Investment> investments = investmentRepository.findByProject_Id(fundRequest.getProject().getId());
                Investment investment = investments.stream()
                                .filter(i -> i.getInvestor().getId().equals(investorId))
                                .findFirst()
                                .orElseThrow(() -> new BadRequestException("You are not an investor in this project"));

                long amount = fundRequest.getAmountRequested();
                if (amount > investment.getEscrowHeld()) {
                        throw new BadRequestException("Insufficient escrow balance");
                }

                // Release from escrow
                investment.setEscrowHeld(investment.getEscrowHeld() - amount);
                investment.setEscrowReleased(investment.getEscrowReleased() + amount);
                investmentRepository.save(investment);

                fundRequest.setStatus(FundRequestStatus.APPROVED);
                fundRequest.setReviewedAt(ZonedDateTime.now());
                fundRequestRepository.save(fundRequest);

                // Update milestone if linked
                if (fundRequest.getMilestone() != null) {
                        Milestone milestone = fundRequest.getMilestone();
                        milestone.setStatus(MilestoneStatus.APPROVED);
                        milestoneRepository.save(milestone);
                }

                // Notify ideator
                notificationService.sendNotification(
                                fundRequest.getIdeator().getId(),
                                "FUND_APPROVED",
                                "Fund Request Approved",
                                String.format("₹%,d has been released for project '%s'",
                                                amount / 100, fundRequest.getProject().getTitle()));
        }

        @Transactional
        public void rejectFundRequest(Long investorId, Long fundRequestId) {
                FundRequest fundRequest = fundRequestRepository.findById(fundRequestId)
                                .orElseThrow(() -> new ResourceNotFoundException("Fund request not found"));

                fundRequest.setStatus(FundRequestStatus.REJECTED);
                fundRequest.setReviewedAt(ZonedDateTime.now());
                fundRequestRepository.save(fundRequest);

                notificationService.sendNotification(
                                fundRequest.getIdeator().getId(),
                                "FUND_REJECTED",
                                "Fund Request Rejected",
                                String.format("Your fund request of ₹%,d for '%s' has been rejected",
                                                fundRequest.getAmountRequested() / 100,
                                                fundRequest.getProject().getTitle()));
        }

        public List<FundRequestDto> getPendingFundRequestsForInvestor(Long investorId) {
                List<Investment> investments = investmentRepository.findByInvestor_IdAndStatus(investorId,
                                InvestmentStatus.ACTIVE);
                return investments.stream()
                                .flatMap(inv -> fundRequestRepository.findByProject_IdAndStatus(
                                                inv.getProject().getId(), FundRequestStatus.PENDING).stream())
                                .map(this::toDto)
                                .collect(Collectors.toList());
        }

        private FundRequestDto toDto(FundRequest fr) {
                return FundRequestDto.builder()
                                .id(fr.getId())
                                .projectId(fr.getProject().getId())
                                .projectName(fr.getProject().getTitle())
                                .milestoneName(fr.getMilestone() != null ? fr.getMilestone().getTitle() : null)
                                .amountRequested(fr.getAmountRequested())
                                .status(fr.getStatus())
                                .requestedAt(fr.getRequestedAt())
                                .ideatorName(fr.getIdeator().getName())
                                .build();
        }
}
