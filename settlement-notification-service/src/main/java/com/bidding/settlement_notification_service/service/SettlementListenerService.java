package com.bidding.settlement_notification_service.service;
import com.bidding.settlement_notification_service.config.MessagingConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.Map;

@Service
@Slf4j
public class SettlementListenerService {

    private final RestClient restClient;
    private final RabbitTemplate rabbitTemplate;

    public SettlementListenerService(RestClient.Builder restClientBuilder, RabbitTemplate rabbitTemplate) {
        this.restClient = restClientBuilder.build();
        this.rabbitTemplate = rabbitTemplate;
    }

    // 1. Consomme les surenchères depuis Kafka -> libère les fonds du précédent enchérisseur
    @KafkaListener(topics = "bid-placed-events", groupId = "settlement-group")
    public void handleBidPlaced(Map<String, Object> event) {
        Object prevBidderObj = event.get("previousBidderId");
        Object prevAmountObj = event.get("previousAmount");
        Long auctionId = Long.valueOf(event.get("auctionId").toString());

        if (prevBidderObj != null && prevAmountObj != null) {
            Long previousBidderId = Long.valueOf(prevBidderObj.toString());
            BigDecimal previousAmount = new BigDecimal(prevAmountObj.toString());

            log.info("Surenchère détectée sur #{}: libération de {} pour l'utilisateur #{}",
                    auctionId, previousAmount, previousBidderId);

            restClient.post()
                    .uri("http://AUTH-WALLET-SERVICE/api/wallets/{userId}/release", previousBidderId)
                    .body(Map.of("amount", previousAmount))
                    .retrieve()
                    .toBodilessEntity();

            // Envoi d'une alerte asynchrone via RabbitMQ
            rabbitTemplate.convertAndSend(
                    MessagingConfig.EXCHANGE_NAME,
                    "notification.outbid",
                    Map.of(
                            "userId", previousBidderId,
                            "auctionId", auctionId,
                            "message", "Vous avez été surenchéri ! Vos fonds (" + previousAmount + ") ont été libérés."
                    )
            );
        }
    }

    // 2. Consomme la clôture d'enchère depuis Kafka -> débite définitivement le gagnant
    @KafkaListener(topics = "auction-closed-events", groupId = "settlement-group")
    public void handleAuctionClosed(Map<String, Object> event) {
        Long winnerId = Long.valueOf(event.get("winnerId").toString());
        Long auctionId = Long.valueOf(event.get("auctionId").toString());
        String title = event.get("title").toString();
        BigDecimal finalPrice = new BigDecimal(event.get("finalPrice").toString());

        if (winnerId > 0) {
            log.info("Règlement final enchère #{}: débit définitif de {} pour le gagnant #{}",
                    auctionId, finalPrice, winnerId);

            restClient.post()
                    .uri("http://AUTH-WALLET-SERVICE/api/wallets/{userId}/settle", winnerId)
                    .body(Map.of("amount", finalPrice))
                    .retrieve()
                    .toBodilessEntity();

            rabbitTemplate.convertAndSend(
                    MessagingConfig.EXCHANGE_NAME,
                    "notification.winner",
                    Map.of(
                            "winnerId", winnerId,
                            "auctionId", auctionId,
                            "title", title,
                            "finalPrice", finalPrice,
                            "receipt", "Félicitations ! Vous avez remporté '" + title + "' pour " + finalPrice
                    )
            );
        }
    }

    // 3. Consumers RabbitMQ (journalisation des notifications envoyées)
    @RabbitListener(queues = MessagingConfig.OUTBID_QUEUE)
    public void consumeOutbidNotification(Map<String, Object> payload) {
        log.info("[RABBITMQ - ALERTE SURENCHÈRE] {}", payload);
    }

    @RabbitListener(queues = MessagingConfig.WINNER_QUEUE)
    public void consumeWinnerReceipt(Map<String, Object> payload) {
        log.info("[RABBITMQ - REÇU GAGNANT] {}", payload);
    }
}