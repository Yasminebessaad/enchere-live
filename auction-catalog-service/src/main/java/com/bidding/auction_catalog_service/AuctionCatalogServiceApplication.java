package com.bidding.auction_catalog_service;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class AuctionCatalogServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuctionCatalogServiceApplication.class, args);
    }

}