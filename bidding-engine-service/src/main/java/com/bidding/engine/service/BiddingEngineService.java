package com.bidding.engine.service;

import com.bidding.engine.dto.BidDtos.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Service
@Slf4j
public class BiddingEngineService {

    private final WebClient webClient;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final Sinks.Many<BidPlacedEvent> bidStreamSink;

    public BiddingEngineService(WebClient.Builder webClientBuilder, KafkaTemplate<String, Object> kafkaTemplate) {
        this.webClient = webClientBuilder.build();
        this.kafkaTemplate = kafkaTemplate;
        this.bidStreamSink = Sinks.many().replay().limit(10);
    }

    public Mono<BidPlacedEvent> placeBid(PlaceBidRequest request, Long bidderId) {
        return webClient.get()
                .uri("http://AUCTION-CATALOG-SERVICE/api/auctions/{id}", request.auctionId())
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, r ->
                        Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Enchère introuvable")))
                .bodyToMono(AuctionDto.class)
                .flatMap(auction -> {
                    if (!"OPEN".equalsIgnoreCase(auction.status())) {
                        return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enchère clôturée"));
                    }
                    if (request.amount().compareTo(auction.currentPrice()) <= 0) {
                        return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                                "La mise doit être supérieure à " + auction.currentPrice()));
                    }

                    return webClient.post()
                            .uri("http://AUTH-WALLET-SERVICE/api/wallets/{userId}/reserve", bidderId)
                            .bodyValue(Map.of("amount", request.amount()))
                            .retrieve()
                            .onStatus(HttpStatusCode::is4xxClientError, r ->
                                    Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Solde insuffisant")))
                            .bodyToMono(WalletResponse.class)
                            .flatMap(walletResp -> updateCatalogAndPublish(auction, bidderId, request.amount()));
                });
    }

    private Mono<BidPlacedEvent> updateCatalogAndPublish(AuctionDto auction, Long bidderId, BigDecimal amount) {
        return webClient.put()
                .uri("http://AUCTION-CATALOG-SERVICE/api/auctions/{id}/highest-bid", auction.id())
                .bodyValue(Map.of("bidderId", bidderId, "amount", amount))
                .retrieve()
                .bodyToMono(AuctionDto.class)
                .map(updated -> {
                    BidPlacedEvent event = new BidPlacedEvent(
                            auction.id(),
                            bidderId,
                            amount,
                            auction.highestBidderId(),
                            auction.currentPrice(),
                            LocalDateTime.now()
                    );
                    kafkaTemplate.send("bid-placed-events", String.valueOf(auction.id()), event);
                    bidStreamSink.tryEmitNext(event);
                    log.info("Nouvelle mise validée : Enchère #{} | Acheteur #{} | Montant {}", auction.id(), bidderId, amount);
                    return event;
                });
    }

    public Flux<BidPlacedEvent> streamBidsForAuction(Long auctionId) {
        return bidStreamSink.asFlux()
                .filter(event -> event.auctionId().equals(auctionId));
    }
}