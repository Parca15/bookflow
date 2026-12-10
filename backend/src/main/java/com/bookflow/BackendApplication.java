package com.bookflow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.TimeZone;

@SpringBootApplication
public class BackendApplication {

	public static void main(String[] args) {
		useBusinessTimeZone();
		SpringApplication.run(BackendApplication.class, args);
	}

	/**
	 * Los servidores (Render, Docker) corren en UTC. Sin esto, las horas de caja, pagos y gastos
	 * quedaban 5 horas adelantadas y desde las 7 p. m. de Colombia "hoy" ya era el día siguiente
	 * en reportes y gastos del día. Se usa la misma zona de los recordatorios (AUTOMATION_TIMEZONE).
	 */
	static void useBusinessTimeZone() {
		String zone = System.getenv().getOrDefault("AUTOMATION_TIMEZONE", "America/Bogota");
		TimeZone.setDefault(TimeZone.getTimeZone(zone));
	}

}
