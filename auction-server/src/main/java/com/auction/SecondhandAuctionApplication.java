package com.auction;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.auction.mapper")
public class SecondhandAuctionApplication {

    public static void main(String[] args) {
        SpringApplication.run(SecondhandAuctionApplication.class, args);
    }
}
