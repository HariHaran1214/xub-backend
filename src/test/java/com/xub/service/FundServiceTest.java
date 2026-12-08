package com.xub.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xub.dto.FundReleaseCreateRequest;
import com.xub.dto.InvestRequest;
import com.xub.exception.BadRequestException;
import com.xub.exception.UnauthorizedException;
import com.xub.model.*;
import com.xub.model.enums.*;
import com.xub.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FundServiceTest {

    @Mock private InvestmentRepository investmentRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private UserRepository userRepository;
    @Mock private FundRequestRepository fundRequestRepository;
    @Mock private MilestoneRepository milestoneRepository;
    @Mock private InvestorProfileRepository investorProfileRepository;
    @Mock private SubscriptionRepository subscriptionRepository;
    @Mock private ProjectTeamRepository projectTeamRepository;
    @Mock private EarningRepository earningRepository;
    @Mock private NotificationService notificationService;
    @Mock private AIService aiService;
    @Mock private AuditService auditService;
    @Spy private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks
    private FundService fundService;

    private User investor;
    private User ideator;
    private User executor;
    private Project project;
    private InvestorProfile investorProfile;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(fundService, "enforceSubscription", true);

        investor = User.builder().id(1L).name("Arjun").email("investor@xub.com").role(UserRole.INVESTOR).build();
        ideator = User.builder().id(2L).name("Priya").email("ideator@xub.com").role(UserRole.IDEATOR).build();
        executor = User.builder().id(3L).name("Rohan").email("executor@xub.com").role(UserRole.EXECUTOR).build();

        project = Project.builder()
                .id(100L)
                .ideator(ideator)
                .title("CleanTech Grid")
                .sector("CleanTech")
                .description("Microgrid controller")
                .fundRequired(1_000_000L)
                .fundedAmount(0L)
                .status(ProjectStatus.APPROVED)
                .build();

        investorProfile = InvestorProfile.builder()
                .id(1L)
                .user(investor)
                .subscriptionPlan(SubscriptionPlan.YEARLY)
                .portfolioValue(0L)
                .totalInvested(0L)
                .build();
    }

    @Test
    void investApplies7030EscrowSplitInRupees() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(investor));
        when(projectRepository.findById(100L)).thenReturn(Optional.of(project));
        when(subscriptionRepository.findByInvestor_IdAndStatus(1L, SubscriptionStatus.ACTIVE))
                .thenReturn(Optional.of(Subscription.builder().plan(SubscriptionPlan.YEARLY).status(SubscriptionStatus.ACTIVE).build()));
        when(investorProfileRepository.findByUser_Id(1L)).thenReturn(Optional.of(investorProfile));
        when(aiService.computeProjectRisk(any())).thenReturn(new AIService.RiskResult("Low", "OK"));
        when(investmentRepository.save(any(Investment.class))).thenAnswer(i -> {
            Investment inv = i.getArgument(0);
            inv.setId(50L);
            return inv;
        });

        InvestRequest req = new InvestRequest();
        req.setProjectId(100L);
        req.setAmount(1_000_000L);

        Investment result = fundService.invest(1L, req);

        assertThat(result.getEscrowHeld()).isEqualTo(700_000L);
        assertThat(result.getEscrowReleased()).isEqualTo(300_000L);
        assertThat(project.getStatus()).isEqualTo(ProjectStatus.FUNDED);
        assertThat(project.getFundedAmount()).isEqualTo(1_000_000L);
        assertThat(investorProfile.getTotalInvested()).isEqualTo(1_000_000L);
    }

    @Test
    void investRequiresActiveSubscriptionWhenEnforced() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(investor));
        when(projectRepository.findById(100L)).thenReturn(Optional.of(project));
        when(subscriptionRepository.findByInvestor_IdAndStatus(1L, SubscriptionStatus.ACTIVE)).thenReturn(Optional.empty());
        investorProfile.setSubscriptionPlan(null);
        when(investorProfileRepository.findByUser_Id(1L)).thenReturn(Optional.of(investorProfile));

        InvestRequest req = new InvestRequest();
        req.setProjectId(100L);
        req.setAmount(500_000L);

        assertThatThrownBy(() -> fundService.invest(1L, req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Active investor subscription required");
    }

    @Test
    void approveFundRequestReleasesEscrowAndCreditsExecutorWithFeeAbove17k() {
        Milestone milestone = Milestone.builder().id(200L).project(project).title("Beta").status(MilestoneStatus.IN_PROGRESS).build();
        FundRequest fr = FundRequest.builder()
                .id(300L)
                .project(project)
                .ideator(ideator)
                .milestone(milestone)
                .amountRequested(200_000L)
                .status(FundRequestStatus.PENDING)
                .build();
        Investment inv = Investment.builder()
                .id(50L)
                .investor(investor)
                .project(project)
                .amountInvested(1_000_000L)
                .escrowHeld(700_000L)
                .escrowReleased(300_000L)
                .status(InvestmentStatus.ACTIVE)
                .build();
        ProjectTeam member = ProjectTeam.builder()
                .id(1L)
                .project(project)
                .executor(executor)
                .roleTitle("Backend Dev")
                .budget(117_000L)
                .status(TeamMemberStatus.ACTIVE)
                .build();

        when(fundRequestRepository.findById(300L)).thenReturn(Optional.of(fr));
        when(investmentRepository.findByProject_Id(100L)).thenReturn(List.of(inv));
        when(projectTeamRepository.findByProject_Id(100L)).thenReturn(List.of(member));
        when(aiService.computeProjectRisk(any())).thenReturn(new AIService.RiskResult("Low", "OK"));

        fundService.approveFundRequest(1L, 300L);

        assertThat(inv.getEscrowHeld()).isEqualTo(500_000L);
        assertThat(inv.getEscrowReleased()).isEqualTo(500_000L);
        assertThat(fr.getStatus()).isEqualTo(FundRequestStatus.APPROVED);
        assertThat(milestone.getStatus()).isEqualTo(MilestoneStatus.APPROVED);

        ArgumentCaptor<Earning> earningCaptor = ArgumentCaptor.forClass(Earning.class);
        verify(earningRepository).save(earningCaptor.capture());
        Earning earning = earningCaptor.getValue();
        // 5% of (117,000 - 17,000) = 5,000
        assertThat(earning.getFeeDeducted()).isEqualTo(5_000L);
        assertThat(earning.getNetAmount()).isEqualTo(112_000L);
    }

    @Test
    void rejectFundRequestEnforcesInvestorOwnership() {
        FundRequest fr = FundRequest.builder()
                .id(300L)
                .project(project)
                .ideator(ideator)
                .amountRequested(100_000L)
                .status(FundRequestStatus.PENDING)
                .build();

        when(fundRequestRepository.findById(300L)).thenReturn(Optional.of(fr));
        when(investmentRepository.findByProject_Id(100L)).thenReturn(List.of());

        assertThatThrownBy(() -> fundService.rejectFundRequest(999L, 300L, "Missing proof"))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void createFundRequestRejectsNonOwnerIdeator() {
        when(projectRepository.findById(100L)).thenReturn(Optional.of(project));
        FundReleaseCreateRequest req = new FundReleaseCreateRequest();
        req.setProjectId(100L);
        req.setAmount(100_000L);

        assertThatThrownBy(() -> fundService.createFundRequest(999L, req))
                .isInstanceOf(UnauthorizedException.class);
    }
}

