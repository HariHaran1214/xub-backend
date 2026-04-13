package com.xub.repository;

import com.xub.model.Subscription;
import com.xub.model.enums.SubscriptionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {
    List<Subscription> findByInvestor_Id(Long investorId);

    Optional<Subscription> findByInvestor_IdAndStatus(Long investorId, SubscriptionStatus status);

    Optional<Subscription> findByRazorpaySubscriptionId(String razorpaySubscriptionId);
}
