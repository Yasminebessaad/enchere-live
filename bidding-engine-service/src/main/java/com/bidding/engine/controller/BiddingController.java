package com.bidding.engine.controller;

import com.bidding.engine.dto.BidDtos.*;
import com.bidding.engine.service.BiddingEngineService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/bids")
@RequiredArgsConstructor
public class BiddingController {

    private final BiddingEngineService biddingEngineService;

    @PostMapping
    public Mono<BidPlacedEvent> placeBid(
            @RequestBody PlaceBidRequest request,
            @RequestHeader("X-User-Id") Long userId) {
        return biddingEngineService.placeBid(request, userId);
    }

    @GetMapping(value = "/stream/{auctionId}", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<Object>> streamBids(@PathVariable Long auctionId) {
        ServerSentEvent<Object> initialEvent = ServerSentEvent.builder()
                .event("connected")
                .data("Abonné au flux temps réel de l'enchère #" + auctionId)
                .build();

        Flux<ServerSentEvent<Object>> updates = biddingEngineService.streamBidsForAuction(auctionId)
                .map(event -> ServerSentEvent.builder()
                        .id(String.valueOf(event.timestamp()))
                        .event("bid-update")
                        .data((Object) event)
                        .build());

        return Flux.concat(Mono.just(initialEvent), updates);
    }
}