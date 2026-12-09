package com.bidding.auction_catalog_service.controller;



import com.bidding.auction_catalog_service.entity.Auction;
import com.bidding.auction_catalog_service.service.AuctionService;
import com.bidding.auction_catalog_service.service.AuctionService.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/auctions")
@RequiredArgsConstructor
public class AuctionController {

    private final AuctionService auctionService;

    @PostMapping
    public ResponseEntity<Auction> create(
            @RequestBody CreateAuctionRequest request,
            @RequestHeader("X-User-Id") Long userId) {
        return ResponseEntity.ok(auctionService.createAuction(request, userId));
    }

    @GetMapping
    public ResponseEntity<List<Auction>> getOpenAuctions() {
        return ResponseEntity.ok(auctionService.getAllOpenAuctions());
    }

    @GetMapping("/{id}")
    public ResponseEntity<Auction> getById(@PathVariable Long id) {
        return ResponseEntity.ok(auctionService.getAuctionById(id));
    }

    @PutMapping("/{id}/highest-bid")
    public ResponseEntity<Auction> updateHighestBid(
            @PathVariable Long id,
            @RequestBody UpdateHighestBidRequest request) {
        return ResponseEntity.ok(auctionService.updateHighestBid(id, request));
    }
}
