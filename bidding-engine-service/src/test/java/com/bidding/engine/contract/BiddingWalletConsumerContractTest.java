package com.bidding.engine.contract;

import com.bidding.engine.dto.BidDtos.BidPlacedEvent;
import com.bidding.engine.dto.BidDtos.PlaceBidRequest;
import com.bidding.engine.service.BiddingEngineService;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.test.StepVerifier;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class BiddingWalletConsumerContractTest {

    private MockWebServer mockWebServer;
    private BiddingEngineService biddingEngineService;
    private KafkaTemplate<String, Object> kafkaTemplate;

    @BeforeEach
    void setUp() throws IOException {
        mockWebServer = new MockWebServer();
        mockWebServer.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                String path = request.getPath();
                if ("GET".equals(request.getMethod()) && "/api/auctions/1".equals(path)) {
                    return new MockResponse()
                            .addHeader("Content-Type", "application/json")
                            .setBody("""
                                    {"id":1,"title":"MacBook Pro","currentPrice":400.00,"highestBidderId":1,"status":"OPEN"}
                                    """);
                }
                if ("POST".equals(request.getMethod()) && "/api/wallets/2/reserve".equals(path)) {
                    String body = request.getBody().readUtf8();
                    assertTrue(body.contains("\"amount\":500"));
                    return new MockResponse()
                            .addHeader("Content-Type", "application/json")
                            .setBody("""
                                    {"userId":2,"status":"RESERVED","availableBalance":4500.00,"reservedBalance":500.00}
                                    """);
                }
                if ("PUT".equals(request.getMethod()) && "/api/auctions/1/highest-bid".equals(path)) {
                    return new MockResponse()
                            .addHeader("Content-Type", "application/json")
                            .setBody("""
                                    {"id":1,"title":"MacBook Pro","currentPrice":500.00,"highestBidderId":2,"status":"OPEN"}
                                    """);
                }
                return new MockResponse().setResponseCode(404);
            }
        });
        mockWebServer.start();

        // Redirige les noms Eureka (AUTH-WALLET-SERVICE, AUCTION-CATALOG-SERVICE) vers MockWebServer
        WebClient.Builder builder = WebClient.builder()
                .filter((request, next) -> {
                    URI newUri = URI.create(mockWebServer.url(request.url().getPath()).toString());
                    return next.exchange(ClientRequest.from(request).url(newUri).build());
                });

        kafkaTemplate = mock(KafkaTemplate.class);
        biddingEngineService = new BiddingEngineService(builder, kafkaTemplate);
    }

    @AfterEach
    void tearDown() throws IOException {
        mockWebServer.shutdown();
    }

    @Test
    void shouldConsumeWalletReserveContractAndPublishBidEvent() {
        PlaceBidRequest request = new PlaceBidRequest(1L, new BigDecimal("500"));

        StepVerifier.create(biddingEngineService.placeBid(request, 2L))
                .assertNext(event -> {
                    assertEquals(1L, event.auctionId());
                    assertEquals(2L, event.bidderId());
                    assertEquals(new BigDecimal("500"), event.amount());
                })
                .verifyComplete();

        verify(kafkaTemplate).send(eq("bid-placed-events"), eq("1"), any(BidPlacedEvent.class));
    }
}
