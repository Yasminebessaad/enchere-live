package com.bidding.auth_wallet_service.service;
import com.bidding.auth_wallet_service.dto.AuthDtos.*;
import com.bidding.auth_wallet_service.entity.User;
import com.bidding.auth_wallet_service.entity.Wallet;
import com.bidding.auth_wallet_service.repository.UserRepository;
import com.bidding.auth_wallet_service.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class WalletService {

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        if (userRepository.findByUsername(req.username()).isPresent()) {
            throw new IllegalArgumentException("Nom d'utilisateur déjà pris");
        }
        User user = userRepository.save(User.builder()
                .username(req.username())
                .password(passwordEncoder.encode(req.password()))
                .role("USER")
                .build());

        BigDecimal initial = req.initialBalance() != null ? req.initialBalance() : new BigDecimal("1000.00");
        walletRepository.save(Wallet.builder()
                .userId(user.getId())
                .availableBalance(initial)
                .reservedBalance(BigDecimal.ZERO)
                .build());

        return new AuthResponse(jwtService.generateToken(user), user.getId(), user.getUsername());
    }

    public AuthResponse login(LoginRequest req) {
        User user = userRepository.findByUsername(req.username())
                .orElseThrow(() -> new IllegalArgumentException("Identifiants invalides"));
        if (!passwordEncoder.matches(req.password(), user.getPassword())) {
            throw new IllegalArgumentException("Identifiants invalides");
        }
        return new AuthResponse(jwtService.generateToken(user), user.getId(), user.getUsername());
    }

    @Transactional
    public WalletOperationResponse reserveFunds(Long userId, BigDecimal amount) {
        Wallet wallet = walletRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("Portefeuille introuvable"));

        if (wallet.getAvailableBalance().compareTo(amount) < 0) {
            throw new IllegalStateException("Solde disponible insuffisant");
        }

        wallet.setAvailableBalance(wallet.getAvailableBalance().subtract(amount));
        wallet.setReservedBalance(wallet.getReservedBalance().add(amount));
        walletRepository.save(wallet);

        return new WalletOperationResponse(userId, "RESERVED", wallet.getAvailableBalance(), wallet.getReservedBalance());
    }

    @Transactional
    public WalletOperationResponse releaseFunds(Long userId, BigDecimal amount) {
        Wallet wallet = walletRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("Portefeuille introuvable"));

        wallet.setReservedBalance(wallet.getReservedBalance().subtract(amount).max(BigDecimal.ZERO));
        wallet.setAvailableBalance(wallet.getAvailableBalance().add(amount));
        walletRepository.save(wallet);

        return new WalletOperationResponse(userId, "RELEASED", wallet.getAvailableBalance(), wallet.getReservedBalance());
    }

    @Transactional
    public WalletOperationResponse settleFunds(Long userId, BigDecimal amount) {
        Wallet wallet = walletRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("Portefeuille introuvable"));

        wallet.setReservedBalance(wallet.getReservedBalance().subtract(amount).max(BigDecimal.ZERO));
        walletRepository.save(wallet);

        return new WalletOperationResponse(userId, "SETTLED", wallet.getAvailableBalance(), wallet.getReservedBalance());
    }

    public Wallet getWallet(Long userId) {
        return walletRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("Portefeuille introuvable"));
    }
}
