package com.bidding.engine.dto;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public class BidDtos {
    public record PlaceBidRequest(Long auctionId, BigDecimal amount) {}
    public record AuctionDto(Long id, String title, BigDecimal currentPrice, Long highestBidderId, String status) {}
    public record WalletResponse(Long userId, String status, BigDecimal availableBalance, BigDecimal reservedBalance) {}
    public record BidPlacedEvent(
            Long auctionId,
            Long bidderId,
            BigDecimal amount,
            Long previousBidderId,
            BigDecimal previousAmount,
            LocalDateTime timestamp
    ) {}
}
