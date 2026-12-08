package com.xub.controller;

import com.xub.dto.ApiResponse;
import com.xub.dto.PlatformStatsDto;
import com.xub.model.enums.ProjectStatus;
import com.xub.model.enums.TeamMemberStatus;
import com.xub.model.enums.UserRole;
import com.xub.repository.InvestmentRepository;
import com.xub.repository.ProjectRepository;
import com.xub.repository.ProjectTeamRepository;
import com.xub.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class PublicController {

    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final ProjectTeamRepository projectTeamRepository;
    private final InvestmentRepository investmentRepository;
    private final DataSource dataSource;
    private final ObjectProvider<RedisConnectionFactory> redisConnectionFactoryProvider;

    @GetMapping({"/api/stats", "/api/v1/stats"})
    public ResponseEntity<ApiResponse<PlatformStatsDto>> getStats() {
        long projectsFunded = projectRepository.countByStatusIn(
                List.of(ProjectStatus.FUNDED, ProjectStatus.IN_PROGRESS, ProjectStatus.COMPLETED));
        long ideasValidated = projectRepository.countByStatusIn(
                List.of(ProjectStatus.APPROVED, ProjectStatus.FUNDED, ProjectStatus.IN_PROGRESS, ProjectStatus.COMPLETED));
        long investorsActive = userRepository.countByRole(UserRole.INVESTOR);
        long executorsHired = projectTeamRepository.findAll().stream()
                .filter(t -> t.getStatus() == TeamMemberStatus.ACTIVE)
                .count();
        long totalCapital = investmentRepository.findAll().stream()
                .mapToLong(i -> i.getAmountInvested() != null ? i.getAmountInvested() : 0L)
                .sum();

        PlatformStatsDto stats = PlatformStatsDto.builder()
                .projectsFunded(projectsFunded)
                .investorsActive(investorsActive)
                .executorsHired(executorsHired)
                .ideasValidated(ideasValidated)
                .totalCapitalDeployed(totalCapital)
                .build();

        return ResponseEntity.ok(ApiResponse.success(stats));
    }

    @GetMapping({"/health", "/api/health"})
    public ResponseEntity<Map<String, Object>> health() {
        boolean dbUp = false;
        try (Connection conn = dataSource.getConnection()) {
            dbUp = conn.isValid(2);
        } catch (Exception ignored) {
        }

        boolean redisUp = false;
        RedisConnectionFactory redisFactory = redisConnectionFactoryProvider.getIfAvailable();
        if (redisFactory != null) {
            try (var conn = redisFactory.getConnection()) {
                redisUp = "PONG".equalsIgnoreCase(conn.ping());
            } catch (Exception ignored) {
            }
        }

        Map<String, Object> status = new LinkedHashMap<>();
        status.put("status", dbUp ? "UP" : "DEGRADED");
        status.put("database", dbUp ? "UP" : "DOWN");
        status.put("redis", redisUp ? "UP" : "UNAVAILABLE");
        return ResponseEntity.ok(status);
    }
}

