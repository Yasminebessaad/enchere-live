package com.bidding.auction_catalog_service.repository;

import com.bidding.auction_catalog_service.entity.Auction;
import com.bidding.auction_catalog_service.entity.Auction.AuctionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface AuctionRepository extends JpaRepository<Auction, Long> {
    List<Auction> findByStatus(AuctionStatus status);
    List<Auction> findByStatusAndEndTimeBefore(AuctionStatus status, LocalDateTime now);
}