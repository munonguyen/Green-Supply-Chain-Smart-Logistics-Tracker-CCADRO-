package com.verdant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@org.springframework.context.annotation.Import(com.verdant.shared.DomainSecurity.class)
@SpringBootApplication
public class VerdantApplication {
  public static void main(String[] args) {
    SpringApplication.run(VerdantApplication.class, args);
  }
}
