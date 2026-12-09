package com.bidding.auth_wallet_service.dto;
import java.math.BigDecimal;
public class AuthDtos {
    public record RegisterRequest(String username, String password, BigDecimal initialBalance) {}
    public record LoginRequest(String username, String password) {}
    public record AuthResponse(String token, Long userId, String username) {}
    public record FundActionRequest(BigDecimal amount) {}
    public record WalletOperationResponse(Long userId, String status, BigDecimal availableBalance, BigDecimal reservedBalance) {}
}
