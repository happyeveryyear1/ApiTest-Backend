package com.schemathesis;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
@MapperScan("com.schemathesis.mapper")
public class SchemathesisBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(SchemathesisBackendApplication.class, args);
    }
}
