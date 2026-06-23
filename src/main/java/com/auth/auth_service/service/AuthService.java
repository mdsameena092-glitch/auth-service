package com.auth.auth_service.service;

import com.auth.auth_service.dto.*;
import com.auth.auth_service.entity.OtpToken;
import com.auth.auth_service.entity.User;
import com.auth.auth_service.repository.OtpTokenRepository;
import com.auth.auth_service.repository.UserRepository;
import com.auth.auth_service.util.JwtUtil;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Random;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final OtpTokenRepository otpTokenRepository;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    @Transactional
    public ApiResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            return new ApiResponse(false, "Email already exists");
        }

        otpTokenRepository.deleteByEmailAndPurpose(
                request.getEmail(), "REGISTRATION");

        String otp = generateOtp();

        OtpToken token = new OtpToken();
        token.setEmail(request.getEmail());
        token.setOtp(otp);
        token.setPurpose("REGISTRATION");
        token.setExpiresAt(LocalDateTime.now().plusMinutes(10));
        token.setIsUsed(false);
        token.setData(request.getFirstName() + "||" +
                request.getLastName() + "||" +
                passwordEncoder.encode(request.getPassword()));
        otpTokenRepository.save(token);

        emailService.sendOtpEmail(request.getEmail(), otp, "REGISTRATION");
        return new ApiResponse(true, "OTP sent to email");
    }

    @Transactional
    public ApiResponse verifyRegistrationOtp(OtpVerifyRequest request) {
        OtpToken otpToken = otpTokenRepository
                .findByEmailAndPurposeAndIsUsedFalse(
                        request.getEmail(), "REGISTRATION")
                .orElseThrow(() -> new RuntimeException("Invalid OTP"));

        if (otpToken.getExpiresAt().isBefore(LocalDateTime.now())) {
            return new ApiResponse(false, "OTP expired");
        }

        if (!otpToken.getOtp().equals(request.getOtp())) {
            return new ApiResponse(false, "Invalid OTP");
        }

        String[] parts = otpToken.getData().split("\\|\\|");
        User user = new User();
        user.setFirstName(parts[0]);
        user.setLastName(parts[1]);
        user.setEmail(request.getEmail());
        user.setPasswordHash(parts[2]);
        user.setIsEmailVerified(true);
        userRepository.save(user);

        otpToken.setIsUsed(true);
        otpTokenRepository.save(otpToken);

        return new ApiResponse(true, "Registration successful!");
    }

    @Transactional
    public ApiResponse login(LoginRequest request) {
        Optional<User> userOpt = userRepository.findByEmail(request.getEmail());
        if (userOpt.isEmpty()) {
            return new ApiResponse(false, "Email not registered");
        }

        User user = userOpt.get();
        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            return new ApiResponse(false, "Invalid password");
        }

        if (!user.getIsEmailVerified()) {
            return new ApiResponse(false, "Email not verified");
        }

        otpTokenRepository.deleteByEmailAndPurpose(request.getEmail(), "LOGIN");

        String otp = generateOtp();
        OtpToken otpToken = new OtpToken();
        otpToken.setEmail(request.getEmail());
        otpToken.setOtp(otp);
        otpToken.setPurpose("LOGIN");
        otpToken.setExpiresAt(LocalDateTime.now().plusMinutes(5));
        otpToken.setIsUsed(false);
        otpTokenRepository.save(otpToken);

        emailService.sendOtpEmail(request.getEmail(), otp, "LOGIN");
        return new ApiResponse(true, "OTP sent to email");
    }

    @Transactional
    public AuthResponse verifyLoginOtp(OtpVerifyRequest request) {
        OtpToken otpToken = otpTokenRepository
                .findByEmailAndPurposeAndIsUsedFalse(
                        request.getEmail(), "LOGIN")
                .orElseThrow(() -> new RuntimeException("Invalid OTP"));

        if (otpToken.getExpiresAt().isBefore(LocalDateTime.now())) {
            return new AuthResponse(false, "OTP expired", null, null);
        }

        if (!otpToken.getOtp().equals(request.getOtp())) {
            return new AuthResponse(false, "Invalid OTP", null, null);
        }

        otpToken.setIsUsed(true);
        otpTokenRepository.save(otpToken);

        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new RuntimeException("User not found"));

        String accessToken = jwtUtil.generateAccessToken(user.getEmail(), user.getId());
        String refreshToken = jwtUtil.generateRefreshToken(user.getId());

        return new AuthResponse(true, "Login successful!", accessToken, refreshToken);
    }

    private String generateOtp() {
        return String.valueOf(new Random().nextInt(900000) + 100000);
    }
}