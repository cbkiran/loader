package com.tariff.loader;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Tariff Flat-File → IBM AS400/DB2 Loader
 *
 * Spring Boot 2.7 / Java 8
 * Uses Spring Batch for fault-tolerant, multi-threaded processing
 * of 2M+ line fixed-length flat files.
 */
@SpringBootApplication
@EnableScheduling
public class TariffLoaderApplication {

    public static void main(String[] args) {
        SpringApplication.run(TariffLoaderApplication.class, args);
    }
}
