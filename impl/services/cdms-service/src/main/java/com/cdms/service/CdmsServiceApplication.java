package com.cdms.service;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class CdmsServiceApplication {

  public static void main(String[] args) {
    SpringApplication.run(CdmsServiceApplication.class, args);
  }
}
