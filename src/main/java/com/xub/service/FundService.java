package com.xub.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xub.dto.FundReleaseCreateRequest;
import com.xub.dto.FundRequestDto;
import com.xub.dto.InvestRequest;
import com.xub.exception.BadRequestException;
import com.xub.exception.ResourceNotFoundException;
import com.xub.exception.UnauthorizedException;
import com.xub.model.*;
import com.xub.model.enums.*;
import com.xub.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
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
    private final SubscriptionRepository subscriptionRepository;
    private final ProjectTeamRepository projectTeamRepository;
    private final EarningRepository earningRepository;
    private final NotificationService notificationService;
    private final AIService aiService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    @Value("${xub.subscription.enforce:true}")
    private boolean enforceSubscription;

    /**
     * Process investment: 70% held in escrow, 30% released to ideator immediately.
     * All monetary values are stored in INR Rupees.
     */
    @Transactional
    public Investment invest(Long investorId, InvestRequest request) {
        User investor = userRepository.findById(investorId)
                .orElseThrow(() -> new ResourceNotFoundException("Investor not found"));
        Project project = projectRepository.findById(request.getProjectId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));

        if (enforceSubscription) {
            boolean hasActiveSub = subscriptionRepository
                    .findByInvestor_IdAndStatus(investorId, SubscriptionStatus.ACTIVE)
                    .isPresent()
                    || investorProfileRepository.findByUser_Id(investorId)
                    .map(ip -> ip.getSubscriptionPlan() != null)
                    .orElse(false);
            if (!hasActiveSub) {
                throw new BadRequestException("Active investor subscription required before committing funds");
            }
        }

        if (project.getStatus() != ProjectStatus.APPROVED && project.getStatus() != ProjectStatus.FUNDED) {
            throw new BadRequestException("Project must be APPROVED before funding");
        }

        long amount = request.getAmount();
        long escrowHeld = Math.round(amount * 0.70);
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

        long prevFunded = project.getFundedAmount() != null ? project.getFundedAmount() : 0L;
        project.setFundedAmount(prevFunded + amount);
        project.setStatus(ProjectStatus.FUNDED);

        var riskResult = aiService.computeProjectRisk(project);
        project.setRiskLevel(riskResult.riskLevel());
        project.setRiskExplanation(riskResult.explanation());
        projectRepository.save(project);

        InvestorProfile profile = investorProfileRepository.findByUser_Id(investorId)
                .orElseThrow(() -> new ResourceNotFoundException("Investor profile not found"));
        profile.setTotalInvested(profile.getTotalInvested() + amount);
        profile.setPortfolioValue(profile.getPortfolioValue() + amount);
        investorProfileRepository.save(profile);

        notificationService.sendNotification(
                project.getIdeator().getId(),
                "FUNDING_RECEIVED",
                "Project Funded!",
                String.format("Your project '%s' received ₹%,d! ₹%,d (30%%) released immediately and ₹%,d (70%%) secured in escrow.",
                        project.getTitle(), amount, escrowReleased, escrowHeld),
                "IMPORTANT",
                "/dashboard/ideator");

        notificationService.broadcastProjectStatus(project.getId(), project.getStatus().name(), "Investment committed");
        auditService.log(investorId, "INVESTMENT_COMMITTED", "INVESTMENT", investment.getId(),
                String.format("Project %d funded ₹%d", project.getId(), amount));

        return investment;
    }

    @Transactional
    public FundRequestDto createFundRequest(Long ideatorId, Long projectId, Long milestoneId, Long amount) {
        FundReleaseCreateRequest req = new FundReleaseCreateRequest();
        req.setProjectId(projectId);
        req.setMilestoneId(milestoneId);
        req.setAmount(amount);
        return createFundRequest(ideatorId, req);
    }

    /**
     * Ideator creates a fund release request tied to a milestone with completion evidence & AI verification.
     */
    @Transactional
    public FundRequestDto createFundRequest(Long ideatorId, FundReleaseCreateRequest req) {
        Project project = projectRepository.findById(req.getProjectId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));

        if (!project.getIdeator().getId().equals(ideatorId)) {
            throw new UnauthorizedException("Only the project ideator can request funds");
        }

        Milestone milestone = null;
        if (req.getMilestoneId() != null) {
            milestone = milestoneRepository.findById(req.getMilestoneId())
                    .orElseThrow(() -> new ResourceNotFoundException("Milestone not found"));
            if (!milestone.getProject().getId().equals(project.getId())) {
                throw new BadRequestException("Milestone does not belong to this project");
            }
        }

        String evidenceJson = "[]";
        int evidenceCount = req.getEvidenceUrls() != null ? req.getEvidenceUrls().size() : 0;
        if (req.getEvidenceUrls() != null && !req.getEvidenceUrls().isEmpty()) {
            try {
                evidenceJson = objectMapper.writeValueAsString(req.getEvidenceUrls());
            } catch (Exception ignored) {
            }
        }

        var verification = aiService.verifyMilestoneCompletion(
                milestone != null ? milestone.getTitle() : "General Milestone",
                milestone != null ? milestone.getDescription() : project.getDescription(),
                req.getCompletionNotes(),
                req.getDemoUrl(),
                evidenceCount);

        FundRequest fundRequest = FundRequest.builder()
                .project(project)
                .ideator(project.getIdeator())
                .milestone(milestone)
                .amountRequested(req.getAmount())
                .completionNotes(req.getCompletionNotes())
                .evidenceUrls(evidenceJson)
                .demoUrl(req.getDemoUrl())
                .aiConfidenceScore(verification.confidenceScore())
                .aiVerificationNotes(verification.notes())
                .status(FundRequestStatus.PENDING)
                .build();
        fundRequest = fundRequestRepository.save(fundRequest);

        List<Investment> investments = investmentRepository.findByProject_Id(project.getId());
        for (Investment inv : investments) {
            notificationService.sendNotification(
                    inv.getInvestor().getId(),
                    "FUND_REQUEST",
                    "Fund Release Request",
                    String.format("₹%,d requested for '%s' in project '%s' (AI Confidence: %d%%).",
                            req.getAmount(),
                            milestone != null ? milestone.getTitle() : "General",
                            project.getTitle(),
                            verification.confidenceScore()),
                    "URGENT",
                    "/dashboard/investor");
        }

        auditService.log(ideatorId, "FUND_REQUEST_CREATED", "FUND_REQUEST", fundRequest.getId(),
                String.format("Requested ₹%d for project %d", req.getAmount(), project.getId()));

        return toDto(fundRequest);
    }

    /**
     * Investor approves a fund release — releases from escrow and credits executor milestone salaries.
     */
    @Transactional
    public void approveFundRequest(Long investorId, Long fundRequestId) {
        FundRequest fundRequest = fundRequestRepository.findById(fundRequestId)
                .orElseThrow(() -> new ResourceNotFoundException("Fund request not found"));

        if (fundRequest.getStatus() != FundRequestStatus.PENDING) {
            throw new BadRequestException("Fund request is not pending");
        }

        Project project = fundRequest.getProject();
        List<Investment> investments = investmentRepository.findByProject_Id(project.getId());
        Investment investment = investments.stream()
                .filter(i -> i.getInvestor().getId().equals(investorId))
                .findFirst()
                .orElseThrow(() -> new UnauthorizedException("You are not an investor in this project"));

        long amount = fundRequest.getAmountRequested();
        if (amount > investment.getEscrowHeld()) {
            throw new BadRequestException("Insufficient escrow balance (remaining: ₹" + investment.getEscrowHeld() + ")");
        }

        investment.setEscrowHeld(investment.getEscrowHeld() - amount);
        investment.setEscrowReleased(investment.getEscrowReleased() + amount);
        investmentRepository.save(investment);

        fundRequest.setStatus(FundRequestStatus.APPROVED);
        fundRequest.setReviewedAt(ZonedDateTime.now());
        fundRequestRepository.save(fundRequest);

        if (fundRequest.getMilestone() != null) {
            Milestone milestone = fundRequest.getMilestone();
            milestone.setStatus(MilestoneStatus.APPROVED);
            milestone.setCompletedAt(ZonedDateTime.now());
            milestoneRepository.save(milestone);
        }

        // Disburse milestone payouts to active executors on the project team (5% platform fee above ₹17,000)
        List<ProjectTeam> activeTeam = projectTeamRepository.findByProject_Id(project.getId()).stream()
                .filter(t -> t.getStatus() == TeamMemberStatus.ACTIVE && t.getBudget() != null && t.getBudget() > 0)
                .toList();
        for (ProjectTeam member : activeTeam) {
            long gross = member.getBudget();
            long fee = gross > 17_000L ? Math.round((gross - 17_000L) * 0.05) : 0L;
            long net = gross - fee;
            earningRepository.save(Earning.builder()
                    .user(member.getExecutor())
                    .project(project)
                    .amount(gross)
                    .feeDeducted(fee)
                    .netAmount(net)
                    .type(EarningType.SALARY)
                    .build());
            notificationService.sendNotification(
                    member.getExecutor().getId(),
                    "PAYOUT_PROCESSED",
                    "Milestone Payout Credited",
                    String.format("₹%,d (net after ₹%,d platform fee) credited for '%s'.",
                            net, fee, project.getTitle()),
                    "IMPORTANT",
                    "/dashboard/executor/earnings");
        }

        var riskResult = aiService.computeProjectRisk(project);
        project.setRiskLevel(riskResult.riskLevel());
        project.setRiskExplanation(riskResult.explanation());
        projectRepository.save(project);

        notificationService.sendNotification(
                fundRequest.getIdeator().getId(),
                "FUND_APPROVED",
                "Fund Request Approved",
                String.format("₹%,d has been released from escrow for project '%s'.",
                        amount, project.getTitle()),
                "IMPORTANT",
                "/dashboard/ideator");

        notificationService.broadcastProjectStatus(project.getId(), project.getStatus().name(), "Milestone funds released");
        auditService.log(investorId, "FUND_REQUEST_APPROVED", "FUND_REQUEST", fundRequestId,
                String.format("Released ₹%d", amount));
    }

    @Transactional
    public void rejectFundRequest(Long investorId, Long fundRequestId, String reason) {
        FundRequest fundRequest = fundRequestRepository.findById(fundRequestId)
                .orElseThrow(() -> new ResourceNotFoundException("Fund request not found"));

        if (fundRequest.getStatus() != FundRequestStatus.PENDING) {
            throw new BadRequestException("Fund request is not pending");
        }

        boolean isInvestor = investmentRepository.findByProject_Id(fundRequest.getProject().getId()).stream()
                .anyMatch(i -> i.getInvestor().getId().equals(investorId));
        if (!isInvestor) {
            throw new UnauthorizedException("You are not an investor in this project");
        }

        fundRequest.setStatus(FundRequestStatus.REJECTED);
        fundRequest.setRejectionReason(reason != null ? reason : "Additional milestone evidence requested");
        fundRequest.setReviewedAt(ZonedDateTime.now());
        fundRequestRepository.save(fundRequest);

        notificationService.sendNotification(
                fundRequest.getIdeator().getId(),
                "FUND_REJECTED",
                "Fund Request Rejected",
                String.format("Your fund request of ₹%,d for '%s' was rejected: %s",
                        fundRequest.getAmountRequested(),
                        fundRequest.getProject().getTitle(),
                        fundRequest.getRejectionReason()),
                "URGENT",
                "/dashboard/ideator");

        auditService.log(investorId, "FUND_REQUEST_REJECTED", "FUND_REQUEST", fundRequestId,
                fundRequest.getRejectionReason());
    }

    public List<FundRequestDto> getPendingFundRequestsForInvestor(Long investorId) {
        List<Investment> investments = investmentRepository.findByInvestor_IdAndStatus(investorId, InvestmentStatus.ACTIVE);
        return investments.stream()
                .flatMap(inv -> fundRequestRepository.findByProject_IdAndStatus(
                        inv.getProject().getId(), FundRequestStatus.PENDING).stream())
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    public List<FundRequestDto> getFundRequestsForIdeator(Long ideatorId) {
        return fundRequestRepository.findByIdeator_Id(ideatorId).stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    private FundRequestDto toDto(FundRequest fr) {
        return FundRequestDto.builder()
                .id(fr.getId())
                .projectId(fr.getProject().getId())
                .projectName(fr.getProject().getTitle())
                .milestoneId(fr.getMilestone() != null ? fr.getMilestone().getId() : null)
                .milestoneName(fr.getMilestone() != null ? fr.getMilestone().getTitle() : null)
                .amountRequested(fr.getAmountRequested())
                .status(fr.getStatus())
                .completionNotes(fr.getCompletionNotes())
                .evidenceUrls(fr.getEvidenceUrls())
                .demoUrl(fr.getDemoUrl())
                .aiConfidenceScore(fr.getAiConfidenceScore())
                .aiVerificationNotes(fr.getAiVerificationNotes())
                .rejectionReason(fr.getRejectionReason())
                .requestedAt(fr.getRequestedAt())
                .reviewedAt(fr.getReviewedAt())
                .ideatorName(fr.getIdeator().getName())
                .build();
    }
}
