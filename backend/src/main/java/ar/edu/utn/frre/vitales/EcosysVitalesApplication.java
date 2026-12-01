package ar.edu.utn.frre.vitales;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

/** EcoSys Vitales: management system for the Vitales senior residence (ERS TPI ADS 2024). */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
// Repositories are declared next to their module (nested interfaces).
@EnableJpaRepositories(considerNestedRepositories = true)
public class EcosysVitalesApplication {

    public static void main(String[] args) {
        SpringApplication.run(EcosysVitalesApplication.class, args);
    }
}
