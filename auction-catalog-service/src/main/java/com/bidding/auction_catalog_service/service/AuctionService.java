package com.bidding.auction_catalog_service.service;

import com.bidding.auction_catalog_service.entity.Auction;
import com.bidding.auction_catalog_service.entity.Auction.AuctionStatus;
import com.bidding.auction_catalog_service.repository.AuctionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuctionService {

    private final AuctionRepository auctionRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    public record CreateAuctionRequest(String title, String description, BigDecimal startingPrice, int durationMinutes) {}
    public record UpdateHighestBidRequest(Long bidderId, BigDecimal amount) {}

    public Auction createAuction(CreateAuctionRequest req, Long sellerId) {
        Auction auction = Auction.builder()
                .title(req.title())
                .description(req.description())
                .startingPrice(req.startingPrice())
                .currentPrice(req.startingPrice())
                .sellerId(sellerId)
                .endTime(LocalDateTime.now().plusMinutes(req.durationMinutes()))
                .status(AuctionStatus.OPEN)
                .build();
        return auctionRepository.save(auction);
    }

    public List<Auction> getAllOpenAuctions() {
        return auctionRepository.findByStatus(AuctionStatus.OPEN);
    }

    public Auction getAuctionById(Long id) {
        return auctionRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Enchère introuvable"));
    }

    @Transactional
    public Auction updateHighestBid(Long auctionId, UpdateHighestBidRequest req) {
        Auction auction = getAuctionById(auctionId);
        if (auction.getStatus() != AuctionStatus.OPEN || LocalDateTime.now().isAfter(auction.getEndTime())) {
            throw new IllegalStateException("L'enchère est clôturée");
        }
        if (req.amount().compareTo(auction.getCurrentPrice()) <= 0) {
            throw new IllegalArgumentException("La mise doit être strictement supérieure au prix actuel");
        }
        auction.setCurrentPrice(req.amount());
        auction.setHighestBidderId(req.bidderId());
        return auctionRepository.save(auction);
    }

    @Scheduled(fixedRate = 5000)
    @Transactional
    public void closeExpiredAuctions() {
        LocalDateTime now = LocalDateTime.now();
        List<Auction> expired = auctionRepository.findByStatusAndEndTimeBefore(AuctionStatus.OPEN, now);
        log.info("[Scheduler] Vérification à {} -> {} enchère(s) expirée(s)", now, expired.size());

        for (Auction auction : expired) {
            auction.setStatus(AuctionStatus.CLOSED);
            auctionRepository.save(auction);
            log.info("Clôture automatique de l'enchère #{} - Gagnant: {}, Prix final: {}",
                    auction.getId(), auction.getHighestBidderId(), auction.getCurrentPrice());

            Map<String, Object> closedEvent = Map.of(
                    "auctionId", auction.getId(),
                    "title", auction.getTitle(),
                    "winnerId", auction.getHighestBidderId() != null ? auction.getHighestBidderId() : -1L,
                    "finalPrice", auction.getCurrentPrice()
            );
            kafkaTemplate.send("auction-closed-events", String.valueOf(auction.getId()), closedEvent);
        }
    }
}