package za.co.brightway.platform;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class BrightwayApplication {

    public static void main(String[] args) {
        SpringApplication.run(BrightwayApplication.class, args);
    }
}
