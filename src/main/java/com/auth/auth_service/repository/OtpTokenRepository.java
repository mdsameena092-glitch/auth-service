package com.auth.auth_service.repository;

import com.auth.auth_service.entity.OtpToken;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface OtpTokenRepository extends JpaRepository<OtpToken, Long> {
    Optional<OtpToken> findByEmailAndPurposeAndIsUsedFalse(
            String email, String purpose);
    void deleteByEmailAndPurpose(String email, String purpose);
}