package com.librarysaas;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Primary Spring Boot 3.4 entrypoint for the LibManager multi-tenant SaaS backend.
 */
@SpringBootApplication
public class LibManagerApplication {

    public static void main(String[] args) {
        SpringApplication.run(LibManagerApplication.class, args);
    }
}
