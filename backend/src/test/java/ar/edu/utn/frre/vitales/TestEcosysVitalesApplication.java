package ar.edu.utn.frre.vitales;

import org.springframework.boot.SpringApplication;

public class TestEcosysVitalesApplication {

	public static void main(String[] args) {
		SpringApplication.from(EcosysVitalesApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
