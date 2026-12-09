package com.bidding.auth_wallet_service.controller;



import com.bidding.auth_wallet_service.dto.AuthDtos.*;
import com.bidding.auth_wallet_service.entity.Wallet;
import com.bidding.auth_wallet_service.service.WalletService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AuthWalletController {

    private final WalletService walletService;

    @PostMapping("/auth/register")
    public ResponseEntity<AuthResponse> register(@RequestBody RegisterRequest request) {
        return ResponseEntity.ok(walletService.register(request));
    }

    @PostMapping("/auth/login")
    public ResponseEntity<AuthResponse> login(@RequestBody LoginRequest request) {
        return ResponseEntity.ok(walletService.login(request));
    }

    @GetMapping("/wallets/{userId}")
    public ResponseEntity<Wallet> getWallet(@PathVariable Long userId) {
        return ResponseEntity.ok(walletService.getWallet(userId));
    }

    @PostMapping("/wallets/{userId}/reserve")
    public ResponseEntity<WalletOperationResponse> reserve(
            @PathVariable Long userId,
            @RequestBody FundActionRequest request) {
        return ResponseEntity.ok(walletService.reserveFunds(userId, request.amount()));
    }

    @PostMapping("/wallets/{userId}/release")
    public ResponseEntity<WalletOperationResponse> release(
            @PathVariable Long userId,
            @RequestBody FundActionRequest request) {
        return ResponseEntity.ok(walletService.releaseFunds(userId, request.amount()));
    }

    @PostMapping("/wallets/{userId}/settle")
    public ResponseEntity<WalletOperationResponse> settle(
            @PathVariable Long userId,
            @RequestBody FundActionRequest request) {
        return ResponseEntity.ok(walletService.settleFunds(userId, request.amount()));
    }
}
